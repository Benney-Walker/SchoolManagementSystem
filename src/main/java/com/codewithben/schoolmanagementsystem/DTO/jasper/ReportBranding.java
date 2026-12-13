package com.codewithben.schoolmanagementsystem.DTO.jasper;

import java.awt.image.BufferedImage;

public record ReportBranding(
        String schoolName,
        String motto,
        String address,
        BufferedImage logo,
        BufferedImage signature
) {
}
