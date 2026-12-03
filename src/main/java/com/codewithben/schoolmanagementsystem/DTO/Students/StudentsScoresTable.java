package com.codewithben.schoolmanagementsystem.DTO.Students;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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

    @NotEmpty(message = "Class test 1 can't be empty")
    private String classTest1Score;

    @NotEmpty(message = "Class test 2 can't be empty")
    private String classTest2Score;

    @NotEmpty(message = "Group work can't be empty")
    private String groupWorkScore;

    @NotEmpty(message = "Project score can't be empty")
    private String projectScore;

    @NotEmpty(message = "Class score can't be empty")
    private String classScore;

    @NotEmpty(message = "Exam score can't be empty")
    private String examScore;

    @NotEmpty(message = "Calculated exam score can't be empty")
    private String calculatedExamScore;
}
