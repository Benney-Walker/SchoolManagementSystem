package com.codewithben.schoolmanagementsystem.Constants;

import com.codewithben.schoolmanagementsystem.DTO.Expenses.ExpensesRecord;
import com.codewithben.schoolmanagementsystem.DTO.Expenses.ExpensesReport;
import com.codewithben.schoolmanagementsystem.DTO.Report.GenerateStudentResult;
import com.codewithben.schoolmanagementsystem.DTO.Report.SbaReport;
import com.codewithben.schoolmanagementsystem.DTO.Report.SubjectReportDTO;
import com.codewithben.schoolmanagementsystem.DTO.Result.SbaRecords;

import java.util.Map;

/**
 * Each template, the bean that fills its main dataset, and the beans that fill its table
 * datasets (by dataset name; "*" for any dataset not named).
 */
public enum ReportTemplate {

    STUDENT_REPORT_CARD("/reports/student_report_card.jasper", GenerateStudentResult.class,
            Map.of("SubjectsDataset", SubjectReportDTO.class)),
    SBA_REPORT("/reports/sba_report.jasper", SbaReport.class,
            Map.of("SbaRecordsDataset", SbaRecords.class)),
    EXPENSES_REPORT("/reports/expenses_report.jasper", ExpensesReport.class,
            Map.of("*", ExpensesRecord.class));

    public final String path;
    public final Class<?> bean;
    public final Map<String, Class<?>> datasetBeans;

    ReportTemplate(String path, Class<?> bean, Map<String, Class<?>> datasetBeans) {
        this.path = path;
        this.bean = bean;
        this.datasetBeans = datasetBeans;
    }
}
