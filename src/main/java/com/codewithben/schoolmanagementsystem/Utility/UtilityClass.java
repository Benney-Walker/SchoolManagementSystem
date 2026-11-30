package com.codewithben.schoolmanagementsystem.Utility;

import com.codewithben.schoolmanagementsystem.Constants.CodeNames;
import com.codewithben.schoolmanagementsystem.Constants.StudentStatus;
import com.codewithben.schoolmanagementsystem.DTO.IDs.IdParameters;
import com.codewithben.schoolmanagementsystem.DTO.Semester.TermContext;
import com.codewithben.schoolmanagementsystem.Entity.*;
import com.codewithben.schoolmanagementsystem.Repository.*;
import com.codewithben.schoolmanagementsystem.Service.AttendanceService;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class UtilityClass {

    private final EntityID_generationRepository entityID_generationRepository;

    private final GradeSystemRepository gradeSystemRepository;

    private final ResultsRepository resultsRepository;

    private final AttendanceService attendanceService;

    // Grade bands cached per institution. Each school configures its own grading
    // system, so the cache must be keyed by institutionId; a single shared entry
    // would serve one school's bands to every other school.
    private final Map<String, List<GradeSystem>> gradeCache = new ConcurrentHashMap<>();

    //Id generation method
    public static IdParameters getIdPrefix(CodeNames codeNames) {
        IdParameters parameters = new IdParameters();

        switch (codeNames) {
            case STAFF -> {
                parameters.setCode(100100L);
                parameters.setPrefix("ST");

            }
            case STUDENT -> {
                parameters.setCode(100200L);
                parameters.setPrefix("STD");

            }
            case SUBJECT -> {
                parameters.setCode(100300L);
                parameters.setPrefix("SUB");

            }
            case LEVEL -> {
                String prefix = "LV";
                long entityCode = 100400L;

            }
            case REPORT -> {
                parameters.setCode(100500L);
                parameters.setPrefix("RP");

            }
            case INSTITUTION -> {
                parameters.setCode(100600L);
                parameters.setPrefix("INS");

            }
            case SEMESTER -> {
                parameters.setCode(100700L);
                parameters.setPrefix("SE");

            }
            case FEES_PAYMENT -> {
                parameters.setCode(100800300L);
                parameters.setPrefix("TX");

            }
            case FEES -> {
                parameters.setCode(100900300L);
                parameters.setPrefix("FE");
            }
        }

        return parameters;
    }

    //Load (Cached) list ordered by LowerRange, per institution
    private List<GradeSystem> getOrderedCacheList(String institutionId) {
        if (institutionId == null) {
            return List.of();
        }
        return gradeCache.computeIfAbsent(institutionId, id ->
                gradeSystemRepository.findAllByInstitution_InstitutionId(id).stream()
                        .sorted(Comparator.comparing(GradeSystem::getLowerRange))
                        .toList());
    }

    // Drop an institution's cached grade bands so the next lookup reloads them.
    // Call after any create/update/delete of that institution's grading criteria.
    public void evictGradeCache(String institutionId) {
        if (institutionId != null) {
            gradeCache.remove(institutionId);
        }
    }

    /*
     * Grade band for a total (H1): the band with the highest lower limit at or below the total
     * (GradeBands.bandFor). It used to need lower <= total <= upper, so a total of 79.5 between
     * the bands 70-79 and 80-100 got no grade. Grade and description are read from the band
     * directly; they used to be joined with "_" and split again, which broke for any
     * description containing "_".
     */
    public GradeSystem gradeBandFor(Double totalScore, String institutionId) {
        return GradeBands.bandFor(totalScore, getOrderedCacheList(institutionId));
    }

    //Extract grade (null when no band fits)
    public String extractGrade(Double totalScore, String institutionId) {
        GradeSystem band = gradeBandFor(totalScore, institutionId);
        return band == null ? null : band.getGrade();
    }

    //Extract grade Description (null when no band fits)
    public String extractDescription(Double totalScore, String institutionId) {
        GradeSystem band = gradeBandFor(totalScore, institutionId);
        return band == null ? null : band.getGradeDescription();
    }

    //Method for finding the current semester
    public Semester getCurrentSemester(Institution institution) {
        LocalDate currentDate = LocalDate.now();

        List<Semester> semesters = institution.getSemester();
        if (semesters == null || semesters.isEmpty())
            return null;

        for (Semester semester : semesters) {
            LocalDate startDate = semester.getSemesterStartDate();
            LocalDate endDate = semester.getSemesterEndDate();
            LocalDate gradePeriod = endDate.plusDays(7);

            // Check if current date is within semester range (inclusive)
            if (currentDate.isEqual(startDate) || currentDate.isAfter(startDate)) {
                if (currentDate.isEqual(endDate) || currentDate.isBefore(gradePeriod)) {
                    return semester;
                }
            }
        }
        return null;
    }

    public boolean isWeekend(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();

        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }

    public boolean isNotSchoolday(Semester semester, LocalDate selectedDate) {
        List<SchoolHoliday> holidays = semester.getInstitution().getSchoolHolidays();
        if (holidays != null && !holidays.isEmpty()) {
            for (SchoolHoliday holiday : holidays) {
                if (!selectedDate.isBefore(holiday.getStartDate()) && !selectedDate.isAfter(holiday.getEndDate())) {
                    return true;
                }
            }
        }

        return isWeekend(selectedDate);
    }

    public List<Students> getActiveStudents(List<Students> students) {
        List<Students> studentsListForReport = new ArrayList<>();
        for (Students student: students) {
            if (student.getStudentStatus() == StudentStatus.ACTIVE) {
                studentsListForReport.add(student);
            }
        }
        return studentsListForReport;
    }

    // Start of the next term, or null when it isn't set up yet. Terms with missing dates are ignored
    // instead of failing the report card.
    public String getResumingDate(Semester semester) {

        List<Semester> nextSemester = semester.getInstitution().getSemester();
        return nextSemester.stream()
                .filter(s -> s.getSemesterStartDate() != null)
                .filter(s -> s.getSemesterStartDate().isAfter(semester.getSemesterEndDate()))
                .min(Comparator.comparing(Semester::getSemesterStartDate))
                .map(s -> s.getSemesterStartDate().toString())
                .orElse("TO BE ANNOUNCED");
    }

    public TermContext getTermContext(Semester semester) {

        return TermContext.builder()
                .resumingDate(getResumingDate(semester))
                .totalAttendance(String.valueOf(attendanceService.getTotalAttendanceCount(semester)))
                .build();
    }

    public static int getTotalAttendanceCount(Semester semester) {
        LocalDate startDate = semester.getSemesterStartDate();
        LocalDate endDate = semester.getSemesterEndDate();
        if (startDate == null || endDate == null) {
            return 0;
        }
        List<SchoolHoliday> holidays = semester.getInstitution() == null || semester.getInstitution().getSchoolHolidays() == null
                ? List.of() : semester.getInstitution().getSchoolHolidays();

        // School days in the term: weekdays from start to end, minus school holidays (Ben, 2026-11-27).
        int totalAttendance = 0;

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {

            DayOfWeek day = date.getDayOfWeek();
            if (day.equals(DayOfWeek.SATURDAY) || day.equals(DayOfWeek.SUNDAY)) {
                continue;
            }

            boolean isHoliday = false;

            for (SchoolHoliday holiday : holidays) {
                if (holiday.getStartDate() == null || holiday.getEndDate() == null) {
                    continue;
                }
                if (!date.isBefore(holiday.getStartDate()) && !date.isAfter(holiday.getEndDate())) {
                    isHoliday = true;
                    break;
                }
            }

            if (!isHoliday) {
                totalAttendance++;
            }
        }

        return totalAttendance;
    }

    public void updateResultTotals(Results result, Staffs updatedBy, int classSize) {
        List<SubjectScore> scores = result.getSubjectScores();

        double total = 0.0;
        if (scores == null || scores.isEmpty()) {
            result.setTotalScore(0.0);
            result.setAverageScore(0.0);
        } else {

            for(SubjectScore score : scores) {
                total += score.getTotalScore();
            }

            result.setUpdatedBy(updatedBy);
            result.setTotalScore(Double.parseDouble(String.format("%.1f", total)));
            result.setAverageScore(Double.parseDouble(String.format("%.1f", total / scores.size())));
            result.setClassSize(classSize);
        }
    }

    public void reArrangePositions(List<Results> resultsList) {

        if (resultsList == null || resultsList.isEmpty()) {
            return;
        }

        int currentRank = 0;
        double lastScore = -1.0;

        for (int i = 0; i < resultsList.size(); i++) {
            Results currentResult = resultsList.get(i);
            double score = currentResult.getTotalScore();

            if (score != lastScore) {
                currentRank = i + 1;
                lastScore = score;
            }

            currentResult.setPosition(ordinal(currentRank));
        }

        resultsRepository.saveAll(resultsList);
    }

    private String ordinal(int number) {
        if (number >= 11 && number <= 13) {
            return number + "th";
        }
        return switch (number % 10) {
            case 1 -> number + "st";
            case 2 -> number + "nd";
            case 3 -> number + "rd";
            default -> number + "th";
        };
    }

    public static String toInternational(String rawNumber) {
        if (rawNumber == null || rawNumber.isEmpty()) {
            return null;
        }

        String digits = rawNumber.replaceAll("[\\s()\\-]", "").replaceFirst("^\\+", "");
        if (digits.isEmpty()) {
            return null;
        }

        if (digits.startsWith("0") && digits.length() == 10) {
            return "+233" + digits.substring(1);
        } else if (digits.startsWith("233")){
            return "+" + digits;
        }
        return digits;
    }
}