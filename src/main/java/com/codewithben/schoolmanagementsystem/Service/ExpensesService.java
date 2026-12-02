package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.LogAction;
import com.codewithben.schoolmanagementsystem.Constants.LogStatus;
import com.codewithben.schoolmanagementsystem.Constants.LogType;
import com.codewithben.schoolmanagementsystem.DTO.Expenses.ExpensesRecord;
import com.codewithben.schoolmanagementsystem.DTO.Expenses.ExpensesReport;
import com.codewithben.schoolmanagementsystem.DTO.Expenses.NewExpenses;
import com.codewithben.schoolmanagementsystem.DTO.Expenses.UpdateExpensesRecord;
import com.codewithben.schoolmanagementsystem.Entity.Expenses;
import com.codewithben.schoolmanagementsystem.Entity.Semester;
import com.codewithben.schoolmanagementsystem.Entity.Staffs;
import com.codewithben.schoolmanagementsystem.Repository.ExpensesRepo;
import com.codewithben.schoolmanagementsystem.Repository.SemesterRepository;
import com.codewithben.schoolmanagementsystem.Utility.AuthenticatedStaffProvider;
import com.codewithben.schoolmanagementsystem.exceptions.InternalServerError;
import com.codewithben.schoolmanagementsystem.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Expenses of the caller's own school.
 *
 * Every lookup is limited to the caller's school: a term or expense id from another school
 * is answered exactly like a missing one (404). Before this, terms and expenses were looked
 * up by id alone, so an accountant could read, edit, delete or print another school's
 * expenses by changing the id. /api/finance/** already admits only ACCOUNTANT and PRINCIPAL.
 *
 * Deleting an expense is a soft delete (deletedAt/deletedBy); deleted expenses are left out
 * of every list, total and report.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class ExpensesService {

    private final ExpensesRepo expensesRepo;

    private final LoggingService loggingService;

    private final SemesterRepository semesterRepository;

    private final AuthenticatedStaffProvider staffProvider;

    private final JasperReportService jasperReportService;

    private final AttendanceService attendanceService;

    public void addNewExpenses(NewExpenses newExpenses) {

        Staffs staff = staffProvider.getStaff();
        Semester semester = schoolSemester(staff, newExpenses.getSemesterId());

        // Was "!= null && isEmpty()", which kept the typed text only when it was empty, so every
        // expense was saved as "Extra info empty".
        String extraInfo = newExpenses.getExtraInfo() == null || newExpenses.getExtraInfo().isBlank()
                ? "Extra info empty"
                : newExpenses.getExtraInfo().trim();

        Expenses expenses = Expenses.builder()
                .description(newExpenses.getDescription())
                .amountSpent(newExpenses.getAmountSpent())
                .extraInfo(extraInfo)
                .semester(semester)
                .expenseDate(LocalDate.now())
                .institution(semester.getInstitution())
                .build();
        expensesRepo.save(expenses);

        loggingService.logGeneralActivity(
                LogType.EXPENSES,
                LogAction.CREATE,
                "Successfully added expenses",
                staff.getStaffId(),
                LogStatus.SUCCESS
        );
    }

    public List<ExpensesRecord> readExpenses(String semesterId) {

        Staffs staff = staffProvider.getStaff();
        Semester semester = schoolSemester(staff, semesterId);

        List<ExpensesRecord> expensesList = readExpensesRecords(semester);
        if (expensesList.isEmpty()) {
            throw new ResourceNotFoundException("No expenses found for this term");
        }

        return expensesList;
    }

    public void updateExpenseRecord(UpdateExpensesRecord expensesRecord) {

        Staffs staff = staffProvider.getStaff();
        Semester semester = schoolSemester(staff, expensesRecord.getSemesterId());
        Expenses existingRecord = schoolExpense(staff, expensesRecord.getExpensesId());

        existingRecord.setDescription(expensesRecord.getDescription());
        existingRecord.setAmountSpent(expensesRecord.getAmountSpent());
        existingRecord.setExtraInfo(expensesRecord.getExtraInfo());
        existingRecord.setSemester(semester);
        expensesRepo.save(existingRecord);

        loggingService.logGeneralActivity(
                LogType.EXPENSES,
                LogAction.UPDATE,
                expensesRecord.getDescription() + " expenses record updated",
                staff.getStaffId(),
                LogStatus.SUCCESS
        );
    }

    public double totalSemesterExpenses() {

        Staffs staff = staffProvider.getStaff();

        Semester semester = attendanceService.getCurrentSemester(staff.getInstitution());
        if (semester == null) {
            throw new ResourceNotFoundException("Current semester not found");
        }

        List<ExpensesRecord> semesterExpenses = readExpensesRecords(semester);
        if (semesterExpenses.isEmpty()) {
            throw new ResourceNotFoundException("No expenses found");
        }

        return total(semesterExpenses);
    }

    /** The term's expenses report as PDF bytes. */
    public byte[] generateExpensesReport(String semesterId) {

        // The school comes from the caller, never from shared state on this singleton.
        Staffs staff = staffProvider.getStaff();
        Semester semester = schoolSemester(staff, semesterId);

        List<ExpensesRecord> expensesList = readExpensesRecords(semester);
        if (expensesList.isEmpty()) {
            throw new ResourceNotFoundException("No expenses found for this term");
        }

        ExpensesReport report = ExpensesReport.builder()
                .semesterName(semester.getSemesterName())
                .academicYear(semester.getAcademicYear())
                .records(expensesList)
                .totalAmount(total(expensesList))
                .recordCount(expensesList.size())
                .dateOfReport(LocalDate.now().toString())
                .build();

        try {
            return jasperReportService.generateExpensesReport(report, staff.getInstitution());
        } catch (Exception e) {
            // Logged with the stack trace and audited, so a missing or stale template is visible.
            log.error("Could not generate expenses report for semester {}", semesterId, e);
            loggingService.logGeneralActivity(LogType.EXPENSES, LogAction.READ,
                    "Could not generate expenses report", staff.getStaffId(), LogStatus.FAILED);
            throw new InternalServerError("Could not generate the report. Try again, or contact support if it keeps failing");
        }
    }

    public void deleteExpenses(String expensesId) {

        Staffs staff = staffProvider.getStaff();
        Expenses expenses = schoolExpense(staff, expensesId);

        // Soft delete: the row stays for the audit trail but no longer counts anywhere.
        expenses.setDeletedAt(LocalDateTime.now());
        expenses.setDeletedBy(staff.getStaffId());
        expensesRepo.save(expenses);
        loggingService.logGeneralActivity(
                LogType.EXPENSES,
                LogAction.DELETE,
                "Expenses record deleted: " + expenses.getDescription() + " (" + expenses.getAmountSpent() + ")",
                staff.getStaffId(),
                LogStatus.SUCCESS
        );
    }


    /*================================================
                        HELPERS
     =================================================*/

    /** The term's expenses, oldest first. The term must already be checked against the caller's school. */
    private List<ExpensesRecord> readExpensesRecords(Semester semester) {

        List<Expenses> expensesList = expensesRepo.findBySemester_SemesterIDAndDeletedAtIsNull(semester.getSemesterID());
        if (expensesList == null) {
            return List.of();
        }

        return expensesList.stream()
                .sorted(Comparator.comparing(Expenses::getExpenseDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Expenses::getDescription, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(expenses -> ExpensesRecord.builder()
                        .expensesId(expenses.getExpenseId())
                        .description(expenses.getDescription())
                        .amountSpent(expenses.getAmountSpent())
                        .extraInfo(expenses.getExtraInfo())
                        .expenseDate(expenses.getExpenseDate() == null ? "" : expenses.getExpenseDate().toString())
                        .build())
                .toList();
    }

    /* Summed in BigDecimal so float noise (0.1 + 0.2) doesn't reach the report. */
    static double total(List<ExpensesRecord> records) {
        BigDecimal sum = BigDecimal.ZERO;
        for (ExpensesRecord record : records) {
            sum = sum.add(new BigDecimal(Float.toString(record.getAmountSpent())));
        }
        return sum.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /** The term if it belongs to the caller's school; another school's term is a 404 like a missing one. */
    private Semester schoolSemester(Staffs staff, String semesterId) {
        Semester semester = semesterId == null ? null : semesterRepository.findBySemesterID(semesterId).orElse(null);
        if (semester == null || semester.getInstitution() == null
                || !Objects.equals(semester.getInstitution().getInstitutionId(), staff.getInstitution().getInstitutionId())) {
            throw new ResourceNotFoundException("Term not found");
        }
        return semester;
    }

    private Expenses schoolExpense(Staffs staff, String expenseId) {
        if (expenseId == null) {
            throw new ResourceNotFoundException("Expenses record not found");
        }
        return expensesRepo
                .findByExpenseIdAndSemester_Institution_InstitutionIdAndDeletedAtIsNull(expenseId, staff.getInstitution().getInstitutionId())
                .orElseThrow(() -> new ResourceNotFoundException("Expenses record not found"));
    }
}
