package com.codewithben.schoolmanagementsystem.Utility;

import com.codewithben.schoolmanagementsystem.Constants.ConductRatings;
import com.codewithben.schoolmanagementsystem.Constants.Terms;
import com.codewithben.schoolmanagementsystem.DTO.Conduct.StudentConductReport;
import com.codewithben.schoolmanagementsystem.DTO.Report.GenerateStudentResult;
import com.codewithben.schoolmanagementsystem.DTO.Report.ReportOutcome;
import com.codewithben.schoolmanagementsystem.DTO.Report.SubjectReportDTO;
import com.codewithben.schoolmanagementsystem.DTO.Semester.TermContext;
import com.codewithben.schoolmanagementsystem.Entity.*;

import java.time.LocalDate;
import java.util.*;

public final class ReportUtil {

    private static final String TO_BE_ANNOUNCED = "To be announced";

    public static ReportOutcome assemble(Results result, Semester semester, TermContext termContext, int presentCount) {
        String problem = problemWith(result, semester);
        if (problem != null) {
            return new ReportOutcome(null, problem);
        }
        GenerateStudentResult reportCard = build(result, presentCount, termContext);
        reportCard.setStudentConductReport(getStudentConductReport(result.getConduct()));
        return new ReportOutcome(reportCard, null);
    }

    /** Why the report card can't be produced, or null when it can. */
    private static String problemWith(Results result, Semester semester) {
        if (result.getConduct() == null) {
            return "Student conducts not uploaded yet";
        }
        List<String> missing = missingSubjects(result);
        if (!missing.isEmpty()) {
            return "Results not complete: no score yet for " + String.join(", ", missing);
        }
        boolean thirdTerm = semester != null && Terms.THIRD_TERM == Terms.valueOf(semester.getSemesterName().toUpperCase(Locale.ROOT));
        if (thirdTerm && (result.getPromotionTo() == null || "-".equals(result.getPromotionTo()))) {
            return "Promotion activity not carried out";
        }
        return null;
    }

    /** Names of the class's current subjects the student has no score for, alphabetically. */
    private static List<String> missingSubjects(Results result) {
        Level level = result.getLevel();
        if (level == null || level.getSubjects() == null || level.getSubjects().isEmpty()) {
            return List.of();
        }
        Set<String> scored = new HashSet<>();
        if (result.getSubjectScores() != null) {
            for (SubjectScore score : result.getSubjectScores()) {
                if (score.getSubject() != null && score.getTotalScore() != null) {
                    scored.add(score.getSubject().getSubjectId());
                }
            }
        }
        List<String> missing = new ArrayList<>();
        for (Subjects subject : level.getSubjects()) {
            if (!scored.contains(subject.getSubjectId())) {
                missing.add(subject.getSubjectName());
            }
        }
        missing.sort(String.CASE_INSENSITIVE_ORDER);
        return missing;
    }

    private static GenerateStudentResult build(Results result, int presentCount, TermContext termContext) {
        Semester semester = result.getSemester();
        Level level = result.getLevel();
        String studentId = result.getStudent().getStudentId();

        List<SubjectReportDTO> scores = new ArrayList<>();
        for (SubjectScore subjectScore : result.getSubjectScores()) {
            scores.add(new SubjectReportDTO(
                    subjectScore.getSubject() == null ? "" : subjectScore.getSubject().getSubjectName(),
                    text(subjectScore.getClassScore()),
                    text(subjectScore.getCalculatedExamScore()),
                    text(subjectScore.getTotalScore()),
                    nullToEmpty(subjectScore.getGrade()),
                    nullToEmpty(subjectScore.getGradeDescriptor())
            ));
        }

        String instructorName = level.getStaff().getFirstName() + " " +
                level.getStaff().getLastName();

        String studentName = result.getStudent().getFirstName() + " " +
                result.getStudent().getLastName();

        return new GenerateStudentResult(
                studentId,
                studentName.toUpperCase(Locale.ROOT),
                level.getLevelName(),
                semester.getSemesterName(),
                text(result.getTotalScore()),
                text(result.getAverageScore()),
                nullToEmpty(result.getPosition()),
                semester.getAcademicYear(),
                String.valueOf(result.getClassSize()),
                semester.getSemesterEndDate().toString(),
                termContext.getResumingDate(),
                String.valueOf(presentCount),
                termContext.getTotalAttendance(),
                instructorName.toUpperCase(Locale.ROOT),
                LocalDate.now().toString(),
                result.getPromotionTo() == null ? "-" : result.getPromotionTo(),
                scores,
                null
        );
    }

    static String text(Double value) {
        return String.valueOf(value == null ? 0.0 : value);
    }

    static String nullToEmpty(String value) {
        return value == null ? "-" : value;
    }

    /** Conduct as printed on report cards; missing values come out empty rather than failing. */
    public static StudentConductReport getStudentConductReport(Conduct conduct) {
        return StudentConductReport.builder()
                .regular(ratingName(conduct.getRegular()))
                .punctual(ratingName(conduct.getPunctual()))
                .physicalAppearance(ratingName(conduct.getPhysicalAppearance()))
                .social(ratingName(conduct.getSocial()))
                .emotional(ratingName(conduct.getEmotional()))
                .cognitiveSkills(ratingName(conduct.getCognitiveSkills()))
                .facilitatorRemark(nullToEmpty(conduct.getClassTeacherRemark()))
                .peculiarIssue(nullToEmpty(conduct.getPeculiarIssue()))
                .build();
    }

    private static String ratingName(ConductRatings rating) {
        return rating == null ? "" : rating.name();
    }
}
