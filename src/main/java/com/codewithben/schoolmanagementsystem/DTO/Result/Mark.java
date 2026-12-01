package com.codewithben.schoolmanagementsystem.DTO.Result;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Mark {

    private String label;

    private String raw;

    private double max;

    public String problem() {
        if (raw == null || raw.isBlank()) {
            return label + " score is required";
        }
        double value;
        try {
            value = Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return label + " score must be a number";
        }
        if (Double.isNaN(value) || Double.isInfinite(value) || value < 0 || value > max) {
            return label + " score must be between 0 and " + (int) max;
        }
        return null;
    }

    public double value() {
        return Double.parseDouble(raw.trim());
    }
}
