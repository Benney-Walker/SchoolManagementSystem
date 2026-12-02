package com.codewithben.schoolmanagementsystem.Controller;

import com.codewithben.schoolmanagementsystem.DTO.School.UpdateSchoolProfile;
import com.codewithben.schoolmanagementsystem.Service.SchoolProfileService;
import com.codewithben.schoolmanagementsystem.Utility.BrandingImages;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * School details printed on reports. Reads are open to every staff role; changes are limited
 * to PRINCIPAL and ADMINISTRATOR in SchoolProfileService.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class SchoolProfileController {

    private final SchoolProfileService schoolProfileService;

    @GetMapping("/v1/school-profile")
    public ResponseEntity<?> getSchoolProfile() {
        return ResponseEntity.ok(schoolProfileService.getProfile());
    }

    @PutMapping("/v1/school-profile")
    public ResponseEntity<?> updateSchoolProfile(@Valid @RequestBody UpdateSchoolProfile data) {
        return ResponseEntity.ok(schoolProfileService.updateProfile(data));
    }

    @PutMapping(value = "/v1/school-branding/{kind}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadBrandingImage(@PathVariable String kind,
                                                 @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(schoolProfileService.uploadImage(parseKind(kind), file));
    }

    @DeleteMapping("/v1/school-branding/{kind}")
    public ResponseEntity<?> deleteBrandingImage(@PathVariable String kind) {
        return ResponseEntity.ok(schoolProfileService.deleteImage(parseKind(kind)));
    }

    @GetMapping("/v1/school-branding/{kind}")
    public ResponseEntity<?> getBrandingImage(@PathVariable String kind) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(schoolProfileService.getImage(parseKind(kind)));
    }

    private static BrandingImages.Kind parseKind(String kind) {
        String name = kind == null ? "" : kind.trim().toLowerCase();
        return switch (name) {
            case "logo" -> BrandingImages.Kind.LOGO;
            case "signature" -> BrandingImages.Kind.SIGNATURE;
            default -> throw new ResourceNotFoundException("Unknown image type; use logo or signature");
        };
    }
}
