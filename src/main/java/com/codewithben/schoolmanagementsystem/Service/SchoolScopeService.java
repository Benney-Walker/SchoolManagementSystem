package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.StaffRoles;
import com.codewithben.schoolmanagementsystem.Entity.*;
import com.codewithben.schoolmanagementsystem.Repository.LevelRepository;
import com.codewithben.schoolmanagementsystem.Repository.SemesterRepository;
import com.codewithben.schoolmanagementsystem.Repository.StudentsRepository;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * Lookups limited to the caller's school (issue 2).
 *
 * Ids are sequential (ST100100, STD100200, LV..., SE...), so any id taken from a request must be
 * checked against the caller's school before it is read or changed. Another school's record
 * is answered exactly like a missing one (404), so responses don't reveal other schools' ids.
 *
 * Usage (the caller comes from AuthenticatedStaffProvider.getStaff()):
 * <pre>
 *   Level level = schoolScope.level(caller, levelId);   // throws ResourceNotFoundException
 * </pre>
 */
@Service
@RequiredArgsConstructor
public class SchoolScopeService {

    private final LevelRepository levelRepository;

    private final SemesterRepository semesterRepository;

    private final StudentsRepository studentsRepository;

    public Level level(Staffs staff, String levelId) {
        if (levelId == null) {
            throw new ResourceNotFoundException("Invalid class Id");
        }
        return levelRepository
                .findByLevelIDAndInstitution_InstitutionId(levelId, staff.getInstitution().getInstitutionId())
                .orElseThrow(() -> new ResourceNotFoundException("Invalid class Id"));
    }

    public Semester semester(Staffs staff, String semesterId) {
        Semester semester = semesterId == null ? null : semesterRepository.findBySemesterID(semesterId).orElse(null);
        if (semester == null || !sameSchool(staff, semester.getInstitution())) {
            throw new ResourceNotFoundException("Invalid term Id");
        }
        return semester;
    }

    public Students student(Staffs staff, String studentId) {
        if (studentId == null) {
            throw new ResourceNotFoundException("Invalid student Id");
        }
        return studentsRepository
                .findByStudentIdAndInstitution_InstitutionId(studentId, staff.getInstitution().getInstitutionId())
                .orElseThrow(() -> new ResourceNotFoundException("Invalid student Id"));
    }

    public static boolean sameSchool(Staffs staff, Institution institution) {
        return staff.getInstitution() != null && institution != null
                && Objects.equals(staff.getInstitution().getInstitutionId(), institution.getInstitutionId());
    }

    public static boolean hasAnyRole(Staffs staff, StaffRoles... roles) {
        if (staff.getRoles() == null) {
            return false;
        }
        for (StaffRolesEntity role : staff.getRoles()) {
            if (role == null || role.getStaffRole() == null) {
                continue;
            }
            for (StaffRoles wanted : roles) {
                if (role.getStaffRole() == wanted) {
                    return true;
                }
            }
        }
        return false;
    }
}
