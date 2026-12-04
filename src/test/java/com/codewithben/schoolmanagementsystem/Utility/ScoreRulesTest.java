package com.codewithben.schoolmanagementsystem.Utility;

import com.codewithben.schoolmanagementsystem.DTO.Result.ComputedScores;
import com.codewithben.schoolmanagementsystem.DTO.Students.StudentsScoresTable;
import com.codewithben.schoolmanagementsystem.exceptions.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScoreRulesTest {

    private static final String STUDENT_ID = "STD100200";

    private static StudentsScoresTable row(double classTest1, double classTest2, double groupWork,
                                           double project, double exam) {
        return new StudentsScoresTable(STUDENT_ID, "Ama Mensah",
                classTest1, classTest2, groupWork, project, 0, exam, 0);
    }

    @Test
    void derivedScoresAreComputedOnTheServer() {
        // Whatever the client sends as class score and exam score (50 here) is ignored.
        StudentsScoresTable row = new StudentsScoresTable(STUDENT_ID, "Ama Mensah",
                25, 27, 18, 15, 50, 75, 50);

        ComputedScores computed = ScoreRules.compute(row);

        assertEquals(42.5, computed.getClassScore());          // (25+27+18+15)/2
        assertEquals(37.5, computed.getCalculatedExamScore()); // 75/2
        assertEquals(80.0, computed.getTotal());
    }

    @Test
    void decimalMarksAreAcceptedAndTotalsCarryNoFloatingPointNoise() {
        ComputedScores computed = ScoreRules.compute(row(12.5, 0.1, 0.2, 0, 0.4));

        assertEquals(6.4, computed.getClassScore());
        assertEquals(0.2, computed.getCalculatedExamScore());
        assertEquals(6.6, computed.getTotal());
    }

    @Test
    void maximumMarksGiveOneHundred() {
        assertEquals(100.0, ScoreRules.compute(row(30, 30, 20, 20, 100)).getTotal());
    }

    @Test
    void negativeMarksAreRefusedWhenTheRowIsBuilt() {
        assertThrows(BadRequestException.class, () -> row(-1, 0, 0, 0, 0));
        assertThrows(BadRequestException.class, () -> row(0, 0, 0, 0, -0.5));
    }

    @Test
    void missingStudentIdIsRefusedWhenTheRowIsBuilt() {
        assertThrows(BadRequestException.class,
                () -> new StudentsScoresTable("", "Ama Mensah", 1, 1, 1, 1, 0, 1, 0));
        assertThrows(BadRequestException.class,
                () -> new StudentsScoresTable(null, "Ama Mensah", 1, 1, 1, 1, 0, 1, 0));
    }
}
