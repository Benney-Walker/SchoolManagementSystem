package com.codewithben.schoolmanagementsystem.Controller;

import com.codewithben.schoolmanagementsystem.DTO.Expenses.NewExpenses;
import com.codewithben.schoolmanagementsystem.DTO.Expenses.UpdateExpensesRecord;
import com.codewithben.schoolmanagementsystem.DTO.Fees.FetchFeesDetails;
import com.codewithben.schoolmanagementsystem.DTO.Fees.NewFees;
import com.codewithben.schoolmanagementsystem.DTO.Fees.NewPayment;
import com.codewithben.schoolmanagementsystem.DTO.Fees.StudentPaymentRecords;
import com.codewithben.schoolmanagementsystem.DTO.SpecialPayments.NewSpecialPayment;
import com.codewithben.schoolmanagementsystem.DTO.SpecialPayments.UpdateSpecialPayment;
import com.codewithben.schoolmanagementsystem.Service.ExpensesService;
import com.codewithben.schoolmanagementsystem.Service.FeesService;
import com.codewithben.schoolmanagementsystem.Service.SpecialPaymentService;
import com.codewithben.schoolmanagementsystem.Utility.PdfResponses;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@AllArgsConstructor
@RestController
@RequestMapping("/api/finance")
public class FinanceController {

    private final FeesService feesService;

    private final ExpensesService expensesService;

    private final SpecialPaymentService specialPaymentService;

    @PostMapping("/v2/new-fees")
    public ResponseEntity<?> newFees(@Valid @RequestBody NewFees newFees) {

        feesService.addNewSemesterFees(newFees);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/v1/add-fees-payment")
    public ResponseEntity<?> addNewFeePayment(@Valid @RequestBody NewPayment newPayment) {

        feesService.addNewPayment(newPayment);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/v1/fetch-payment-records")
    public ResponseEntity<?> fetchPaymentRecords(@RequestParam String studentId,
                                                 @RequestParam String levelId,
                                                 @RequestParam String semesterId) {

        return ResponseEntity.ok(feesService.fetchIndividualPaymentRecords(studentId, levelId, semesterId));
    }

    @PutMapping("/v1/update-payment-details")
    public ResponseEntity<?> updatePaymentRecords(@Valid @RequestBody StudentPaymentRecords update) {

        feesService.updatePaymentRecord(update);
        return ResponseEntity.ok().build();
    }

    /* ?reason= is required (why the payment is removed); accountant only, current term only. */
    @DeleteMapping("/v1/delete-payment-record/{transactionId}")
    public ResponseEntity<?> deletePaymentRecord(@PathVariable String transactionId,
                                                 @RequestParam(required = false) String reason) {

        feesService.deletePaymentRecord(transactionId, reason);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/v1/search-fees-report")
    public ResponseEntity<?> searchStudentFeesReport(@RequestParam String studentId,
                                                     @RequestParam String semesterId,
                                                     @RequestParam String gradeId) {

        return ResponseEntity.ok(feesService.findStudentPaymentRecords(studentId, semesterId, gradeId));
    }

    @GetMapping("/v1/fetch-grade-fees-report/{levelId}/{semesterId}")
    public ResponseEntity<?> fetchGradesFeesReport(@PathVariable String levelId,
                                                   @PathVariable String semesterId) {

        return ResponseEntity.ok(feesService.fetchGradeFeesReport(levelId, semesterId));
    }

    @GetMapping("/v1/class-summary-fees")
    public ResponseEntity<?> getClassSummaryFees() {

        return ResponseEntity.ok(feesService.loadClassFeesSummary());
    }

    @GetMapping("/v1/total-fees")
    public ResponseEntity<?> totalSemesterFees() {
        return ResponseEntity.ok(feesService.getTotalSemesterFees());
    }

    @GetMapping("/v1/fees-paid")
    public ResponseEntity<?> totalAmountPaid() {
        return ResponseEntity.ok(feesService.getTotalFeesPaid());
    }

    @GetMapping("/v1/fetch-fees-details/{semesterId}")
    public ResponseEntity<?> fetchFeesDetails(@PathVariable String semesterId) {
        return ResponseEntity.ok(feesService.fetchFeesDetails(semesterId));
    }

    @PutMapping("/v2/update-semester-fees")
    public ResponseEntity<?> updateFeesAmount(@Valid @RequestBody FetchFeesDetails fetchFeesDetails) {

        feesService.updateSemesterFees(fetchFeesDetails);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/v1/recent-fees-transactions")
    public ResponseEntity<?> getRecentPayment() {
        return ResponseEntity.ok(feesService.getRecentPayments());
    }

    @PostMapping("/v1/add-new-expenses")
    public ResponseEntity<?> addNewExpenses(@Valid @RequestBody NewExpenses newExpenses) {

        expensesService.addNewExpenses(newExpenses);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/v1/read-expenses-records/{semesterId}")
    public ResponseEntity<?> readExpensesRecords(@PathVariable String semesterId) {

        return ResponseEntity.ok(expensesService.readExpenses(semesterId));
    }

    @GetMapping("/v1/total-expenses")
    public ResponseEntity<?> totalSemesterExpenses() {

        return ResponseEntity.ok(expensesService.totalSemesterExpenses());
    }

    @PutMapping("/v1/update-expense-record")
    public ResponseEntity<?> updateExpensesRecord(@Valid @RequestBody UpdateExpensesRecord updateExpensesRecord) {

        expensesService.updateExpenseRecord(updateExpensesRecord);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/v1/add-special-fee")
    public ResponseEntity<?> addSpecialPayment(@Valid @RequestBody NewSpecialPayment newSpecialPayment) {

        return ResponseEntity.ok(Map.of("message", specialPaymentService.addSpecialPayment(newSpecialPayment)));
    }

    @GetMapping("/v1/load-special-fees/{paymentType}")
    public ResponseEntity<?> loadSpecialPayments(@PathVariable String paymentType) {

        return ResponseEntity.ok(specialPaymentService.loadSpecialPayments(paymentType));
    }

    @PutMapping("/v1/update-special-fee")
    public ResponseEntity<?> updateSpecialPayment(@Valid @RequestBody UpdateSpecialPayment updateSpecialPayment) {

        specialPaymentService.updateSpecialPayment(updateSpecialPayment);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/v1/generate-expenses-report/{semesterId}")
    public ResponseEntity<?> generateExpensesReport(@PathVariable String semesterId) {

        // R5: the file name has no term name any more (the service returns only the bytes).
        return PdfResponses.pdf(expensesService.generateExpensesReport(semesterId), "expenses", semesterId);
    }

    @DeleteMapping("/v1/delete-expenses/{expensesId}")
    public ResponseEntity<?> deleteExpensesRecord(@PathVariable String expensesId) {

        expensesService.deleteExpenses(expensesId);
        return ResponseEntity.ok().build();
    }
}