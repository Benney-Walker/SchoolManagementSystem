package com.codewithben.schoolmanagementsystem.DTO.Students;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/*
 * One student's marks for a subject. Validated in ScoresService with ScoreRules, not with
 * Bean Validation annotations: those don't run for a List request body. classScore and
 * calculatedExamScore are returned when loading scores; on save they're ignored and
 * recomputed from the marks.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentsScoresTable {

    @NotBlank(message = "Student Id can not be empty")
    private String studentId;

    private String studentName;

    @Positive(message = "Class test 1 score can't be negative")
    private double classTest1Score;

    @Positive(message = "Class test  2 score can't be negative")
    private double classTest2Score;

    @Positive(message = "Group work score can't be negative")
    private double groupWorkScore;

    @Positive(message = "Project score can't be negative")
    private double projectScore;

    @Positive(message = "Class score can't be negative")
    private double classScore;

    @Positive(message = "Exam score can't be negative")
    private double examScore;

    @Positive(message = "Calculated exam score can't be negative")
    private String calculatedExamScore;
}
