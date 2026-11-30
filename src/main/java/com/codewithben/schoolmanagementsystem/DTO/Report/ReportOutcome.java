package com.codewithben.schoolmanagementsystem.DTO.Report;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ReportOutcome {

    private GenerateStudentResult studentResult;

    private String problem;
}
