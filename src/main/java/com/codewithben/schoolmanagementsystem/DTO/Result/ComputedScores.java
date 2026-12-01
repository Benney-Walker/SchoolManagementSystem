package com.codewithben.schoolmanagementsystem.DTO.Result;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComputedScores {

    private double classTest1;

    private double classTest2;

    private double groupWork;

    private double project;

    private double exam;

    private double classScore;

    private double calculatedExamScore;

    private double total;
}
