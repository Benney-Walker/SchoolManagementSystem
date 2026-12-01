package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.Constants.StaffRoles;
import com.codewithben.schoolmanagementsystem.Constants.StudentStatus;
import com.codewithben.schoolmanagementsystem.DTO.Result.ComputedScores;
import com.codewithben.schoolmanagementsystem.DTO.Result.ScoreFieldErrors;
import com.codewithben.schoolmanagementsystem.DTO.Students.StudentsScoresTable;
import com.codewithben.schoolmanagementsystem.DTO.Subject.SubjectScores;
import com.codewithben.schoolmanagementsystem.Entity.*;
import com.codewithben.schoolmanagementsystem.Repository.*;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.Utility.ScoreRules;
import com.codewithben.schoolmanagementsystem.Utility.UtilityClass;
import com.codewithben.schoolmanagementsystem.exceptions.BadRequestException;
import com.codewithben.schoolmanagementsystem.exceptions.ConflictException;
import com.codewithben.schoolmanagementsystem.exceptions.ForbiddenException;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

@AllArgsConstructor
@Service
public class ScoresService {

    private final StaffsRepository staffsRepository;

    private final StudentsRepository studentsRepository;

    private final LoggingService loggingService;

    private final GradeSystemRepository gradeSystemRepository;

    private final SubjectsRepository subjectsRepository;

    private final SemesterRepository semesterRepository;

    private final ResultsRepository resultsRepository;

    private final SubjectScoreRepository subjectScoreRepository;

    private final ResultTotalsService resultTotalsService;

    private final LookUpService lookUpService;

    private final AuthenticatedStaffProvider staffProvider;

