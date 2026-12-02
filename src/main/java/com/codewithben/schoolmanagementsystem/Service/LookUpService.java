package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.CodeNames;
import com.codewithben.schoolmanagementsystem.Entity.*;
import com.codewithben.schoolmanagementsystem.Repository.*;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LookUpService {

    private final StaffsRepository staffsRepository;

    private final GradeSystemRepository gradeSystemRepository;

    private final LevelRepository levelRepository;

    private final SemesterRepository semesterRepository;

    private final EntityID_generationRepository idRepo;

    private final SubjectsRepository subjectsRepository;

    private final ResultsRepository resultsRepository;

    private final StudentsRepository studentsRepository;

    private final InstitutiionRepository institutionRepository;

    public Staffs getStaffDetails(String staffId) {
        return staffsRepository.findByStaffId(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
    }

    public GradeSystem getGradeDetails(int id) {

        return gradeSystemRepository.findById((long) id)
                .orElseThrow(() -> new ResourceNotFoundException("Grading criteria not available in the system"));
    }

    public Level getLevelDetails(String levelId) {
        return levelRepository.findByLevelID(levelId)
                .orElseThrow(() -> new ResourceNotFoundException("Grade or class not found"));
    }

    public Semester getSemesterDetails(String semesterId) {
        return semesterRepository.findBySemesterID(semesterId)
                .orElseThrow(() -> new ResourceNotFoundException("Term not found"));
    }

    public long getCode(CodeNames codeNames, long entityCode) {
        EntityID_generation generateId = idRepo.findByEntityName(codeNames.name()).orElse(
                new EntityID_generation(codeNames.name(), entityCode)
        );

        long code = generateId.getCode();
        generateId.setCode(code + 1L);
        idRepo.save(generateId);
        return code;
    }

    public Subjects getSubjectDetails(String subjectId) {
        return subjectsRepository.findBySubjectId(subjectId)
                .orElseThrow(() -> new ResourceNotFoundException("Subject not found"));
    }

    public Results getResultDetails(String studentId, String semesterId) {
        return resultsRepository.findByStudent_StudentIdAndSemester_SemesterID(studentId, semesterId)
                .orElseThrow(() -> new ResourceNotFoundException("No result record found"));
    }

    public Students getStudentDetails(String studentId) {
        return studentsRepository.findByStudentId(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));
    }

    public Institution getInstitutionDetails(String institutionId) {
        return institutionRepository.findByInstitutionId(institutionId)
                .orElseThrow(() -> new ResourceNotFoundException("Institution not found"));
    }
}
