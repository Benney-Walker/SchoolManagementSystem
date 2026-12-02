package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.StaffRoles;
import com.codewithben.schoolmanagementsystem.Entity.Institution;
import com.codewithben.schoolmanagementsystem.Entity.Level;
import com.codewithben.schoolmanagementsystem.Entity.Results;
import com.codewithben.schoolmanagementsystem.Entity.Semester;
import com.codewithben.schoolmanagementsystem.Entity.StaffRolesEntity;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Entity.Subjects;
import com.codewithben.schoolmanagementsystem.Repository.LevelRepository;
import com.codewithben.schoolmanagementsystem.Repository.ResultsRepository;
import com.codewithben.schoolmanagementsystem.Repository.SemesterRepository;
import com.codewithben.schoolmanagementsystem.Repository.SubjectsRepository;
import com.codewithben.schoolmanagementsystem.exceptions.ForbiddenException;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Who may see results and report cards, and lookups limited to the caller's own school.
 *
 * Used by the four results views and the four report PDFs. They used to look up classes,
 * terms, subjects and students by id alone, so any logged-in staff member could read any
 * school's results (ids are sequential). Another school's record is answered exactly like a
 * missing one (404), so nothing about other schools leaks.
 *
 * Roles (Ben, 2026-11-27): every staff role except ACCOUNTANT.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResultAccessService {

    static final Set<StaffRoles> RESULT_VIEWERS =
            Set.of(StaffRoles.TEACHING_STAFF, StaffRoles.PRINCIPAL, StaffRoles.ADMINISTRATOR);

    private final LevelRepository levelRepository;

    private final SemesterRepository semesterRepository;

    private final SubjectsRepository subjectsRepository;

    private final ResultsRepository resultsRepository;

    /** Refuses (403) a caller who may not view results: accountants. */
    public void requireViewer(Staffs staff) {
        if (!canViewResults(staff)) {
            throw new ForbiddenException("You are not allowed to view results");
        }
    }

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

    /** A subject of the given class (and therefore of the caller's school). */
    public Subjects subject(String subjectId, Level level) {
        Subjects subject = subjectId == null ? null : subjectsRepository.findBySubjectId(subjectId).orElse(null);
        if (subject == null || subject.getLevel() == null
                || !Objects.equals(subject.getLevel().getLevelID(), level.getLevelID())) {
            throw new ResourceNotFoundException("Invalid subject Id");
        }
        return subject;
    }

    /*
     * A student's result for a term at the caller's school. A list lookup, so a duplicated
     * result row (possible from concurrent score saves) doesn't turn every report card for
     * that student into a 500.
     */
    public Results studentResult(Staffs staff, String studentId, Semester semester) {
        List<Results> found = studentId == null ? List.of() : resultsRepository
                .findAllBySemester_SemesterIDAndStudent_StudentIdIn(semester.getSemesterID(), List.of(studentId));
        if (found.size() > 1) {
            log.warn("Student {} has {} results for term {}; using the first", studentId, found.size(), semester.getSemesterID());
        }
        Results result = found.isEmpty() ? null : found.getFirst();
        if (result == null || result.getStudent() == null || !sameSchool(staff, result.getStudent().getInstitution())) {
            throw new ResourceNotFoundException("No record found for this student for this term");
        }
        return result;
    }

    static boolean canViewResults(Staffs staff) {
        return staff.getRoles() != null && staff.getRoles().stream()
                .map(StaffRolesEntity::getStaffRole)
                .anyMatch(RESULT_VIEWERS::contains);
    }

    static boolean sameSchool(Staffs staff, Institution institution) {
        return staff.getInstitution() != null && institution != null
                && Objects.equals(staff.getInstitution().getInstitutionId(), institution.getInstitutionId());
    }
}
