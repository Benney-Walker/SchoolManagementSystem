package com.codewithben.schoolmanagementsystem.Utility;

import com.codewithben.schoolmanagementsystem.DTO.Result.ComputedScores;
import com.codewithben.schoolmanagementsystem.DTO.Result.ScoreFieldErrors;
import com.codewithben.schoolmanagementsystem.DTO.Students.StudentsScoresTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScoreRulesTest {

    private static StudentsScoresTable row(String ct1, String ct2, String gw, String project, String exam) {
        StudentsScoresTable row = new StudentsScoresTable();
        row.setStudentId("STD100200");
        row.setClassTest1Score(ct1);
        row.setClassTest2Score(ct2);
        row.setGroupWorkScore(gw);
        row.setProjectScore(project);
        row.setExamScore(exam);
        return row;
    }

    @Test
    void derivedScoresAreComputedOnTheServer() {
        StudentsScoresTable row = row("25", "27", "18", "15", "75");
        row.setClassScore("50");            // whatever the client sends is ignored
        row.setCalculatedExamScore("50");

        ComputedScores computed = ScoreRules.compute(row);

        assertEquals(42.5, computed.getClassScore());          // (25+27+18+15)/2
        assertEquals(37.5, computed.getCalculatedExamScore()); // 75/2
        assertEquals(80.0, computed.getTotal());
    }

    @Test
    void decimalMarksAreAcceptedAndTotalsCarryNoFloatingPointNoise() {
        ComputedScores computed = ScoreRules.compute(row("12.5", "0.1", "0.2", "0", "0.4"));

        assertEquals(6.4, computed.getClassScore());
        assertEquals(0.2, computed.getCalculatedExamScore());
        assertEquals(6.6, computed.getTotal());
        assertTrue(ScoreRules.validate(row("12.5", "0.1", "0.2", "0", "0.4")).isEmpty());
    }

    @Test
    void maximumMarksGiveOneHundred() {
        assertTrue(ScoreRules.validate(row("30", "30", "20", "20", "100")).isEmpty());
        assertEquals(100.0, ScoreRules.compute(row("30", "30", "20", "20", "100")).getTotal());
    }

    @Test
    void outOfRangeMissingOrNonNumericMarksAreReportedPerField() {
        List<ScoreFieldErrors> errors = ScoreRules.validate(row("31", "-1", null, "abc", "100.5"));

        assertEquals(5, errors.size());
        assertEquals("Class test 1 score must be between 0 and 30", errors.get(0).getMessage());
        assertEquals("classTest2Score", errors.get(1).getField());
        assertEquals("Group work score is required", errors.get(2).getMessage());
        assertEquals("Project score must be a number", errors.get(3).getMessage());
        assertEquals("Exam score must be between 0 and 100", errors.get(4).getMessage());
        assertEquals("STD100200", errors.get(0).getStudentId());
    }

    @Test
    void nanAndInfinityAreRefused() {
        assertEquals(2, ScoreRules.validate(row("NaN", "Infinity", "1", "1", "1")).size());
    }

    @Test
    void missingStudentIdIsReported() {
        StudentsScoresTable row = row("1", "1", "1", "1", "1");
        row.setStudentId(" ");

        assertEquals("studentId", ScoreRules.validate(row).getFirst().getField());
        assertEquals(1, ScoreRules.validate(null).size());
    }
}
