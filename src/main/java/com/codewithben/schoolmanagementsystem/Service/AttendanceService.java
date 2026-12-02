package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.AttendanceStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.DTO.Attendance.AttendanceRequestList;
import com.codewithben.schoolmanagementsystem.DTO.Attendance.DatesMarked;
import com.codewithben.schoolmanagementsystem.DTO.Attendance.StudentAttendance;
import com.codewithben.schoolmanagementsystem.DTO.Attendance.TodaysAbsentees;
import com.codewithben.schoolmanagementsystem.DTO.RabbitMQ.Attendance.DailyAttendance;
import com.codewithben.schoolmanagementsystem.DTO.RabbitMQ.Results.CreateResults;
import com.codewithben.schoolmanagementsystem.Entity.*;
import com.codewithben.schoolmanagementsystem.Repository.*;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.Utility.UtilityClass;
import com.codewithben.schoolmanagementsystem.exceptions.ConflictException;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@AllArgsConstructor
@Service
public class AttendanceService {

    private final AttendanceRecordsRepository attendanceRecordsRepository;

    private final LoggingService loggingService;

    private final StudentsRepository studentsRepository;

    private final AttendanceDateRepository attendanceDateRepository;

    private final RabbitMQProducer rabbitMQProducer;

    private final SchoolScopeService schoolScopeService;

    private final AuthenticatedStaffProvider staffProvider;

    public List<StudentAttendance> loadStudentsForAttendance(String levelId, String attendanceDate) {

        LocalDate selectedDate = LocalDate.parse(attendanceDate, DateTimeFormatter.ISO_DATE);

        Staffs caller = staffProvider.getStaff();
        Level level = schoolScopeService.level(caller, levelId);

        Semester semester = getCurrentSemester(level.getInstitution());
        if (semester == null) {
            throw new ConflictException("Attendance can't be marked today! Vacation or term has not started yet");
        }

        if (UtilityClass.isNotSchoolday(semester, selectedDate)) {
            throw new ConflictException("Attendance cannot be marked today");
        }

        List<StudentAttendance> records;

        AttendanceDate  markedDate = attendanceDateRepository
                .findByLevel_LevelIDAndSemester_SemesterIDAndAttendanceDate(
                        levelId, semester.getSemesterID(), selectedDate
                ).orElse(null);
        if (markedDate == null) {
            List<Students> activeStudents = UtilityClass.getActiveStudents(level.getStudents());
            if (activeStudents.isEmpty()) {
                throw new ConflictException("Class has no students yet");
            }
            records = activeStudents
                    .stream().map(s -> new StudentAttendance(
                            levelId,
                            s.getStudentId(),
                            s.getFirstName() + " " + s.getLastName(),
                            AttendanceStatus.ABSENT.name()
                    )).toList();
        } else {
            records = markedDate.getAttendanceRecords()
                    .stream().map(record -> {
                        return new StudentAttendance(
                                levelId,
                                record.getStudent().getStudentId(),
                                record.getStudent().getFirstName() + " " + record.getStudent().getLastName(),
                                record.getStatus().name()
                        );
                    }).toList();
        }

        loggingService.logGeneralActivity(LogType.ATTENDANCE, LogAction.READ, "Fetched " + level.getLevelName() + " attendance records", caller.getStaffId(), LogStatus.SUCCESS);
        return records;
    }

