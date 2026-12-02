package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.*;
import com.codewithben.schoolmanagementsystem.DTO.Class.LevelCaching;
import com.codewithben.schoolmanagementsystem.DTO.Semester.AddNewSemester;
import com.codewithben.schoolmanagementsystem.DTO.Semester.SemesterCaching;
import com.codewithben.schoolmanagementsystem.DTO.Class.ClassInfo;
import com.codewithben.schoolmanagementsystem.DTO.Class.GradeInformation;
import com.codewithben.schoolmanagementsystem.DTO.Semester.FindSemester;
import com.codewithben.schoolmanagementsystem.DTO.Subject.SubjectsHolder;
import com.codewithben.schoolmanagementsystem.Entity.*;
import com.codewithben.schoolmanagementsystem.Repository.*;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.Utility.UtilityClass;
import com.codewithben.schoolmanagementsystem.exceptions.BadRequestException;
import com.codewithben.schoolmanagementsystem.exceptions.ConflictException;
import com.codewithben.schoolmanagementsystem.exceptions.ForbiddenException;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
@RequiredArgsConstructor
@Service
public class ClassService {
    private final StaffsRepository staffsRepository;

    private final LevelRepository levelRepository;

    private final SemesterRepository semesterRepository;

    private final LoggingService loggingService;

    private final AuthenticatedStaffProvider staffProvider;

    private final IdGenerationService idService;

    private final LookUpService lookUpService;


    @Transactional
    public void addNewClass(String className, String selectedStaff) {

        Staffs caller = staffProvider.getStaff();

        Staffs staff = lookUpService.getStaffDetails(selectedStaff);

        if (!SchoolScopeService.sameSchool(caller, staff.getInstitution())) {
            throw new ForbiddenException("You are not allowed to add a class for another school's staff");
        }

        boolean exists = levelRepository
                .findByLevelNameAndInstitution_InstitutionId(
                        className, caller.getInstitution().getInstitutionId())
                .isPresent();
        if (exists) {
            throw new ConflictException("Class or Grade already exist");
        }

        Level level = new Level();
        level.setLevelName(className);
        level.setLevelID(idService.generateEntityId(CodeNames.LEVEL));
        level.setInstitution(caller.getInstitution());
        level.setStaff(staff);

        levelRepository.saveAndFlush(level);

        loggingService.logGeneralActivity(
                LogType.CLASS, LogAction.CREATE,
                "Successfully added new class",
                caller.getStaffId(), LogStatus.SUCCESS
        );
    }

    public List<LevelCaching> loadClassesForCache() {

        Staffs staff = staffProvider.getStaff();

        List<Level> levels = staff.getInstitution().getLevel();
        if (levels == null || levels.isEmpty()) {
            throw new ConflictException("Institution has no class yet");
        }

        List<LevelCaching> classesList = new ArrayList<>();
        for (Level level : levels) {
            if (Objects.equals(level.getLevelName(), StudentStatus.GRADUATED.name()))
                continue;
            LevelCaching levelCaching = LevelCaching.builder()
                    .levelId(level.getLevelID())
                    .levelName(level.getLevelName())
                    .build();

            classesList.add(levelCaching);
        }

        loggingService.logGeneralActivity(LogType.CLASS, LogAction.READ, "Successfully fetch classes", staff.getStaffId(), LogStatus.SUCCESS);
        return classesList;
    }

    public List<SemesterCaching> loadSemesterCaching() {

        Staffs staff = staffProvider.getStaff();

        List<Semester> semesters = staff.getInstitution().getSemester();
        if (semesters == null || semesters.isEmpty()) {
            throw new ConflictException("Institution has no terms added");
        }

        //Retrieve semesters
        List<SemesterCaching> semesterList = new ArrayList<>();
        for (Semester semester : semesters) {
            SemesterCaching semesterCaching = SemesterCaching.builder()
                    .semesterId(semester.getSemesterID())
                    .semesterName(semester.getSemesterName())
                    .academicYear(semester.getAcademicYear())
                    .build();
            semesterList.add(semesterCaching);
        }

        loggingService.logGeneralActivity(LogType.TERM, LogAction.READ, "Successfully fetched terms", staff.getStaffId(), LogStatus.SUCCESS);
        return semesterList;
    }

    public void addNewSemester(AddNewSemester request) {

        Staffs caller = staffProvider.getStaff();

        Semester semester = semesterRepository.findBySemesterNameAndAcademicYearAndInstitution_InstitutionId(
                request.getSemesterName(), request.getAcademicYear(), caller.getInstitution().getInstitutionId()
        ).orElse(null);
        if (semester != null) {
            throw new ConflictException("Term already added");
        }

        LocalDate startDate = LocalDate.parse(request.getStartDate(), DateTimeFormatter.ISO_DATE);
        LocalDate endDate = LocalDate.parse(request.getEndDate(), DateTimeFormatter.ISO_DATE);
        if (endDate.isBefore(startDate)) {
            throw new BadRequestException("Term start date can't after end date");
        }

        semester = new Semester();
        semester.setSemesterName(request.getSemesterName());
        semester.setSemesterID(idService.generateEntityId(CodeNames.SEMESTER));
        semester.setSemesterStartDate(startDate);
        semester.setSemesterEndDate(endDate);
        semester.setAcademicYear(request.getAcademicYear());
        semester.setInstitution(caller.getInstitution());
        semesterRepository.save(semester);

        loggingService.logGeneralActivity(
                LogType.TERM, LogAction.CREATE,
                "Successfully added " + request.getSemesterName() + request.getAcademicYear(),
                caller.getStaffId(), LogStatus.SUCCESS);
    }

