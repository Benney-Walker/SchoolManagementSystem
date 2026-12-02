package com.codewithben.schoolmanagementsystem.Controller;

import com.codewithben.schoolmanagementsystem.Constants.*;
import com.codewithben.schoolmanagementsystem.DTO.Auth.InstitutionRegistrationDTO;
import com.codewithben.schoolmanagementsystem.DTO.Auth.RefreshRequest;
import com.codewithben.schoolmanagementsystem.DTO.Staff.NewPrincipal;
import com.codewithben.schoolmanagementsystem.DTO.Auth.LoginRequest;
import com.codewithben.schoolmanagementsystem.Entity.Institution;
import com.codewithben.schoolmanagementsystem.Repository.InstitutiionRepository;
import com.codewithben.schoolmanagementsystem.Service.InstitutionService;
import com.codewithben.schoolmanagementsystem.Service.LoggingService;
import com.codewithben.schoolmanagementsystem.Service.StaffService;
import com.codewithben.schoolmanagementsystem.Utility.JwtUtility;
import com.codewithben.schoolmanagementsystem.exceptions.ConflictException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {
    private final InstitutionService institutionService;

    private final StaffService staffService;

    private final InstitutiionRepository institutiionRepository;

    private final LoggingService loggingService;

    @Value("${subscription.code}")
    private String subscriptionCode;

    @PostMapping("/v1/school-subscription")
    public ResponseEntity<?> schoolSubscription(@RequestBody InstitutionRegistrationDTO data) {

        if (!data.getSubscriptionCode().equals(subscriptionCode)) {
            throw new ConflictException("Invalid subscription code");
        }

        return ResponseEntity.ok(institutionService.addNewInstitution(data.getInstitutionName()));
    }

    @PostMapping("/v1/enroll-new-principal")
    public ResponseEntity<?> newPrincipal(@RequestBody NewPrincipal newPrincipal) {

        return ResponseEntity.ok(staffService.addNewPrincipal(newPrincipal));
    }

    @PostMapping("/v1/staff-login")
    public ResponseEntity<?> staffAuthentication(@Valid @RequestBody LoginRequest loginRequest) {

        return ResponseEntity.ok(staffService.staffAuthentication(loginRequest));
    }

    @PostMapping("/v1/refresh-token")
    public ResponseEntity<?> refreshAccessToken(@Valid @RequestBody RefreshRequest refreshRequest) {

        return ResponseEntity.ok(Map.of(
                "authToken", staffService.getRefreshToken(refreshRequest)
        ));
    }
}
