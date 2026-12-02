package com.codewithben.schoolmanagementsystem.Controller;

import com.codewithben.schoolmanagementsystem.DTO.Conduct.StudentConductRecord;
import com.codewithben.schoolmanagementsystem.DTO.Staff.NewStaff;
import com.codewithben.schoolmanagementsystem.Service.*;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Builder
@AllArgsConstructor
@RestController
@RequestMapping("/api/staff")
public class StaffController {
    private final ClassService classService;

    private final StaffService staffService;

    private final ReportService reportService;

    private final ResultsService resultsService;

    private final LoggingService loggingService;

    private final ConductService conductService;

    private final StudentService studentService;


    @GetMapping("/v1/total-staffs")
    public ResponseEntity<?> loadTotalStaffs() {

        return ResponseEntity.ok(staffService.countTotalStaffs());
    }

    @GetMapping("/v1/total-teaching-staffs")
    public ResponseEntity<?> loadTotalTeachingStaffs() {

        return ResponseEntity.ok(staffService.countTotalTeachingStaffs());
    }

    @GetMapping("/v1/staff-list")
    public ResponseEntity<?> loadStaffList() {

        return ResponseEntity.ok(staffService.loadAllStaffList());
    }

    @GetMapping("/v1/load-staffs-info")
    public ResponseEntity<?> loadStaffInfo() {

        return ResponseEntity.ok(staffService.loadAllStaffList());
    }

    @GetMapping("/v1/find-staff-by-id/{instructorId}")
    public ResponseEntity<?> findStaffById(@PathVariable String instructorId) {

        return ResponseEntity.ok(staffService.findStaffById(instructorId));
    }

    @GetMapping("/v1/load-class-info")
    public ResponseEntity<?> loadStaffGrades() {

        return ResponseEntity.ok(classService.loadClassInfo());
    }


    @GetMapping("/v1/view-class-results")
    public ResponseEntity<?> viewClassSemesterResults(@RequestParam String levelId,
                                                      @RequestParam String semesterId) {

        return ResponseEntity.ok(resultsService.viewClassSemesterReport(levelId, semesterId));
    }

    @GetMapping("/v1/report-card")
    public ResponseEntity<?> viewStudentResults(@RequestParam String studentId,
                                                @RequestParam String semesterId) {

        return ResponseEntity.ok(resultsService.viewStudentResult(studentId, semesterId));
    }

    @GetMapping("/v1/view-sba")
    public ResponseEntity<?> viewSba(@RequestParam String classId,
                                     @RequestParam String subjectId,
                                     @RequestParam String semesterId) {

        return ResponseEntity.ok(resultsService.viewSba(classId, semesterId, subjectId));
    }

    @GetMapping("/v1/view-master-sheet")
    public ResponseEntity<?> viewMasterSheet(@RequestParam String levelId,
                                             @RequestParam String semesterId) {

        return ResponseEntity.ok(resultsService.viewMasterScoreSheet(levelId, semesterId));
    }

    @GetMapping("/v1/load-semesters")
    public ResponseEntity<?> loadSemesterCaching() {

        return ResponseEntity.ok(classService.loadSemesterCaching());
    }

    @GetMapping("/v1/load-levels")
    public ResponseEntity<?> loadGradesCache() {

        return ResponseEntity.ok(classService.loadClassesForCache());
    }

    @GetMapping("/v1/load-classes")
    public ResponseEntity<?> loadClassesForCache() {

        return ResponseEntity.ok(classService.loadClassesForCache());
    }

    @GetMapping("/v1/load-subjects/{levelId}")
    public ResponseEntity<?> loadGradeSubjects(@PathVariable String levelId) {

        return ResponseEntity.ok(classService.getClassSubjects(levelId));
    }

    @PostMapping("/v1/add-new-staff")
    public ResponseEntity<?> enrollNewStaff(@Valid @RequestBody NewStaff newStaff) {

        return ResponseEntity.ok(staffService.addNewStaff(newStaff));
    }

    @GetMapping("/v1/conduct-records")
    public ResponseEntity<?> getStudentsConduct(@RequestParam String levelId,
                                                @RequestParam String semesterId) {

        return ResponseEntity.ok(conductService.getStudentsConduct(levelId, semesterId));
    }

    @PutMapping("/v1/save-conduct-record")
    public ResponseEntity<?> saveStudentConduct(@Valid @RequestBody StudentConductRecord record) {

        conductService.saveStudentConducts(record);
        return ResponseEntity.ok().build();
    }
}