package com.codewithben.schoolmanagementsystem.Utility;

import com.codewithben.schoolmanagementsystem.DTO.Result.ComputedScores;
import com.codewithben.schoolmanagementsystem.DTO.Students.StudentsScoresTable;
import com.codewithben.schoolmanagementsystem.Entity.GradeSystem;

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

    /** Computes the stored scores of a row that passed. */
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