    public GradeInformation loadClassInfo() {

        Staffs staff = staffProvider.getStaff();

        List<Level> levels = staff.getLevel();
        if (levels == null || levels.isEmpty()) {
            throw new ConflictException("No class is assigned to your account");
        }

        int classSize = UtilityClass.getActiveStudents(levels.getFirst().getStudents()).size();

        GradeInformation gradesInformation = GradeInformation.builder()
                .className(levels.getFirst().getLevelName())
                .classSize(classSize)
                .build();

        loggingService.logGeneralActivity(
                LogType.CLASS,
                LogAction.READ,
                "Successfully loaded class information",
                staff.getStaffId(), LogStatus.SUCCESS);
        return gradesInformation;
    }

    public ClassInfo findClassInfo(String levelId) {

        Staffs caller = staffProvider.getStaff();

        Level level = levelRepository.findByLevelID(levelId)
                .orElseThrow(() -> new ResourceNotFoundException("Class or Grade not found"));

        loggingService.logGeneralActivity(
                LogType.CLASS, LogAction.READ,
                "Successfully loaded " + level.getLevelName() + "'s information",
                caller.getStaffId(), LogStatus.SUCCESS
        );
        return new ClassInfo(
                level.getLevelID(), level.getLevelName(), level.getStaff().getStaffId()
        );
    }

    public void updateClassInfo(ClassInfo updateInfo) {

        Staffs caller = staffProvider.getStaff();

        Staffs staff = staffsRepository.findByStaffId(updateInfo.getStaffId())
                .orElseThrow(() -> new ResourceNotFoundException("Staff not found"));

        Level level = levelRepository.findByLevelID(updateInfo.getLevelId())
                .orElseThrow(() -> new ResourceNotFoundException("Class or Grade not found"));

        level.setLevelName(updateInfo.getLevelName());
        level.setStaff(staff);
        levelRepository.save(level);

        loggingService.logGeneralActivity(
                LogType.CLASS, LogAction.UPDATE,
                "Updated " + level.getLevelName() + " class information",
                caller.getStaffId(), LogStatus.SUCCESS
        );
    }

    public FindSemester findSemesterInfo(String semesterId) {

        Semester semester = semesterRepository.findBySemesterID(semesterId)
                .orElseThrow(() -> new ResourceNotFoundException("Term not found"));

        return FindSemester.builder()
                .semesterID(semester.getSemesterID())
                .semesterName(semester.getSemesterName())
                .semesterStartDate(semester.getSemesterStartDate().toString())
                .semesterEndDate(semester.getSemesterEndDate().toString())
                .academicYear(semester.getAcademicYear())
                .build();

    }

    public void updateSemesterInfo(FindSemester updateInfo) {

        Staffs caller = staffProvider.getStaff();

        Semester semester = semesterRepository.findBySemesterID(updateInfo.getSemesterID())
                .orElseThrow(() -> new ResourceNotFoundException("Term not found"));

        semester.setSemesterName(updateInfo.getSemesterName());
        semester.setSemesterStartDate(LocalDate.parse(updateInfo.getSemesterStartDate()));
        semester.setSemesterEndDate(LocalDate.parse(updateInfo.getSemesterEndDate()));
        semester.setAcademicYear(updateInfo.getAcademicYear());
        semesterRepository.save(semester);

        loggingService.logGeneralActivity(
                LogType.TERM, LogAction.UPDATE,
                "Successfully updated " + semester.getSemesterName() + semester.getAcademicYear() + " info",
                caller.getStaffId(), LogStatus.SUCCESS
        );
    }

    public List<SubjectsHolder> getClassSubjects(String levelId) {

        Staffs caller = staffProvider.getStaff();

        Level level = levelRepository.findByLevelID(levelId)
                .orElseThrow(() -> new ResourceNotFoundException("Class or Grade not found"));

        List<Subjects> subjects = level.getSubjects();
        if (subjects == null || subjects.isEmpty()) {
            throw new ResourceNotFoundException("Class has no subjects");
        }

        List<SubjectsHolder> subjectsHolders = new ArrayList<>();
        for (Subjects subject: subjects) {
            SubjectsHolder sub = new SubjectsHolder(
                    subject.getSubjectId(),
                    subject.getSubjectName()
            );
            subjectsHolders.add(sub);
        }
        loggingService.logGeneralActivity(
                LogType.SUBJECT, LogAction.READ, "Successfully fetched subjects for " + level.getLevelName(), caller.getStaffId(), LogStatus.SUCCESS
        );
        return subjectsHolders;
    }

}
