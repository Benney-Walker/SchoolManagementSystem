package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.Constants.StaffRoles;
import com.codewithben.schoolmanagementsystem.DTO.School.SchoolProfileDTO;
import com.codewithben.schoolmanagementsystem.DTO.School.UpdateSchoolProfile;
import com.codewithben.schoolmanagementsystem.Entity.Institution;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Repository.InstitutiionRepository;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.Utility.BrandingImages;
import com.codewithben.schoolmanagementsystem.exceptions.BadRequestException;
import com.codewithben.schoolmanagementsystem.exceptions.ForbiddenException;
import com.codewithben.schoolmanagementsystem.exceptions.InternalServerError;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;

/**
 * The school details printed on reports: name (already on the institution), motto, address,
 * logo and principal's signature.
 *
 * Any staff member may read the profile; only PRINCIPAL and ADMINISTRATOR may change it.
 * The /api/admin prefix admits every staff role, so the role is checked here.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SchoolProfileService {

    private static final Set<StaffRoles> EDITORS = Set.of(StaffRoles.PRINCIPAL, StaffRoles.ADMINISTRATOR);

    private static final String PNG_CONTENT_TYPE = "image/png";

    private final InstitutiionRepository institutionRepository;
    private final ObjectStorageService storage;
    private final BrandingAssetService brandingAssetService;
    private final LoggingService loggingService;
    private final AuthenticatedStaffProvider staffProvider;

    public SchoolProfileDTO getProfile() {
        Staffs staff = staffProvider.getStaff();
        return toDto(staff.getInstitution());
    }

    public SchoolProfileDTO updateProfile(UpdateSchoolProfile data) {
        Staffs staff = staffProvider.getStaff();
        requireEditor(staff, "update the school profile");

        Institution institution = staff.getInstitution();
        institution.setMotto(blankToNull(data.getMotto()));
        institution.setAddress(blankToNull(data.getAddress()));
        institutionRepository.save(institution);

        loggingService.logGeneralActivity(LogType.INSTITUTION, LogAction.UPDATE,
                "Updated school motto and address", staff.getStaffId(), LogStatus.SUCCESS);
        return toDto(institution);
    }

    public SchoolProfileDTO uploadImage(BrandingImages.Kind kind, MultipartFile file) {
        Staffs staff = staffProvider.getStaff();
        requireEditor(staff, "upload the school " + kind.label());
        if (!storage.isConfigured()) {
            // Was 503; there is no 503 exception, and the profile's uploadsEnabled=false
            // already tells the client to hide the upload.
            throw new InternalServerError("File storage is not configured. Contact support");
        }

        byte[] png;
        try {
            png = BrandingImages.prepare(file == null ? null : file.getBytes(), kind);
        } catch (BrandingImages.InvalidImageException e) {
            throw new BadRequestException(e.getMessage());
        } catch (IOException e) {
            log.error("Could not read uploaded {} for {}", kind.label(), staff.getStaffId(), e);
            throw new BadRequestException("Could not read the uploaded file");
        }

        Institution institution = staff.getInstitution();
        String key = "institutions/" + institution.getInstitutionId() + "/branding/"
                + kind.label() + "-" + UUID.randomUUID() + ".png";

        String newUrl;
        try {
            newUrl = storage.put(key, png, PNG_CONTENT_TYPE);
        } catch (RuntimeException e) {
            log.error("Could not store school {} for institution {}", kind.label(), institution.getInstitutionId(), e);
            loggingService.logGeneralActivity(LogType.INSTITUTION, LogAction.UPDATE,
                    "Could not store school " + kind.label(), staff.getStaffId(), LogStatus.FAILED);
            // Was 502; there is no 502 exception.
            throw new InternalServerError("Could not save the " + kind.label() + ". Try again later");
        }

        String oldUrl = currentUrl(institution, kind);
        setUrl(institution, kind, newUrl);
        try {
            institutionRepository.save(institution);
        } catch (RuntimeException e) {
            // Don't leave an unreferenced file behind if the URL couldn't be saved.
            deleteQuietly(newUrl);
            throw e;
        }

        BufferedImage stored = BrandingImages.decode(png);
        if (stored != null) {
            brandingAssetService.put(newUrl, stored);
        }
        if (oldUrl != null) {
            brandingAssetService.evict(oldUrl);
            deleteQuietly(oldUrl);
        }

        loggingService.logGeneralActivity(LogType.INSTITUTION, LogAction.UPDATE,
                "Uploaded school " + kind.label(), staff.getStaffId(), LogStatus.SUCCESS);
        return toDto(institution);
    }

    public SchoolProfileDTO deleteImage(BrandingImages.Kind kind) {
        Staffs staff = staffProvider.getStaff();
        requireEditor(staff, "remove the school " + kind.label());

        Institution institution = staff.getInstitution();
        String oldUrl = currentUrl(institution, kind);
        if (oldUrl == null) {
            return toDto(institution);
        }

        setUrl(institution, kind, null);
        institutionRepository.save(institution);
        brandingAssetService.evict(oldUrl);
        deleteQuietly(oldUrl);

        loggingService.logGeneralActivity(LogType.INSTITUTION, LogAction.DELETE,
                "Removed school " + kind.label(), staff.getStaffId(), LogStatus.SUCCESS);
        return toDto(institution);
    }

    /** The stored image as PNG bytes, for previews in the desktop app; 404 when none is uploaded. */
    public byte[] getImage(BrandingImages.Kind kind) {
        Staffs staff = staffProvider.getStaff();
        String url = currentUrl(staff.getInstitution(), kind);
        return brandingAssetService.getImage(url)
                .map(BrandingImages::toPng)
                .orElseThrow(() -> new ResourceNotFoundException("No " + kind.label() + " uploaded"));
    }

    private SchoolProfileDTO toDto(Institution institution) {
        return SchoolProfileDTO.builder()
                .schoolName(institution.getInstitutionName())
                .motto(institution.getMotto())
                .address(institution.getAddress())
                .hasLogo(institution.getReportLogoUrl() != null)
                .hasSignature(institution.getReportSignatureUrl() != null)
                .uploadsEnabled(storage.isConfigured())
                .build();
    }

    private static boolean canEdit(Staffs staff) {
        return staff.getRoles() != null
                && staff.getRoles().stream().anyMatch(role -> EDITORS.contains(role.getStaffRole()));
    }

    private static String currentUrl(Institution institution, BrandingImages.Kind kind) {
        return kind == BrandingImages.Kind.LOGO ? institution.getReportLogoUrl() : institution.getReportSignatureUrl();
    }

    private static void setUrl(Institution institution, BrandingImages.Kind kind, String url) {
        if (kind == BrandingImages.Kind.LOGO) {
            institution.setReportLogoUrl(url);
        } else {
            institution.setReportSignatureUrl(url);
        }
    }

    private void deleteQuietly(String url) {
        try {
            storage.delete(url);
        } catch (RuntimeException e) {
            log.warn("Could not delete old branding file {}; it can be removed from the bucket by hand", url, e);
        }
    }

    private static void requireEditor(Staffs staff, String action) {
        if (!canEdit(staff)) {
            throw new ForbiddenException("Only the principal or an administrator can " + action);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