    public void saveAttendance(String levelId, String date, List<AttendanceRequestList> attendanceList) {

        Staffs staff = staffProvider.getStaff();
        String staffId = staff.getStaffId();
        Level level = schoolScopeService.level(staff, levelId);

        Semester semester = getCurrentSemester(staff.getInstitution());
        if (semester == null) {
            throw new ConflictException("Current term not added to system");
        }

        //Check if date is accepted for attendance
        LocalDate selectedDate = LocalDate.parse(date, DateTimeFormatter.ISO_DATE);

        if (UtilityClass.isNotSchoolday(semester, selectedDate)) {
            throw new ConflictException("Attendance cannot be marked today");
        }

        Map<String, AttendanceStatus> attendanceMap = new HashMap<>();

        // Only students of this class at the caller's school. Ids are sequential, so the list
        // could otherwise record attendance for, create results for, and text the parents of
        // another school's students (issue 2). Ids that don't belong are ignored.
        List<String> requestedIds = attendanceList.stream().map(
                AttendanceRequestList::getStudentId
        ).toList();
        List<Students> students = studentsRepository.findByStudentIdIn(requestedIds).stream()
                .filter(student -> SchoolScopeService.sameSchool(staff, student.getInstitution())
                        && student.getLevel() != null
                        && Objects.equals(student.getLevel().getLevelID(), level.getLevelID()))
                .toList();
        Set<String> classStudentIds = students.stream().map(Students::getStudentId).collect(Collectors.toSet());
        List<String> studentIds = requestedIds.stream().filter(classStudentIds::contains).distinct().toList();
        if (studentIds.size() < requestedIds.size()) {
            log.warn("Attendance for class {} ignored {} student id(s) not in that class", levelId,
                    requestedIds.size() - studentIds.size());
        }
        AttendanceDate attendanceDate = attendanceDateRepository
                .findByLevel_LevelIDAndSemester_SemesterIDAndAttendanceDate(
                        levelId, semester.getSemesterID(), selectedDate
                ).orElse(null);
        if (attendanceDate == null) {
            attendanceDate = new AttendanceDate();
            attendanceDate.setLevel(level);
            attendanceDate.setSemester(semester);
            attendanceDate.setAttendanceDate(selectedDate);
            attendanceDate.setStaff(staff);
            attendanceDateRepository.save(attendanceDate);

            List<AttendanceRecords> attendanceRecords = new ArrayList<>();
            for (AttendanceRequestList record : attendanceList) {

                for (Students student : students) {
                    if (student.getStudentId().equals(record.getStudentId())) {
                        AttendanceStatus status = parseStatus(record.getStatus());
                        if (status == null) {
                            continue;
                        }

                        AttendanceRecords attendanceRecord = AttendanceRecords.builder()
                                .attendanceDate(attendanceDate)
                                .student(student)
                                .status(status)
                                .build();

                        attendanceRecords.add(attendanceRecord);
                        attendanceMap.put(student.getStudentId(), status);
                    }
                }
            }

            attendanceRecordsRepository.saveAll(attendanceRecords);
            loggingService.logGeneralActivity(LogType.ATTENDANCE, LogAction.CREATE, "Marked attendance for " + level.getLevelName(), staffId, LogStatus.SUCCESS);
        } else {

            List<AttendanceRecords> existingRecords = attendanceDate.getAttendanceRecords();
            for (AttendanceRequestList record : attendanceList) {

                 for (AttendanceRecords existingRecord : existingRecords) {

                     AttendanceStatus status = parseStatus(record.getStatus());
                     if (status != null && record.getStudentId().equals(existingRecord.getStudent().getStudentId()) &&
                     !status.equals(existingRecord.getStatus())) {

                         existingRecord.setStatus(status);
                         break;
                     }
                 }
            }
            attendanceRecordsRepository.saveAll(existingRecords);

            loggingService.logGeneralActivity(LogType.ATTENDANCE, LogAction.UPDATE,
                    "Updated attendance for " + level.getLevelName(),
                    staffId, LogStatus.SUCCESS);
        }
        CreateResults createResults = CreateResults.builder()
                .levelId(levelId)
                .semesterId(semester.getSemesterID())
                .studentIds(studentIds)
                .staffId(staffId)
                .build();
        rabbitMQProducer.sendCreateResultsEvent(createResults);

        DailyAttendance dailyAttendance = DailyAttendance.builder()
                .attendanceMap(attendanceMap)
                .studentsIds(studentIds)
                .attendanceDate(selectedDate)
                .build();
        rabbitMQProducer.sendDailyAttendanceEvent(dailyAttendance);
    }

    public List<StudentAttendance> loadAttendanceRecords(String levelId, String semesterId, String date) {

        LocalDate formattedDate = LocalDate.parse(date, DateTimeFormatter.ISO_DATE);

        Staffs caller = staffProvider.getStaff();
        schoolScopeService.level(caller, levelId);
        schoolScopeService.semester(caller, semesterId);

        AttendanceDate markedDate = attendanceDateRepository
                .findByLevel_LevelIDAndSemester_SemesterIDAndAttendanceDate(levelId, semesterId, formattedDate)
                .orElseThrow(() -> new ConflictException("Attendance was not marked for this date"));

        if (markedDate.getAttendanceRecords() == null || markedDate.getAttendanceRecords().isEmpty()) {
            throw new ConflictException("No records found for this class");
        }

        List<StudentAttendance> records = new ArrayList<>();
        for (AttendanceRecords record : markedDate.getAttendanceRecords()) {
            StudentAttendance existingRecord = StudentAttendance.builder()
                    .studentId(record.getStudent().getStudentId())
                    .studentName(
                            record.getStudent().getFirstName() + " " +
                                    record.getStudent().getLastName()
                    )
                    .status(record.getStatus().name())
                    .build();
            records.add(existingRecord);
        }

        loggingService.logGeneralActivity(
                LogType.ATTENDANCE, LogAction.READ,
                "Fetched " + markedDate.getLevel().getLevelName() + " attendance for " + date,
                caller.getStaffId(), LogStatus.SUCCESS
        );
        return records;
    }

