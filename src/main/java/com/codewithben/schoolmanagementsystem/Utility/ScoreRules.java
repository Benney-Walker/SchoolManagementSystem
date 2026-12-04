package com.codewithben.schoolmanagementsystem.Utility;

import com.codewithben.schoolmanagementsystem.DTO.Result.ComputedScores;
import com.codewithben.schoolmanagementsystem.DTO.Result.Mark;
import com.codewithben.schoolmanagementsystem.DTO.Students.StudentsScoresTable;
import com.codewithben.schoolmanagementsystem.Entity.GradeSystem;
import com.codewithben.schoolmanagementsystem.Entity.SubjectScore;
import com.codewithben.schoolmanagementsystem.exceptions.BadRequestException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Validates one student's score row and computes the derived scores on the server.
 *
 * Raw marks and their maximums: class test 1 and 2 (30 each), group work and project (20 each),
 * exam (100). Derived, never taken from the client:
 *   class score  = (class test 1 + class test 2 + group work + project) / 100 * 50
 *   exam score   = exam / 100 * 50
 *   total        = class score + exam score
 * Each is rounded to one decimal place, which is also how the desktop app displays them.
 *
 * Kept free of Spring so it can be unit-tested. Bean Validation on the request DTO does not run
 * for a List request body, so this is where score input is actually checked.
 */
public final class ScoreRules {

    public static final Map<String, List<GradeSystem>> gradeCache = new ConcurrentHashMap<>();

    private static final double CLASS_TEST_MAXIMUM = 30;

    private static final double GROUP_WORK_MAXIMUM = 20;

    private static final double PROJECT_MAXIMUM = 20;

    private static final double EXAM_MAXIMUM = 100;

    /**
     * Refuses (400) a row with a mark outside 0..its maximum. The record already refuses negative
     * marks, but not marks above the maximum: without this an exam of 150 saves a total above 100.
     */
    public static void checkMarks(StudentsScoresTable row) {
        if (row == null) {
            throw new BadRequestException("Score records cannot contain empty rows");
        }
        for (Mark mark : marks(row)) {
            if (!isWithinRange(mark)) {
                throw new BadRequestException(mark.label() + " score must be between 0 and "
                        + (int) mark.max() + " (student " + row.studentId() + ")");
            }
        }
    }

    /** Computes the stored scores of a row that passed {@link #checkMarks}. */
    public static ComputedScores compute(StudentsScoresTable row) {

        double classTest1 = row.classTest1Score();
        double classTest2 = row.classTest2Score();
        double groupWork = row.groupWorkScore();
        double project = row.projectScore();
        double exam = row.examScore();

        double classScore = round((classTest1 + classTest2 + groupWork + project) / 100.0 * 50.0);
        double calculatedExamScore = round(exam / 100.0 * 50.0);
        return new ComputedScores(
                classTest1, classTest2, groupWork, project, exam,
                classScore, calculatedExamScore, round(classScore + calculatedExamScore)
        );
    }

    /** A student's row on the score sheet: their stored scores, or zeros when none are saved yet. */
    public static StudentsScoresTable toScoreRow(String studentId, String studentName, SubjectScore score) {
        if (score == null) {
            return new StudentsScoresTable(studentId, studentName, 0, 0, 0, 0, 0, 0, 0);
        }
        return new StudentsScoresTable(
                studentId,
                studentName,
                orZero(score.getClassTest1()),
                orZero(score.getClassTest2()),
                orZero(score.getGroupWork()),
                orZero(score.getProjectWork()),
                orZero(score.getClassScore()),
                orZero(score.getExamScore()),
                orZero(score.getCalculatedExamScore()));
    }

    // The entity's scores are Double; a missing one would fail unboxing into the record.
    private static double orZero(Double value) {
        return value == null ? 0 : value;
    }

    private static List<Mark> marks(StudentsScoresTable row) {
        return List.of(
                new Mark("Class test 1", row.classTest1Score(), CLASS_TEST_MAXIMUM),
                new Mark("Class test 2", row.classTest2Score(), CLASS_TEST_MAXIMUM),
                new Mark("Group work", row.groupWorkScore(), GROUP_WORK_MAXIMUM),
                new Mark("Project", row.projectScore(), PROJECT_MAXIMUM),
                new Mark("Exam", row.examScore(), EXAM_MAXIMUM));
    }

    // NaN fails both comparisons, so "NaN" sent as a string is refused too.
    private static boolean isWithinRange(Mark mark) {
        return mark.raw() >= 0 && mark.raw() <= mark.max();
    }

    public static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    // Drop an institution's cached grade bands so the next lookup reloads them.
    // Call after any create/update/delete of that institution's grading criteria.
    public static void evictGradeCache(String institutionId) {
        if (institutionId != null) {
            gradeCache.remove(institutionId);
        }
    }
}
