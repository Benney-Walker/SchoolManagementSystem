package com.codewithben.schoolmanagementsystem.Utility;

import com.codewithben.schoolmanagementsystem.DTO.Result.ComputedScores;
import com.codewithben.schoolmanagementsystem.DTO.Students.StudentsScoresTable;
import com.codewithben.schoolmanagementsystem.Entity.SubjectScore;
import com.codewithben.schoolmanagementsystem.exceptions.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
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
        assertDoesNotThrow(() -> ScoreRules.checkMarks(row(30, 30, 20, 20, 100)));
        assertEquals(100.0, ScoreRules.compute(row(30, 30, 20, 20, 100)).getTotal());
    }

    @Test
    void decimalMarksWithinTheirMaximumPass() {
        assertDoesNotThrow(() -> ScoreRules.checkMarks(row(12.5, 0.1, 0.2, 0, 0.4)));
    }

    @Test
    void marksAboveTheirMaximumAreRefusedNamingTheMarkAndStudent() {
        BadRequestException classTest = assertThrows(BadRequestException.class,
                () -> ScoreRules.checkMarks(row(31, 0, 0, 0, 0)));
        assertEquals("Class test 1 score must be between 0 and 30 (student STD100200)", classTest.getMessage());

        BadRequestException groupWork = assertThrows(BadRequestException.class,
                () -> ScoreRules.checkMarks(row(0, 0, 20.1, 0, 0)));
        assertEquals("Group work score must be between 0 and 20 (student STD100200)", groupWork.getMessage());

        BadRequestException exam = assertThrows(BadRequestException.class,
                () -> ScoreRules.checkMarks(row(0, 0, 0, 0, 100.5)));
        assertEquals("Exam score must be between 0 and 100 (student STD100200)", exam.getMessage());
    }

    @Test
    void nanAndInfinityAreRefused() {
        assertThrows(BadRequestException.class, () -> ScoreRules.checkMarks(row(Double.NaN, 0, 0, 0, 0)));
        assertThrows(BadRequestException.class,
                () -> ScoreRules.checkMarks(row(0, 0, 0, 0, Double.POSITIVE_INFINITY)));
    }

    @Test
    void anEmptyRowIsRefused() {
        assertThrows(BadRequestException.class, () -> ScoreRules.checkMarks(null));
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

    @Test
    void aStudentWithoutSavedScoresGetsARowOfZeros() {
        StudentsScoresTable sheetRow = ScoreRules.toScoreRow(STUDENT_ID, "AMA MENSAH", null);

        assertEquals(STUDENT_ID, sheetRow.studentId());
        assertEquals("AMA MENSAH", sheetRow.studentName());
        assertEquals(0.0, sheetRow.examScore());
        assertEquals(0.0, sheetRow.classScore());
    }

    @Test
    void aStudentsSavedScoresAreCopiedAndMissingOnesShowAsZero() {
        SubjectScore saved = new SubjectScore();
        saved.setClassTest1(25.0);
        saved.setClassTest2(27.0);
        saved.setGroupWork(18.0);
        saved.setProjectWork(15.0);
        saved.setClassScore(42.5);
        saved.setExamScore(75.0);

        StudentsScoresTable sheetRow = ScoreRules.toScoreRow(STUDENT_ID, "AMA MENSAH", saved);

        assertEquals(25.0, sheetRow.classTest1Score());
        assertEquals(15.0, sheetRow.projectScore());
        assertEquals(42.5, sheetRow.classScore());
        assertEquals(75.0, sheetRow.examScore());
        assertEquals(0.0, sheetRow.calculatedExamScore());
    }
}
