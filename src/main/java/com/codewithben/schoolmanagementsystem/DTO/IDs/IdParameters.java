package com.codewithben.schoolmanagementsystem.DTO.IDs;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class IdParameters {

    private String prefix;

    private long code;
}
