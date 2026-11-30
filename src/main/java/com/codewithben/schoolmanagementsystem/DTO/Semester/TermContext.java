package com.codewithben.schoolmanagementsystem.DTO.Semester;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TermContext {

    private String totalAttendance;

    private String resumingDate;
}
