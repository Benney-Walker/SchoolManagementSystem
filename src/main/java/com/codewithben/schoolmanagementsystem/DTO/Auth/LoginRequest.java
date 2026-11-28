package com.codewithben.schoolmanagementsystem.DTO.Auth;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequest {

    @NotBlank(message = "Staff Id cannot be empty")
    private String staffId;

    @NotBlank(message = "Password cannot be empty")
    private String password;
}
