package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.CodeNames;
import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.DTO.IDs.IdParameters;
import com.codewithben.schoolmanagementsystem.DTO.Subject.AddNewSubject;
import com.codewithben.schoolmanagementsystem.DTO.Subject.SubjectDTO;
import com.codewithben.schoolmanagementsystem.Entity.Level;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Entity.Subjects;
import com.codewithben.schoolmanagementsystem.Repository.LevelRepository;
import com.codewithben.schoolmanagementsystem.Repository.SubjectsRepository;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.Utility.UtilityClass;
import com.codewithben.schoolmanagementsystem.exceptions.ConflictException;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.Map;

@AllArgsConstructor
@Service
public class SubjectsService {

    private final LevelRepository levelRepository;

    private final LoggingService loggingService;

    private final SubjectsRepository subjectsRepository;

    private final LookUpService lookUpService;

    private final AuthenticatedStaffProvider staffProvider;

    public void addNewSubject(AddNewSubject request) {

        Staffs caller = staffProvider.getStaff();

        Level level = lookUpService.getLevelDetails(request.getGradeId());

        Subjects subject = subjectsRepository
                .findBySubjectNameAndLevel_LevelID(request.getSubjectName(), request.getGradeId()).orElse(null);
        if (subject != null) {
            throw new ConflictException("Subject already exists");
        }

        IdParameters parameters = UtilityClass.getIdPrefix(CodeNames.SUBJECT);

        Subjects subjects = new Subjects();
        String subjectId = parameters.getPrefix() + lookUpService.getCode(CodeNames.SUBJECT, parameters.getCode());
        subjects.setSubjectId(subjectId);
        subjects.setSubjectName(request.getSubjectName().toUpperCase());
        subjects.setLevel(level);
        subjectsRepository.saveAndFlush(subjects);

        loggingService.logGeneralActivity(
                LogType.SUBJECT, LogAction.CREATE,
                "Added subject: " + request.getSubjectName() + " for " + level.getLevelName(),
                caller.getStaffId(), LogStatus.SUCCESS);
    }

    public ResponseEntity<?> loadSubjectData(String subjectId, String staffId) {

        Subjects subject = subjectsRepository.findBySubjectId(subjectId).orElse(null);
        if (subject == null) {
            loggingService.logGeneralActivity(LogType.SUBJECT, LogAction.READ, "Subject not found", staffId, LogStatus.FAILED);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", "Subject not found"
            ));
        }

        loggingService.logGeneralActivity(
                LogType.SUBJECT, LogAction.READ, "Fetched subject data", staffId, LogStatus.SUCCESS);
        return ResponseEntity.ok( new SubjectDTO(
                subject.getSubjectId(),
                subject.getSubjectName(),
                subject.getLevel().getLevelID()
        ));
    }

    public ResponseEntity<?> updateSubjectData(SubjectDTO subjectDTO, String staffId) {

        Subjects subject = subjectsRepository.findBySubjectId(subjectDTO.getSubjectId()).orElse(null);
        if (subject == null) {
            loggingService.logGeneralActivity(LogType.SUBJECT, LogAction.UPDATE, "Invalid subject Id", staffId, LogStatus.FAILED);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", "Invalid Subject Id"
            ));
        }

        Level level = levelRepository.findByLevelID(subjectDTO.getLevelId()).orElse(null);
        if (level == null) {
            loggingService.logGeneralActivity(LogType.SUBJECT, LogAction.UPDATE, "Invalid class Id", staffId, LogStatus.FAILED);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", "Invalid class Id"
            ));
        }

        subject.setSubjectName(subjectDTO.getSubjectName());
        subject.setLevel(level);
        subjectsRepository.save(subject);

        loggingService.logGeneralActivity(
                LogType.SUBJECT, LogAction.UPDATE, "Updated subject: " + subject.getSubjectName() + " for " + level.getLevelName(), staffId, LogStatus.SUCCESS
        );
        return ResponseEntity.ok().build();
    }

    public ResponseEntity<?> deleteSubjectData(String subjectId, String staffId) {

        Subjects subject = subjectsRepository.findBySubjectId(subjectId).orElse(null);
        if (subject == null) {
            loggingService.logGeneralActivity(LogType.SUBJECT, LogAction.DELETE, "Invalid subject Id", staffId, LogStatus.FAILED);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", "Invalid Subject Id"
            ));
        }

        subjectsRepository.delete(subject);
        loggingService.logGeneralActivity(
                LogType.SUBJECT, LogAction.DELETE,
                "Deleted subject: " + subject.getSubjectName() + " for " + subject.getLevel().getLevelName(),
                staffId, LogStatus.SUCCESS);
        return ResponseEntity.ok().build();
    }
}