    public ResponseEntity<?> loadStudentsForScores(String semesterId, String subjectId, String staffId) {

        Staffs staff = staffsRepository.findByStaffId(staffId).orElse(null);
        Subjects subject = subjectsRepository.findBySubjectId(subjectId).orElse(null);
        // Another school's subject is answered exactly like an unknown one.
        if (subject == null || staff == null || !sameSchool(staff, subject.getLevel().getInstitution())) {
            loggingService.logGeneralActivity(LogType.SUBJECT_SCORE, LogAction.READ, "Invalid subject Id", staffId, LogStatus.FAILED);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", "Invalid subject Id"
            ));
        }

        //Gets the active students
        List<Students> students =
                utilityClass.getActiveStudents(subject.getLevel().getStudents());
        if (students == null || students.isEmpty()) {
            loggingService.logGeneralActivity(LogType.SUBJECT_SCORE, LogAction.READ, "Class has no students", staffId, LogStatus.FAILED);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", "Class has no students"
            ));
        }

        String subjectName = subject.getSubjectName();
        List<StudentsScoresTable> subjectStudents = new ArrayList<>();
        for (Students student : students) {
            String studentId = student.getStudentId();
            String studentName = student.getFirstName() + " " + student.getLastName();

            StudentsScoresTable scoresTable = new StudentsScoresTable();

            // Check if student has scores for this subject
            SubjectScore score = subjectScoreRepository.findByStudent_StudentIdAndSubject_SubjectIdAndSemester_SemesterID(
                    studentId, subjectId, semesterId
            ).orElse(null);

            if (score == null) {

                scoresTable.setStudentId(studentId);
                scoresTable.setStudentName(studentName);
                scoresTable.setClassTest1Score("0");
                scoresTable.setClassTest2Score("0");
                scoresTable.setProjectScore("0");
                scoresTable.setGroupWorkScore("0");
                scoresTable.setClassScore("0");
                scoresTable.setExamScore("0");
                scoresTable.setCalculatedExamScore("0");

            } else {

                scoresTable.setStudentId(studentId);
                scoresTable.setStudentName(studentName);
                scoresTable.setClassTest1Score(
                        String.valueOf(score.getClassTest1())
                );
                scoresTable.setClassTest2Score(
                        String.valueOf(score.getClassTest2())
                );
                scoresTable.setGroupWorkScore(
                        String.valueOf(score.getGroupWork())
                );
                scoresTable.setProjectScore(
                        String.valueOf(score.getProjectWork())
                );
                scoresTable.setClassScore(
                        String.valueOf(score.getClassScore())
                );
                scoresTable.setExamScore(
                        String.valueOf(score.getExamScore())
                );
                scoresTable.setCalculatedExamScore(
                        String.valueOf(score.getCalculatedExamScore())
                );

            }

            subjectStudents.add(scoresTable);
        }

        loggingService.logGeneralActivity(LogType.SUBJECT_SCORE, LogAction.READ, "N/A", staffId, LogStatus.SUCCESS);
        return ResponseEntity.ok(
                new SubjectScores(subjectName, subjectId, subjectStudents)
        );
    }

    @Transactional
    public void saveScores(String subjectId, String semesterId, List<StudentsScoresTable> scores) {

        Staffs caller = staffProvider.getStaff();

        // Check every row before touching the database. Bean Validation does not run on a List
        // request body, so this is the real input check. Invalid input returns 400 (which the
        // desktop outbox treats as permanent), instead of a NumberFormatException/NPE 500 that
        // the outbox retries forever and that blocks every queued change behind it.
        if (scores == null || scores.isEmpty()) {
            throw new BadRequestException("Score records cannot be empty");
        }

        List<ScoreFieldErrors> scoreErrors = new ArrayList<>();
        for (StudentsScoresTable row : scores) {
            scoreErrors.addAll(ScoreRules.validate(row));
        }
        if (!scoreErrors.isEmpty()) {
            throw new BadRequestException("Some records are invalid. Verify all inputs.");
        }

        Semester semester = lookUpService.getSemesterDetails(semesterId);

        List<GradeSystem> gradeSystem = gradeSystemRepository.findAllByInstitution_InstitutionId(
                semester.getInstitution().getInstitutionId()
        );
        if (gradeSystem == null || gradeSystem.isEmpty()) {
            throw new ResourceNotFoundException("No grading criteria or bands saved for institution");
        }

        Subjects subject = lookUpService.getSubjectDetails(subjectId);

        // Another school's subject or term is answered exactly like an unknown one.
        if (!sameSchool(caller, subject.getLevel().getInstitution())) {
            throw new ConflictException("Invalid subject Id");
        }

        if (!sameSchool(caller, semester.getInstitution())) {
            throw new ConflictException("Invalid term Id");
        }

        // /api/student admits every staff role, including ACCOUNTANT; only teaching staff and
        // school leadership enter scores.
        if (!canEnterScores(caller)) {
            throw new ForbiddenException("You are not allowed to perform this action");
        }

        List<Results> affectedResults = new ArrayList<>();
        List<SubjectScore> affectedSubjectScores = new ArrayList<>();

        // Only ACTIVE students who are in this subject's class can receive its scores. Anyone
        // else (unknown id, another school, another class, inactive or graduated) is skipped
        // and reported back, instead of being given a result in this class. One query.
        List<String> requestedIds = scores.stream().map(
                StudentsScoresTable::getStudentId
                ).distinct().toList();

        String classId = subject.getLevel().getLevelID();

        Map<String, Students> eligibleStudentsById = new HashMap<>();

        Map<String, Students> foundById = new HashMap<>();

        for (Students student : studentsRepository.findByStudentIdIn(requestedIds)) {
            foundById.put(student.getStudentId(), student);
        }

        for (String id : requestedIds) {
            Students student = foundById.get(id);
            boolean inClass = student != null
                    && student.getLevel() != null
                    && classId.equals(student.getLevel().getLevelID());

            if (inClass && student.getStudentStatus() == StudentStatus.ACTIVE) {
                eligibleStudentsById.put(student.getStudentId(), student);
            }

        }

        if (eligibleStudentsById.isEmpty()) {
            loggingService.logGeneralActivity(LogType.SUBJECT_SCORE, LogAction.CREATE,
                    "No eligible students for " + subject.getSubjectName(), caller.getStaffId(), LogStatus.FAILED);
            throw new BadRequestException("No student was eligible to be scored for this subject");
        }

        // Pre-load in batch instead of querying per student inside the loop:
        // existing results for these students this term, then this subject's
        // existing scores on those results.
        List<String> studentIds = new ArrayList<>(eligibleStudentsById.keySet());

        Map<String, Results> resultsByStudentId = new HashMap<>();
        if (!studentIds.isEmpty()) {
            for (Results existing : resultsRepository.findAllBySemester_SemesterIDAndStudent_StudentIdIn(semesterId, studentIds)) {
                resultsByStudentId.put(existing.getStudent().getStudentId(), existing);
            }
        }


        Map<Long, SubjectScore> scoresByResultId = new HashMap<>();
        if (!resultsByStudentId.isEmpty()) {
            List<Long> existingResultIds = resultsByStudentId.values().stream()
                    .map(Results::getResultId)
                    .toList();
            for (SubjectScore existingScore : subjectScoreRepository
                    .findBySubject_SubjectIdAndResults_ResultIdIn(subjectId, existingResultIds)) {
                scoresByResultId.put(existingScore.getResults().getResultId(), existingScore);
            }
        }

        for (StudentsScoresTable score : scores) {

            Students student = eligibleStudentsById.get(score.getStudentId());
            if (student == null) {
                continue;
            }

            // Get or create Results for this student + semester + level
            Results result = resultsByStudentId.get(score.getStudentId());

            if (result == null) {

                result = new Results();
                result.setStudent(student);
                result.setLevel(subject.getLevel());
                result.setSemester(semester);
                result.setUpdatedBy(caller);
                result.setCreatedAt(LocalDate.now());
                result.setTotalScore(0.0);
                result.setAverageScore(0.0);
                resultsRepository.save(result);
                // Register it so a duplicate student id later in the same request reuses this row.
                resultsByStudentId.put(score.getStudentId(), result);
            }

            // A result created in this request has no scores yet, so the map lookup misses
            // and a new SubjectScore is used, matching the previous per-row query.
            SubjectScore subjectScore = scoresByResultId.computeIfAbsent(
                    result.getResultId(), id -> new SubjectScore());

            saveNewScore(subjectScore, ScoreRules.compute(score), result, subject, result.getStudent(), semester);

            affectedSubjectScores.add(subjectScore);
            affectedResults.add(result);
        }

        resultsRepository.saveAllAndFlush(affectedResults);
        subjectScoreRepository.saveAllAndFlush(affectedSubjectScores);

        // Totals, ready flag and class positions are rebuilt here, in the same transaction,
        // so they always include the scores just saved. (They used to be rebuilt by a
        // RabbitMQ consumer that could run before this transaction committed and read the
        // old scores, or miss newly created results entirely.)
        resultTotalsService.recalculate(affectedResults, subject.getLevel(), semesterId, caller);

        loggingService.logGeneralActivity(
                LogType.SUBJECT_SCORE, LogAction.CREATE,
                "Saved " + subject.getSubjectName() + " scores for " + subject.getLevel().getLevelName(),
                caller.getStaffId(), LogStatus.SUCCESS);
    }


    private static boolean sameSchool(Staffs staff, Institution institution) {
        return staff.getInstitution() != null && institution != null
                && Objects.equals(staff.getInstitution().getInstitutionId(), institution.getInstitutionId());
    }

    private static boolean canEnterScores(Staffs staff) {
        return staff.getRoles() != null && staff.getRoles().stream()
                .map(StaffRolesEntity::getStaffRole)
                .anyMatch(role -> role == StaffRoles.TEACHING_STAFF
                        || role == StaffRoles.PRINCIPAL
                        || role == StaffRoles.ADMINISTRATOR);
    }

    /*
     * Stores the marks and the scores derived from them. Class score, exam score and total are
     * computed on the server (ScoreRules); the values the client sends for them are ignored, so
     * the stored total always matches the marks.
     */
    public void saveNewScore(SubjectScore subjectScore, ComputedScores computed, Results result,
                             Subjects subject, Students student, Semester semester) {

        List<GradeSystem> bands = getOrderedCacheList(semester.getInstitution().getInstitutionId());

        subjectScore.setSubject(subject);
        subjectScore.setStudent(student);
        subjectScore.setResults(result);
        subjectScore.setProjectWork(computed.getProject());
        subjectScore.setClassTest1(computed.getClassTest1());
        subjectScore.setGroupWork(computed.getGroupWork());
        subjectScore.setClassTest2(computed.getClassTest2());
        subjectScore.setClassScore(computed.getClassScore());
        subjectScore.setExamScore(computed.getExam());
        subjectScore.setCalculatedExamScore(computed.getCalculatedExamScore());
        subjectScore.setSemester(semester);
        subjectScore.setGrade(
                UtilityClass.extractGrade(computed.getTotal(), bands)
        );
        subjectScore.setGradeDescriptor(
                UtilityClass.extractDescription(computed.getTotal(), bands)
        );
        subjectScore.setTotalScore(computed.getTotal());
    }

    //Load (Cached) list ordered by LowerRange, per institution
    private List<GradeSystem> getOrderedCacheList(String institutionId) {

        return ScoreRules.gradeCache.computeIfAbsent(institutionId, id ->
                gradeSystemRepository.findAllByInstitution_InstitutionId(id).stream()
                        .sorted(Comparator.comparing(GradeSystem::getLowerRange))
                        .toList());
    }
}
