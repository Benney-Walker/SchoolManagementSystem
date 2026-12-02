package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.Constants.SpecialPaymentType;
import com.codewithben.schoolmanagementsystem.DTO.SpecialPayments.NewSpecialPayment;
import com.codewithben.schoolmanagementsystem.DTO.SpecialPayments.SpecialPaymentRecord;
import com.codewithben.schoolmanagementsystem.DTO.SpecialPayments.UpdateSpecialPayment;
import com.codewithben.schoolmanagementsystem.Entity.Level;
import com.codewithben.schoolmanagementsystem.Entity.LevelSpecialPayment;
import com.codewithben.schoolmanagementsystem.Entity.SpecialPayment;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Repository.LevelRepository;
import com.codewithben.schoolmanagementsystem.Repository.LevelSpecialPaymentRepo;
import com.codewithben.schoolmanagementsystem.Repository.SpecialPaymentRepo;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.exceptions.ConflictException;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
@Service
public class SpecialPaymentService {

    private final SpecialPaymentRepo specialPaymentRepo;

    private final LevelSpecialPaymentRepo levelSpecialPaymentRepo;

    private final LevelRepository levelRepository;

    private final AuthenticatedStaffProvider staffProvider;

    private final LoggingService loggingService;

    /**
     * Returns what happened ("All records saved", or which classes already had the fee).
     * Transactional, so an invalid class id really saves nothing, as its message says (the
     * classes before it used to stay saved).
     */
    @Transactional
    public String addSpecialPayment(NewSpecialPayment newSpecialPayment) {

        Staffs staff = staffProvider.getStaff();

        SpecialPayment specialPayment = specialPaymentRepo.findByInstitution_InstitutionIdAndPaymentType(
                staff.getInstitution().getInstitutionId(),
                SpecialPaymentType.valueOf(newSpecialPayment.getPaymentType().toUpperCase())
        ).orElse(null);
        if(specialPayment == null){
            specialPayment = new SpecialPayment();
            specialPayment.setPaymentType(SpecialPaymentType.valueOf(newSpecialPayment.getPaymentType().toUpperCase()));
            specialPayment.setInstitution(staff.getInstitution());
            specialPaymentRepo.save(specialPayment);
        }

        List<String> skippedLevels = new ArrayList<>();

        for (String levelId : newSpecialPayment.getLevelList()) {
            Level level = levelRepository.findByLevelID(levelId)
                    .orElseThrow(() -> new ConflictException("No record saved, some class Ids invalid"));

            LevelSpecialPayment levelSpecialPayment = levelSpecialPaymentRepo
                    .findBySpecialPayment_IdAndLevel_LevelID(specialPayment.getId(), levelId).orElse(null);
            if (levelSpecialPayment != null) {
                skippedLevels.add(level.getLevelName());
                continue;
            }

            levelSpecialPayment = new LevelSpecialPayment();
            levelSpecialPayment.setSpecialPayment(specialPayment);
            levelSpecialPayment.setLevel(level);
            levelSpecialPayment.setAmount(newSpecialPayment.getAmount());
            levelSpecialPayment.setDescription(newSpecialPayment.getDescription());
            levelSpecialPayment.setCreatedAt(LocalDate.now());
            levelSpecialPaymentRepo.save(levelSpecialPayment);
        }

        String message;
        if (skippedLevels.isEmpty()) {
            message = "All records saved";
        } else {
            message = "Records for " + skippedLevels.stream().toList() + " already existed. Update if necessary";
        }

        loggingService.logGeneralActivity(
                LogType.FEES,
                LogAction.CREATE,
                message,
                staff.getStaffId(),
                LogStatus.SUCCESS
        );
        return message;
    }

    public List<SpecialPaymentRecord> loadSpecialPayments(String paymentType) {

        Staffs staff = staffProvider.getStaff();

        List<LevelSpecialPayment> specialPaymentList = levelSpecialPaymentRepo
                .findBySpecialPayment_PaymentTypeAndSpecialPayment_Institution(
                        SpecialPaymentType.valueOf(paymentType.toUpperCase()),
                        staff.getInstitution()
                );
        if (specialPaymentList == null || specialPaymentList.isEmpty()) {
            throw new ResourceNotFoundException("No special payment of type " + paymentType);
        }

        List<SpecialPaymentRecord> specialPaymentRecordList = new ArrayList<>();

        for (LevelSpecialPayment specialPayment : specialPaymentList) {
            SpecialPaymentRecord newRecord = SpecialPaymentRecord.builder()
                    .id(specialPayment.getId())
                    .type(specialPayment.getSpecialPayment().getPaymentType().name())
                    .amount(specialPayment.getAmount())
                    .levelName(specialPayment.getLevel().getLevelName())
                    .description(specialPayment.getDescription())
                    .createdAt(specialPayment.getCreatedAt().toString())
                    .build();
            specialPaymentRecordList.add(newRecord);
        }

        return specialPaymentRecordList;
    }

    public void updateSpecialPayment(UpdateSpecialPayment updateSpecialPayment) {

        Staffs caller = staffProvider.getStaff();

        LevelSpecialPayment levelSpecialPayment = levelSpecialPaymentRepo.findById(updateSpecialPayment.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Record not exist"));

        levelSpecialPayment.setAmount(updateSpecialPayment.getAmount());
        levelSpecialPayment.setDescription(updateSpecialPayment.getDescription());
        levelSpecialPayment.setUpdatedAt(LocalDate.now());
        levelSpecialPaymentRepo.save(levelSpecialPayment);

        loggingService.logGeneralActivity(
                LogType.FEES,
                LogAction.UPDATE,
                "Successfully updated record",
                caller.getStaffId(),
                LogStatus.SUCCESS
        );
    }
}
