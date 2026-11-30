package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.DTO.Logs.LogsDTO;
import com.codewithben.schoolmanagementsystem.Entity.Institution;
import com.codewithben.schoolmanagementsystem.Entity.Logs;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Repository.LogsRepository;
import com.codewithben.schoolmanagementsystem.Repository.StaffsRepository;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
@Slf4j
@AllArgsConstructor
@Service
public class LoggingService {

    private final LogsRepository logsRepository;

    private final StaffsRepository staffsRepository;

    private final AuthenticatedStaffProvider staffProvider;

    public void logGeneralActivity(LogType type, LogAction action, String message, String staffId, LogStatus status) {

        try {
            Staffs staff = staffsRepository.findByStaffId(staffId).orElse(null);

            if (isSkippableRead(action, status)) {
                return;
            }

            if (staff == null) {
                log.warn("Skipped audit log ({} {}): no staff found for staffId='{}'", type, action, staffId);
                return;
            }
            Logs log = new Logs();
            log.setStaff(staff);
            log.setInstitution(staff.getInstitution());
            log.setActionDate(LocalDate.now());
            log.setActionTime(LocalTime.now());
            log.setType(type);
            log.setAction(action);
            log.setActionData(message);
            log.setStatus(status);

            logsRepository.save(log);
        } catch (Exception e) {
            // Audit logging is best-effort: log the failure, never propagate it.
            log.error("Failed to write audit log ({} {}) for staffId='{}'", type, action, staffId, e);
        }
    }

    public void logNewSubscription(LogType type, LogAction action, String message, LogStatus status, Institution institution) {
        try {
            Logs log = new Logs();
            log.setStaff(null);
            log.setInstitution(institution);
            log.setActionDate(LocalDate.now());
            log.setActionTime(LocalTime.now());
            log.setType(type);
            log.setAction(action);
            log.setActionData(message);
            log.setStatus(status);

            logsRepository.save(log);
        } catch (Exception e) {
            // Best-effort: a failed audit write must not break onboarding.
            log.error("Failed to write subscription audit log ({} {})", type, action, e);
        }
    }

    public List<LogsDTO> getRecentActivity() {

        Staffs caller = staffProvider.getStaff();

        List<Logs> recentLogs = logsRepository.findFirst15ByInstitution_InstitutionIdAndActionDateOrderByActionIdDesc(
                caller.getInstitution().getInstitutionId(), LocalDate.now()
        );
        if (recentLogs == null || recentLogs.isEmpty()) {
            throw new ResourceNotFoundException("No recent logs found");
        }

        return getLogsList(recentLogs);
    }

    public List<LogsDTO> getStaffLogsBetween(String selectedStaff, LocalDate from, LocalDate to) {

        Staffs staff = staffProvider.getStaff();

        List<Logs> staffLogsList = logsRepository
                .findByStaff_StaffIdAndActionDateBetweenOrderByActionIdDesc(
                        selectedStaff, from, to
                );

        if (staffLogsList == null || staffLogsList.isEmpty()) {
            throw new ResourceNotFoundException("No records found");
        }

        return getLogsList(staffLogsList);
    }

    public List<LogsDTO> getLogsBetween(LocalDate from, LocalDate to) {

        Staffs caller = staffProvider.getStaff();

        List<Logs> logsList = logsRepository.findByInstitution_InstitutionIdAndActionDateBetweenOrderByActionIdDesc(
                caller.getInstitution().getInstitutionId(), from, to
        );

        if (logsList == null || logsList.isEmpty()) {
            throw new ResourceNotFoundException("No records found");
        }

        return getLogsList(logsList);
    }

    private List<LogsDTO> getLogsList(List<Logs> logs) {

        List<LogsDTO> logList = new ArrayList<>();
        //Retrieve logs
        for (Logs log : logs) {

            LogsDTO logsDTO = LogsDTO.builder()
                    .id(log.getActionId())
                    .time(log.getActionTime().toString())
                    .date(log.getActionDate().toString())
                    .type(log.getType().name())
                    .message(log.getActionData())
                    .status(log.getStatus().name())
                    .createdBy(resolveCreatedBy(log))
                    .build();

            logList.add(logsDTO);
        }

        return logList;
    }

    private String resolveCreatedBy(Logs log) {
        Staffs staff = log.getStaff();
        if (staff == null) {
            return "System";
        }
        return staff.getFirstName() + " " + staff.getLastName();
    }

    private boolean isSkippableRead(LogAction action, LogStatus status) {
        return action == LogAction.READ && status == LogStatus.SUCCESS;
    }
}