    public List<DatesMarked> loadDatesMarked(String levelId, String semesterId) {

        Staffs caller = staffProvider.getStaff();
        Semester semester = schoolScopeService.semester(caller, semesterId);
        schoolScopeService.level(caller, levelId);

        LocalDate startDate = semester.getSemesterStartDate();
        LocalDate endDate = semester.getSemesterEndDate();

        List<LocalDate> schoolDays = new ArrayList<>();
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {

            if (!UtilityClass.isWeekend(date) && !UtilityClass.isNotSchoolday(semester, date)) {
                schoolDays.add(date);
            }
        }

        List<AttendanceDate> datesMarked = attendanceDateRepository
                .findByLevel_LevelIDAndSemester_SemesterIDOrderByAttendanceDateAsc(levelId, semesterId);
        if (datesMarked == null || datesMarked.isEmpty()) {
            throw new ConflictException("No attendance marked for this term");
        }

        List<DatesMarked> datesMarkedList = new ArrayList<>();
        boolean isMarked;
        for (LocalDate date :  schoolDays) {
            isMarked = false;

            DatesMarked datemarked = DatesMarked.builder()
                    .dateMarked(date.toString())
                    .dayMarked(date.getDayOfWeek().name())
                    .build();
            for (AttendanceDate attendanceDate : datesMarked) {

                if (attendanceDate.getAttendanceDate().equals(date)) {
                    isMarked = true;
                    datemarked.setStaffName(
                            attendanceDate.getStaff().getFirstName() + " "
                                    + attendanceDate.getStaff().getLastName()
                    );
                    break;
                }
            }
            if (!isMarked) {
                datemarked.setStaffName("NOT MARKED");
            }

            datesMarkedList.add(datemarked);
        }

        loggingService.logGeneralActivity(
                LogType.ATTENDANCE, LogAction.READ,
                "Fetched the days attendance has been marked",
                caller.getStaffId(), LogStatus.SUCCESS
        );
        return datesMarkedList;
    }

    //This loads all the absentees for the day
    public List<TodaysAbsentees> getAbsentees() {

        Staffs caller = staffProvider.getStaff();

        List<Level> levels = caller.getInstitution().getLevel();
        if (levels == null || levels.isEmpty()) {
            throw new ResourceNotFoundException("No classes or grades found");
        }

        List<AttendanceDate> markedClasses =  attendanceDateRepository
                .findByAttendanceDateAndSemester_Institution_InstitutionId(
                        LocalDate.now(), caller.getInstitution().getInstitutionId()
                );
        if (markedClasses == null || markedClasses.isEmpty()) {
            throw new ResourceNotFoundException("No attendance has been marked yet");
        }

        List<TodaysAbsentees> absentees = new ArrayList<>();
        for (AttendanceDate attendanceDate : markedClasses) {

            if (attendanceDate.getAttendanceRecords() == null || attendanceDate.getAttendanceRecords().isEmpty()) {
                continue;
            }

            for (AttendanceRecords attendanceRecord : attendanceDate.getAttendanceRecords()) {

                if (attendanceRecord.getStatus() == AttendanceStatus.ABSENT) {
                    TodaysAbsentees absentStudent = TodaysAbsentees.builder()
                            .studentId(attendanceRecord.getStudent().getStudentId())
                            .studentName(
                                    attendanceRecord.getStudent().getFirstName() + " " +
                                            attendanceRecord.getStudent().getLastName()
                            )
                            .studentGrade(attendanceDate.getLevel().getLevelName())
                            .instructorId(attendanceDate.getStaff().getStaffId())
                            .instructorName(
                                    attendanceDate.getStaff().getFirstName() + " " +
                                            attendanceDate.getStaff().getLastName()
                            )
                            .build();
                    absentees.add(absentStudent);
                }
            }
        }

        return absentees;
    }

    public int getStudentPresentAttendanceCount(String studentId, String semesterId) {

        List<AttendanceRecords> presentDays = attendanceRecordsRepository
                .findByStudent_StudentIdAndStatusAndAttendanceDate_Semester_SemesterID(
                        studentId, AttendanceStatus.PRESENT, semesterId
                );
        if (presentDays == null || presentDays.isEmpty()) {
            return 0;
        }
        return presentDays.size();
    }

    /*
     * PRESENT or ABSENT, any case; null for anything else. AttendanceStatus.valueOf threw on an
     * unknown status ("LATE", "", null), turning the whole request into a 500 that the
     * attendance app's offline queue retried forever. Rows with an unknown status are now
     * skipped (offline sync stays lenient) and logged.
     */
    static AttendanceStatus parseStatus(String status) {
        if (status != null) {
            for (AttendanceStatus candidate : AttendanceStatus.values()) {
                if (candidate.name().equalsIgnoreCase(status.strip())) {
                    return candidate;
                }
            }
        }
        log.warn("Attendance row with unknown status '{}' skipped", status);
        return null;
    }

    //Method for finding the current semester
    public Semester getCurrentSemester(Institution institution) {
        LocalDate currentDate = LocalDate.now();

        List<Semester> semesters = institution.getSemester();
        if (semesters == null || semesters.isEmpty())
            return null;

        for (Semester semester : semesters) {
            LocalDate startDate = semester.getSemesterStartDate();
            LocalDate endDate = semester.getSemesterEndDate();
            LocalDate gradePeriod = endDate.plusDays(7);

            // Check if current date is within semester range (inclusive)
            if (currentDate.isEqual(startDate) || currentDate.isAfter(startDate)) {
                if (currentDate.isEqual(endDate) || currentDate.isBefore(gradePeriod)) {
                    return semester;
                }
            }
        }
        return null;
    }
}
