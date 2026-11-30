package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.HolidayType;
import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.DTO.Holiday.Holiday;
import com.codewithben.schoolmanagementsystem.Entity.SchoolHoliday;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Repository.SchoolHolidayRepository;
import com.codewithben.schoolmanagementsystem.Repository.StaffsRepository;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.exceptions.ConflictException;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@AllArgsConstructor
@Service
public class HolidayService {

    private final SchoolHolidayRepository schoolHolidayRepository;

    private final StaffsRepository staffsRepository;

    private final LoggingService loggingService;

    private final AuthenticatedStaffProvider staffProvider;

    public void addNewHoliday(Holiday holiday) {

        Staffs caller = staffProvider.getStaff();

        //Check if holiday name exist for school
        SchoolHoliday existedHoliday =
                schoolHolidayRepository.findByStartDateAndEndDateAndHolidayNameAndInstitution_InstitutionId(
                        LocalDate.parse(holiday.getStartDate()),
                        LocalDate.parse(holiday.getEndDate()),
                        HolidayType.valueOf(holiday.getHolidayName()),
                        caller.getInstitution().getInstitutionId()
                ).orElse(null);
        if (existedHoliday != null) {
            throw new ConflictException("Holiday already exist");
        }

        SchoolHoliday newHoliday = SchoolHoliday.builder()
                .holidayName(HolidayType.valueOf(holiday.getHolidayName()))
                .startDate(LocalDate.parse(holiday.getStartDate()))
                .endDate(LocalDate.parse(holiday.getEndDate()))
                .institution(caller.getInstitution())
                .build();

        schoolHolidayRepository.save(newHoliday);

        loggingService.logGeneralActivity(
                LogType.SCHOOL_HOLIDAY, LogAction.CREATE,
                "Successfully added a holiday",
                caller.getStaffId(), LogStatus.SUCCESS);
    }

    public void updateHoliday(Holiday holiday) {

        Staffs caller = staffProvider.getStaff();

        SchoolHoliday schoolHoliday = schoolHolidayRepository.findByHolidayId(holiday.getHolidayId()).orElse(null);
        if (schoolHoliday == null) {
            throw new ResourceNotFoundException("No holiday found for update");
        }

        schoolHoliday.setHolidayName(HolidayType.valueOf(holiday.getHolidayName()));
        schoolHoliday.setStartDate(LocalDate.parse(holiday.getStartDate()));
        schoolHoliday.setEndDate(LocalDate.parse(holiday.getEndDate()));
        schoolHolidayRepository.save(schoolHoliday);

        loggingService.logGeneralActivity(
                LogType.SCHOOL_HOLIDAY, LogAction.UPDATE,
                "Updated holiday info",
                caller.getStaffId(), LogStatus.SUCCESS);
    }

    public List<Holiday> loadAllHolidays() {

        Staffs caller = staffProvider.getStaff();

        List<SchoolHoliday> semesterHolidays = schoolHolidayRepository
                .findByInstitution_InstitutionId(caller.getInstitution().getInstitutionId());
        if (semesterHolidays == null || semesterHolidays.isEmpty()) {
            throw new ResourceNotFoundException("No records found");
        }

        //Retrieve holidays
        List<Holiday> holidayList = new ArrayList<>();
        for (SchoolHoliday schoolHoliday : semesterHolidays) {

            Holiday holiday = Holiday.builder()
                    .holidayId(schoolHoliday.getHolidayId())
                    .holidayName(schoolHoliday.getHolidayName().name())
                    .startDate(schoolHoliday.getStartDate().toString())
                    .endDate(schoolHoliday.getEndDate().toString())
                    .build();

            holidayList.add(holiday);
        }

        return holidayList;
    }
}
