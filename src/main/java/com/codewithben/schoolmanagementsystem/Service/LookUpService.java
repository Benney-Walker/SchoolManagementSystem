package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Entity.GradeSystem;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Repository.GradeSystemRepository;
import com.codewithben.schoolmanagementsystem.Repository.StaffsRepository;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LookUpService {

    private final StaffsRepository staffsRepository;

    private final GradeSystemRepository gradeSystemRepository;

    public Staffs getStaffDetails(String staffId) {
        return staffsRepository.findByStaffId(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
    }

    public GradeSystem getGradeDetails(int id) {

        return gradeSystemRepository.findById((long) id)
                .orElseThrow(() -> new ResourceNotFoundException("Grading criteria not available in the system"));
    }
}
