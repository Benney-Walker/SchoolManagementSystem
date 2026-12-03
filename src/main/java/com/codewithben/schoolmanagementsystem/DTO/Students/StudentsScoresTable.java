package com.codewithben.schoolmanagementsystem.DTO.Students;

import com.codewithben.schoolmanagementsystem.exceptions.BadRequestException;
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
public record StudentsScoresTable (
        String studentId,
        String studentName,
        double classTest1Score,
        double classTest2Score,
        double groupWorkScore,
        double projectScore,
        double classScore,
        double examScore,
        double calculatedExamScore
        ) {

    public StudentsScoresTable {
        if (studentId == null || studentId.isEmpty()) {
            throw new BadRequestException("studentId cannot be null or empty");
        }

        if (classTest1Score < 0 || classTest2Score < 0 ||
                groupWorkScore < 0 || projectScore < 0 ||
                classScore < 0 || examScore < 0 || calculatedExamScore < 0) {
            throw new BadRequestException("All score values must not be negative");
        }
    }
}
