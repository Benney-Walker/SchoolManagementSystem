package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.DTO.Result.GradingCriteria;
import com.codewithben.schoolmanagementsystem.Entity.GradeSystem;
import com.codewithben.schoolmanagementsystem.Entity.Institution;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Repository.GradeSystemRepository;
import com.codewithben.schoolmanagementsystem.Repository.InstitutiionRepository;
import com.codewithben.schoolmanagementsystem.Repository.StaffsRepository;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.Utility.GradeBands;
import com.codewithben.schoolmanagementsystem.Utility.UtilityClass;
import com.codewithben.schoolmanagementsystem.exceptions.BadRequestException;
import com.codewithben.schoolmanagementsystem.exceptions.ConflictException;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@AllArgsConstructor
@Service
public class InstitutionService {
    private final UtilityClass utilityClass;

    private final InstitutiionRepository institutiionRepository;

    private final GradeSystemRepository gradeSystemRepository;

    private final StaffsRepository staffsRepository;

    private final LoggingService loggingService;

    private final AuthenticatedStaffProvider staffProvider;


    public ResponseEntity<?> addNewInstitution(String institutionName) {
        Institution institution = institutiionRepository.findByInstitutionName(institutionName).orElse(null);
        if (institution == null) {
            institution = new Institution();
            String id = utilityClass.generateEntityId("INSTITUTION");
            institution.setInstitutionId(id);
            institution.setInstitutionName(institutionName.toUpperCase());
            institution.setBroadcastHeader("::" + institutionName.toUpperCase() + ":: ");
            institutiionRepository.save(institution);
            return ResponseEntity.ok(id);
        }

        return ResponseEntity.status(HttpStatus.CONFLICT).body("Institution already exist");
    }

    public void saveGradingCriteria(GradingCriteria gradingCriteria) {

        Staffs caller = staffProvider.getStaff();

        GradeSystem criteria =
                gradeSystemRepository.findByGradeAndInstitution_InstitutionId(
                        gradingCriteria.getGrade(),
                        caller.getInstitution().getInstitutionId()
                ).orElse(null);

        if (criteria != null) {
            throw new ConflictException("Criteria already exist");
        }

        checkBand(gradingCriteria, null, caller.getInstitution().getInstitutionId());


        GradeSystem gradeSystem = new GradeSystem();
        gradeSystem.setLowerRange(gradingCriteria.getLowerRange());
        gradeSystem.setUpperRange(gradingCriteria.getUpperRange());
        gradeSystem.setGrade(gradingCriteria.getGrade());
        gradeSystem.setGradeDescription(gradingCriteria.getGradeDescription());
        gradeSystem.setInstitution(caller.getInstitution());
        gradeSystemRepository.save(gradeSystem);
        utilityClass.evictGradeCache(caller.getInstitution().getInstitutionId());

        loggingService.logGeneralActivity(LogType.GRADE, LogAction.CREATE, "Saved new grading criteria", caller.getStaffId(), LogStatus.SUCCESS);
    }

    public List<GradingCriteria> loadAllGradingCriteria() {

        Staffs caller = staffProvider.getStaff();

        List<GradeSystem> gradingList =
                gradeSystemRepository.findAllByInstitution_InstitutionId(caller.getInstitution().getInstitutionId());
        if(gradingList == null || gradingList.isEmpty()){
            throw new ResourceNotFoundException("Institution has no grading criteria set");
        }

        List<GradingCriteria> gradingCriteriaList = new ArrayList<>();
        //Retrieve all criteria
        for(GradeSystem grading : gradingList){

            GradingCriteria gradingCriteria = GradingCriteria.builder()
                    .id(grading.getId())
                    .grade(grading.getGrade())
                    .gradeDescription(grading.getGradeDescription())
                    .lowerRange(grading.getLowerRange())
                    .upperRange(grading.getUpperRange())
                    .build();

            gradingCriteriaList.add(gradingCriteria);
        }

        return gradingCriteriaList;
    }

    public void updateGradingCriteria(GradingCriteria request) {

        Staffs caller = staffProvider.getStaff();
        GradeSystem criteria = utilityClass.getGradeDetails(request.getId());

        if (caller.getInstitution().getInstitutionId().equals(criteria.getInstitution().getInstitutionId())) {
            throw new ResourceNotFoundException("Grading criteria not found");
        }

        // Renaming a band to another band's grade would leave two bands with one grade.
        GradeSystem sameGrade = gradeSystemRepository
                .findByGradeAndInstitution_InstitutionId(request.getGrade(), caller.getInstitution().getInstitutionId())
                .orElse(null);
        if (sameGrade != null && sameGrade.getId() != criteria.getId()) {
            throw new ConflictException("Grade criteria is appearing more than one");
        }

        checkBand(request, criteria.getId(), caller.getInstitution().getInstitutionId());


        criteria.setLowerRange(request.getLowerRange());
        criteria.setUpperRange(request.getUpperRange());
        criteria.setGrade(request.getGrade());
        criteria.setGradeDescription(request.getGradeDescription());
        gradeSystemRepository.save(criteria);
        utilityClass.evictGradeCache(criteria.getInstitution().getInstitutionId());

        loggingService.logGeneralActivity(
                LogType.GRADE, LogAction.UPDATE,
                "Updated " + request.getGrade() + " criteria",
                caller.getStaffId(), LogStatus.SUCCESS);
    }

    /*
     * A band must have lower <= upper within 0-100 (400) and must not overlap another band of
     * the school (409); sharing one end point is allowed (GradeBands). Overlapping or reversed
     * bands made the grade a score got depend on the order bands were loaded.
     */
    private void checkBand(GradingCriteria band, Integer ignoreId, String institutionId) {
        String rangeProblem = GradeBands.rangeProblem(band.getLowerRange(), band.getUpperRange());
        if (rangeProblem != null) {
            throw new BadRequestException(rangeProblem);
        }

        GradeSystem clash = GradeBands.overlapping(band.getLowerRange(), band.getUpperRange(),
                gradeSystemRepository.findAllByInstitution_InstitutionId(institutionId), ignoreId);
        if (clash != null) {
            throw new ConflictException("Range overlaps grade " + clash.getGrade() + " ("
                                             + clash.getLowerRange() + " - " + clash.getUpperRange() + ")");
        }
    }
}
