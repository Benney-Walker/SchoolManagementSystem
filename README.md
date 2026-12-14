# School Management System — Backend

A multi-tenant **School Management System** REST API built with **Spring Boot 3.5.6** and **Java 21**. It powers the EazyManage desktop clients (JavaFX and Flutter) and handles institution onboarding, staff and student management, class/level and term administration, subject scoring and result compilation, conduct grading, attendance tracking, fee billing and payments, school expenses, special payments, SMS broadcasting, a two-dimensional audit log, and PDF report generation via JasperReports.

The system is **multi-tenant**: every record is scoped to an `Institution`, and a school joins the platform using a subscription code before any staff or students can be created.

---

## Tech Stack

| Concern | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.5.6 (Web, Data JPA, Security, Validation, AMQP) |
| Database | MySQL (`mysql-connector-j`), Hibernate `ddl-auto=update` |
| Auth | Spring Security + JWT (`jjwt` 0.11.5), stateless sessions, BCrypt |
| Async / messaging | RabbitMQ (`spring-boot-starter-amqp`) — topic exchange with durable queues |
| Reporting | JasperReports 7.0.3 + `jasperreports-pdf`; OpenPDF 2.0.3 for direct PDF assembly |
| SMS | Pluggable `SmsInterface`; Vynfy provider active (Agoo implementation retained but commented out) |
| Config | `dotenv-java` (loads `.env` into system properties at startup) |
| Boilerplate | Lombok |
| Build / deploy | Maven (wrapper included), multi-stage Dockerfile, Railway |

---

## Architecture Overview

Conventional layered Spring MVC architecture — **Controller → Service → Repository → Entity** — with DTOs crossing the controller boundary, a JWT filter in front of the controllers, a RabbitMQ pipeline for work that must not block the request thread, and a reporting layer producing PDF deliverables.

```mermaid
flowchart TB
    Client["Clients<br/>(JavaFX desktop · Flutter desktop · web)"]

    subgraph Security["Security Layer"]
        CORS["CORS configuration"]
        JWT["JwtAuthenticationFilter<br/>(extracts staffId + roles from Bearer token)"]
        FC["SecurityFilterChain<br/>(role-based path rules, STATELESS)"]
    end

    subgraph Web["Controllers"]
        AUTH["AuthenticationController<br/>/api/auth"]
        ADMIN["AdminController<br/>/api/admin"]
        STAFF["StaffController<br/>/api/staff"]
        STUD["StudentController<br/>/api/student"]
        FIN["FinanceController<br/>/api/finance"]
        MSG["MessagingController<br/>/api/message"]
    end

    subgraph Services["Service Layer"]
        CORE["Domain services<br/>Student · Staff · Class · Subjects · Semester<br/>Attendance · Scores · Results · Conduct · Holiday"]
        MONEY["Finance services<br/>Fees · Expenses · SpecialPayment"]
        REPORT["Reporting<br/>ReportService · JasperReportService · PdfGenerationService"]
        COMMS["Comms<br/>BroadcastService · Agoo/Vynfy providers"]
        LOG["LoggingService<br/>(audit trail)"]
    end

    subgraph Async["Async Pipeline"]
        PROD["RabbitMQProducer"]
        MQ[("RabbitMQ<br/>topic exchange")]
        CONS["RabbitMQConsumer"]
        ASYNC["AsyncService<br/>(fee creation, result rollups,<br/>attendance + payment SMS)"]
    end

    DB[("MySQL")]

    Client --> CORS --> JWT --> FC --> Web
    Web --> Services
    Services --> DB
    CORE --> PROD --> MQ --> CONS --> ASYNC --> DB
    ASYNC --> COMMS
    REPORT --> DB
```

### Package layout

```
com.codewithben.schoolmanagementsystem
├── Config/          RabbitMQConfig, SecurityBean, SmsConfig
├── Constants/       14 enums (roles, statuses, log types, ID code names, terms, report templates, …)
├── Controller/      7 REST controllers
├── DTO/             Request/response classes grouped by domain (one class per file)
├── Entity/          23 JPA entities
├── Interface/       SmsInterface (provider abstraction)
├── Migration/       One-off idempotent startup data fixes (ApplicationRunners)
├── Repository/      23 Spring Data repositories
├── Service/         32 services (domain, finance, reporting, lookups, comms, messaging)
├── Utility/         JWT, auth provider, business rules (scores, grades, payments, conduct, passwords), PDF helpers
└── exceptions/      ApiException and its subclasses, GlobalExceptionHandler
```

### Service layer

| Group | Services |
|---|---|
| Academics | `StudentService`, `StaffService`, `ClassService`, `SubjectsService`, `ScoresService`, `ResultsService`, `ResultTotalsService`, `ConductService`, `AttendanceService`, `HolidayService` |
| Finance | `FeesService`, `ExpensesService`, `SpecialPaymentService` |
| Reporting | `ReportService`, `JasperReportService`, `PdfGenerationService`, `BrandingAssetService`, `ObjectStorageService`, `SchoolProfileService` |
| Lookups & access | `LookUpService` (find-or-404 by id; **not** school-scoped), `SchoolScopeService` and `ResultAccessService` (lookups limited to the caller's school), `IdGenerationService` (business ids from `CodeNames`) |
| Platform | `InstitutionService`, `LoggingService`, `CustomUserDetailsService` |
| Async / comms | `RabbitMQProducer`, `RabbitMQConsumer`, `AsyncService`, `BroadcastService`, `VynfySmsProvider` (`AgooSmsProvider` commented out) |

**Controller / service split.** Services know nothing about HTTP: they get the caller from `AuthenticatedStaffProvider.getStaff()` (never a staff id passed in), throw an `ApiException` subclass when they refuse (see Error Responses), and return the data — a DTO, a list, a number, PDF/PNG bytes — or `void`. Controllers build the response: `ResponseEntity.ok(data)`, `ResponseEntity.ok().build()` for `void`, `PdfResponses.pdf(bytes, nameParts...)` for PDFs. `SchoolScopeService` (`level`, `semester`, `student`) and `ResultAccessService` (`requireViewer`, `level`, `semester`, `subject`, `studentResult`) return the entity or throw 404/403.

---

## Domain Model

```mermaid
erDiagram
    Institution ||--o{ Staffs : employs
    Institution ||--o{ Students : enrolls
    Institution ||--o{ Level : has
    Institution ||--o{ Semester : defines
    Institution ||--o{ Fees : bills
    Institution ||--o{ Expenses : records
    Institution ||--o{ GradeSystem : configures
    Institution ||--o{ Logs : audits

    Staffs ||--o{ StaffRolesEntity : "has roles"
    Staffs ||--o{ Level : "class teacher of"
    Staffs ||--o{ Logs : performs

    Level ||--o{ Students : contains
    Level ||--o{ Subjects : teaches
    Level ||--o{ Fees : "billed per term"
    Level ||--o{ LevelSpecialPayment : "special fees"

    Semester ||--o{ Results : scopes
    Semester ||--o{ AttendanceDate : scopes
    Semester ||--o{ Fees : scopes
    Semester ||--o{ Expenses : scopes

    Students ||--o{ Results : earns
    Students ||--o{ SubjectScore : scores
    Students ||--o{ AttendanceRecords : "marked in"
    Students ||--o{ StudentFeeRecord : owes
    Students ||--o{ Conduct : rated

    Results ||--|| Conduct : "report card conduct"
    Subjects ||--o{ SubjectScore : "scored in"

    AttendanceDate ||--o{ AttendanceRecords : "roll call"
    StudentFeeRecord ||--o{ PaymentRecords : "paid via"
    Fees ||--o{ StudentFeeRecord : generates
    SpecialPayment ||--o{ LevelSpecialPayment : "applied to classes"
```

### Entity notes

- **`EntityID_generation`** backs human-readable business IDs (e.g. `STD100200`) via a per-entity counter.
- **`Fees.isLocked`** freezes a term's fee amount once payments exist against it.
- **`SpecialPayment` / `LevelSpecialPayment`** model one special fee (stationery, admission, boarding) applied across several classes at a shared amount.
- **`Conduct`** is boolean/enum-driven (`ConductRatings`), not free text, so report cards render ticks consistently.
- **`Messages`** records each broadcast with audience, cost, and success/failure counts.
- **Soft deletion** is used throughout via `DeletionStatus` / `StudentStatus` / `StaffStatus` rather than row removal, so historical results and payments stay intact.
- **Graduation is a status, not a class.** Setting a student's status to `GRADUATED` (through `update-student-data`) removes them from their class (`Students.level` becomes null) and records `graduationDate`, `graduationClassName` and `graduationAcademicYear`. Class rosters and counts therefore never include graduates, while their past results, attendance and fee records keep their own link to the class. Re-activating a graduate enrols them in the chosen class and clears those fields. The rules are in `Utility/StudentEnrolment`.
- **Only ACTIVE students are billed.** When an INACTIVE or GRADUATED student is set back to ACTIVE, they are billed the full fee for the current term through `new_student_fee_creation_queue` (the same path as a new enrolment), unless they already have a fee record for that term. `Migration/GraduatedStudentsBackfill` detaches students graduated before this change, once, at startup.
- **Grades.** A total gets the band with the highest lower limit at or below it, so 79.5 gets the 70–79 grade when bands are whole numbers (no rounding). `Migration/UngradedScoresBackfill` grades, once at startup, scores saved without a grade before this fix.

---

## Enums (`Constants`)

| Enum | Values |
|---|---|
| `StaffRoles` | PRINCIPAL, ACCOUNTANT, TEACHING_STAFF, GENERAL_STAFF, ADMINISTRATOR |
| `StaffStatus` | ACTIVE, INACTIVE |
| `StudentStatus` | ACTIVE, INACTIVE, GRADUATED |
| `AttendanceStatus` | PRESENT, ABSENT |
| `ConductRatings` | EXCELLENT, VERY_GOOD, GOOD, FAIR, NOT_TO_EXPECTATION |
| `SpecialPaymentType` | STATIONARY, ADMISSION_FEE, BOARDING, OTHER |
| `HolidayType` | PUBLIC_HOLIDAY, MID_TERM_BREAK, SCHOOL_EVENT, EMERGENCY_CLOSURE |
| `LogType` | ATTENDANCE, CONDUCT, FEES, PAYMENT, GRADE, INSTITUTION, CLASS, LOG, RESULT, REPORT, SCHOOL_HOLIDAY, TERM, STAFF, STUDENT, SUBJECT, SUBJECT_SCORE, EXPENSES, BROADCAST |
| `LogAction` | CREATE, READ, UPDATE, DELETE, PROMOTE, LOGIN, RESET, SUBSCRIPTION, SYNC |
| `LogStatus` | SUCCESS, FAILED |
| `DeletionStatus` | TRUE, FALSE |
| `CodeNames` | STAFF, STUDENT, SUBJECT, LEVEL, REPORT, INSTITUTION, SEMESTER, FEES_PAYMENT, FEES — business-id families (prefixes ST, STD, SUB, LV, RP, INS, SE, TX, FE) |
| `Terms` | FIRST_TERM, SECOND_TERM, THIRD_TERM |
| `ReportTemplate` | STUDENT_REPORT_CARD, SBA_REPORT, EXPENSES_REPORT — compiled template path and the beans that fill it |

---

## Error Responses

Services throw an `ApiException` subclass; `exceptions/GlobalExceptionHandler` turns it into the response:

| Exception | Status |
|---|---|
| `BadRequestException` | 400 |
| `UnauthorizedException` | 401 |
| `ForbiddenException` | 403 |
| `ResourceNotFoundException` | 404 |
| `ConflictException` | 409 |
| `InternalServerError` | 500 |

Body: `{timestamp, status, error, message, path}`. Bean-validation failures are 400 with `message` **and** `errors` both set to a `{field: message}` map. Bad credentials are 401 `{status, message}`. Any other exception has no handler of its own since `8d639e2` (the catch-all `Exception` handler is commented out): Spring answers it with its default error body `{timestamp, status, error, path}` (500, or 400 for an unreadable request body) and logs the stack trace. Multipart upload errors are handled by `Utility/UploadExceptionHandler` (413/400). Every service is converted; there is no 406, 502 or 503 exception, so the old 406 (promote/repeat outside third term) is now 409 and the old 502/503 (branding storage) are now 500.

---

## Audit Logging

Every meaningful operation is written to `Logs` through `LoggingService`, described along two axes — **what was touched** (`LogType`) and **what was done** (`LogAction`) — plus a `LogStatus` outcome, the acting staff member, the institution, and a date/time pair. Since the exception refactor, requests a service refuses (400/403/404/409) are **not** written as FAILED entries; FAILED is kept for work that fails after it started (a PDF that can't be generated, an SMS send that fails, a branding file that can't be stored, a password-reset refusal).

Login successes and failures are captured by `AuthenticationSuccessListener` / `AuthenticationFailureListener`.

Read back through:
- `GET /api/admin/v1/recent-logs`
- `GET /api/admin/v1/get-staff-logs`
- `GET /api/admin/v1/get-timely-logs`

---

## Roles & Authorization

Authorities are granted from the JWT `roles` claim and enforced per path prefix in `SecurityBean`:

| Path prefix | Allowed authorities |
|---|---|
| `/api/auth/**` | public |
| `/api/finance/**` | ACCOUNTANT, PRINCIPAL |
| `/api/student/**` | PRINCIPAL, ADMINISTRATOR, ACCOUNTANT, TEACHING_STAFF |
| `/api/staff/**` | ADMINISTRATOR, TEACHING_STAFF, PRINCIPAL, ACCOUNTANT |
| `/api/admin/**` | ADMINISTRATOR, PRINCIPAL, ACCOUNTANT, TEACHING_STAFF |
| `/api/message/**` | ADMINISTRATOR, PRINCIPAL |
| anything else | authenticated |

`GENERAL_STAFF` is explicitly rejected at login — the role exists for payroll/records purposes but carries no system access.

### Authentication & request flow

```mermaid
sequenceDiagram
    participant C as Client
    participant A as AuthenticationController
    participant J as JwtUtility
    participant F as JwtAuthenticationFilter
    participant S as Service layer

    C->>A: POST /api/auth/v1/staff-login {staffId, password}
    A->>A: authenticate + reject GENERAL_STAFF / INACTIVE
    A->>J: generate access + refresh tokens
    A-->>C: {staffName, roles, institutionName, authToken, refreshToken}

    C->>F: GET /api/... (Authorization: Bearer <access>)
    F->>J: validate signature, expiry, token type
    F->>F: populate SecurityContext (staffId + authorities)
    F->>S: proceed
    S-->>C: response

    Note over C,A: On 401, client refreshes
    C->>A: POST /api/auth/v1/refresh-token {refreshToken}
    A->>J: isRefreshToken(token)
    A-->>C: {authToken}
```

Tokens carry a `type` claim (`ACCESS` / `REFRESH`), so a refresh token cannot be replayed as an access token. The identity of the caller is always resolved server-side through `AuthenticatedStaffProvider` (which also yields the caller's `institutionId` for tenant scoping) — never from a client-supplied header.

---

## Async Pipeline (RabbitMQ)

Slow or fan-out work is published to a topic exchange (`school_management_exchange`) and consumed by `RabbitMQConsumer` → `AsyncService`, so the HTTP request returns immediately.

| Queue | Triggered by |
|---|---|
| `fee_creation_queue` | A new term fee is set for a class |
| `fee_update_queue` | A fee amount changes |
| `new_student_fee_creation_queue` | A student is enrolled and needs fee records |
| `create_results_queue` | Scores saved for a subject |
| `update_results_queue` | Scores amended |
| `daily_attendance_queue` | Attendance submitted (drives parent SMS) |
| `payment_report_broadcast_queue` | Payment recorded (drives payment SMS receipt) |

All queues are declared durable.

---

## SMS Broadcasting

`BroadcastService` sends institutional messages through the `SmsInterface` abstraction. **`VynfySmsProvider` is the active implementation**; `AgooSmsProvider` is kept in the tree but fully commented out, so exactly one bean satisfies the interface. Each provider is configured with its own URL, API key and sender ID, and outbound calls use a dedicated `RestTemplate` with 5s connect / 10s read timeouts. Each broadcast is persisted to `Messages` with audience, recipient count, cost and delivery counts.

Automated messages (daily attendance reports, payment receipts) are driven off the RabbitMQ queues rather than the HTTP path.

---

## REST API Reference

All endpoints below require `Authorization: Bearer <accessToken>` unless noted. The acting staff member and institution are derived from the token.

### `/api/auth` — Authentication & onboarding (public)

| Method | Path | Purpose |
|---|---|---|
| POST | `/v1/school-subscription` | Register an institution with a subscription code; returns the institution ID |
| POST | `/v1/enroll-new-principal` | Create the first PRINCIPAL account for a new institution |
| POST | `/v1/staff-login` | Authenticate; returns profile, roles, access + refresh tokens |
| POST | `/v1/refresh-token` | Exchange a refresh token for a new access token |

### `/api/admin` — Administration

| Method | Path | Purpose |
|---|---|---|
| POST | `/v1/reset-staff-password` | Reset a staff member's password. Body `{staffId, newPassword}` (8–72 characters). PRINCIPAL or ADMINISTRATOR only, own school only; an administrator can't reset a principal. The old query-string form (`?newPasswordStaffId&newPassword`) is deprecated and will be removed |
| POST | `/v1/add-semester` | Create a term |
| GET | `/v1/search-semester/{semesterId}` | Fetch term details |
| PUT | `/v1/update-semester-info` | Update a term |
| POST | `/v1/new-grading-criteria` | Define a grading band (0–100, lower ≤ upper, no overlap with another band; 400/409 otherwise) |
| GET | `/v1/load-grading-criteria` | List grading bands |
| PUT | `/v1/update-grading-criteria` | Update a grading band (same rules) |
| POST | `/v1/add-new-class` | Create a class/level (`?gradeName&instructorId`; 409 if the name exists at the school) |
| GET | `/v1/find-class-info/{levelId}` | Class details |
| PUT | `/v1/update-class-info` | Update a class |
| PUT | `/v1/update-staff-info` | Update staff details |
| POST | `/v1/add-subject` | Add a subject to a class |
| GET | `/v1/load-subject-data/{subjectId}` | Subject details |
| PUT | `/v1/update-subject-details` | Update a subject |
| DELETE | `/v1/delete-subject/{subjectId}` | Remove a subject |
| POST | `/v1/add-holiday` | Record a school holiday |
| GET | `/v1/load-holidays` | List holidays |
| PUT | `/v1/update-holiday` | Update a holiday |
| GET | `/v2/generate-class-report` | Class report cards (PDF) |
| GET | `/v2/generate-sba-report` | SBA report (PDF) |
| GET | `/v2/generate-master-sheet` | Master score sheet (PDF) |
| GET | `/v1/recent-logs` | Recent audit entries |
| GET | `/v1/get-staff-logs` | Audit entries for one staff member |
| GET | `/v1/get-timely-logs` | Audit entries within a date range |
| GET | `/v1/school-profile` | School details printed on reports: `{schoolName, motto, address, hasLogo, hasSignature, uploadsEnabled}` (any staff) |
| PUT | `/v1/school-profile` | Set motto and address, body `{motto, address}`; empty clears (PRINCIPAL / ADMINISTRATOR) |
| PUT | `/v1/school-branding/{logo\|signature}` | Upload the logo or principal's signature, multipart field `file`; PNG or JPEG, logo ≤ 1 MB, signature ≤ 512 KB, stored as PNG ≤ 600 px (PRINCIPAL / ADMINISTRATOR; 500 "File storage is not configured" if storage isn't configured) |
| DELETE | `/v1/school-branding/{logo\|signature}` | Remove the logo or signature (PRINCIPAL / ADMINISTRATOR) |
| GET | `/v1/school-branding/{logo\|signature}` | The stored image as PNG for previews; 404 if none (any staff) |

### `/api/staff` — Staff & academics

| Method | Path | Purpose |
|---|---|---|
| GET | `/v1/total-staffs` · `/v1/total-teaching-staffs` | Headcount metrics |
| GET | `/v1/staff-list` · `/v1/load-staffs-info` | Staff listings |
| GET | `/v1/find-staff-by-id/{instructorId}` | One staff member |
| POST | `/v1/add-new-staff` | Enroll a staff member; returns the new staff id |
| GET | `/v1/load-class-info` | Classes for the signed-in teacher |
| GET | `/v1/load-levels` · `/v1/load-classes` | Class/level reference data |
| GET | `/v1/load-semesters` | Term reference data |
| GET | `/v1/load-subjects/{levelId}` | Subjects for a class |
| GET | `/v1/view-class-results` | Class results |
| GET | `/v1/report-card` · `/v1/view-sba` · `/v1/view-master-sheet` | Report previews (results views and result PDFs: every role except ACCOUNTANT, 403 otherwise) |
| GET | `/v1/conduct-records` | Conduct for a student/term |
| PUT | `/v1/save-conduct-record` | Save conduct ratings |

### `/api/student` — Students, attendance, scoring

| Method | Path | Purpose |
|---|---|---|
| GET | `/v1/total-students` | Enrollment count |
| GET | `/v1/load-students/{levelId}` | Class roster |
| GET | `/v1/find-student/{studentId}` | Student profile (graduates: `gradeId` null, graduation fields set) |
| GET | `/v1/graduated-students` | The school's graduated students, newest first; optional `?academicYear=2025/2026` (200 with `[]` when none) |
| POST | `/v1/add-new-student` | Enroll a student (empty 200; the class must be the caller's school's, else 403) |
| PUT | `/v1/update-student-data` | Update a student; status `GRADUATED` graduates them (`gradeId` is then not required); setting an inactive or graduated student to `ACTIVE` bills them for the current term |
| GET | `/v1/load-subject-students/{subjectId}/{semesterId}` | Score sheet: `{subjectName, subjectId, students[]}`, one row per active student of the subject's class with their saved marks, or zeros when none are saved yet |
| POST | `/v1/save-scores/{subjectId}/{semesterId}` | Save subject scores. Body: rows `{studentId, studentName, classTest1Score, classTest2Score, groupWorkScore, projectScore, classScore, examScore, calculatedExamScore}`; marks are numbers (numeric strings are accepted). Limits: class tests 0–30, group work and project 0–20, exam 0–100; class score, exam score and total are computed on the server. Empty 200. A mark above its maximum is 400 naming the mark and student; a negative mark or missing `studentId` is refused while reading the body (400 with Spring's default body, no message). Students not active in the subject's class are skipped |
| GET | `/v1/load-students-for-attendance/{levelId}/{date}` | Roll-call list |
| POST | `/v2/mark-attendance` | Submit attendance (only students of that class at your school are recorded; rows with a status other than PRESENT/ABSENT are skipped) |
| GET | `/v1/attendance-records` | Attendance history |
| GET | `/v1/dates-marked/{levelId}/{semesterId}` | Dates already marked |
| GET | `/v1/absent-students` | Today's absentees |
| PUT | `/v1/promote-student` | Promote to the next class (409 for graduates and outside third term) |
| PUT | `/v1/repeat-student` | Repeat the current class (409 for graduates and outside third term) |
| GET | `/v3/generate-report-card` | Student report card (PDF) |

Endpoints that take a student, class or term id check it against the caller's school (`SchoolScopeService`, or a comparison with the caller's institution after a `LookUpService` lookup); another school's record is answered 404 or 403 (403 on `add-new-student`, `reset-staff-password`, the report-card preview and the four result PDFs).

### `/api/finance` — Fees, payments, expenses

| Method | Path | Purpose |
|---|---|---|
| POST | `/v2/new-fees` | Set a term fee for one or more classes |
| GET | `/v1/fetch-fees-details/{semesterId}` | Fee setup for a term (all classes) |
| PUT | `/v2/update-semester-fees` | Change a fee amount |
| POST | `/v1/add-fees-payment` | Record a payment |
| GET | `/v1/fetch-payment-records` | Payment history for a student |
| PUT | `/v1/update-payment-details` | Amend a payment (own school, not deleted; totals recomputed from the remaining payments) |
| DELETE | `/v1/delete-payment-record/{transactionId}?reason=` | Remove a payment entered by mistake. ACCOUNTANT only, current term only, `reason` required (3–255 characters). Soft delete (`deletedAt`/`deletedBy`/`deletionReason`); the fee record's paid and balance are recomputed. Empty 200; 400 without a valid reason, 403 for another role or a past term's payment |
| GET | `/v1/search-fees-report` | Student fee position |
| GET | `/v1/fetch-grade-fees-report/{levelId}/{semesterId}` | Class fee report |
| GET | `/v1/class-summary-fees` | Per-class collection summary for the current term (active students only; 404 if no current term) |
| GET | `/v1/total-fees` · `/v1/fees-paid` | Dashboard money metrics for the current term (active students only) |
| GET | `/v1/recent-fees-transactions` | Latest payments |
| POST | `/v1/add-new-expenses` | Record an expense |
| GET | `/v1/read-expenses-records/{semesterId}` | Expenses for a term |
| GET | `/v1/total-expenses` | Total expenses this term |
| PUT | `/v1/update-expense-record` | Amend an expense |
| DELETE | `/v1/delete-expenses/{expensesId}` | Delete an expense (soft delete: the row keeps `deletedAt`/`deletedBy` and is left out of lists, totals and reports) |
| GET | `/v1/generate-expenses-report/{semesterId}` | Expenses report (PDF), caller's school only |
| POST | `/v1/add-special-fee` | Create a special fee across classes; `{message}` says which classes already had it; an unknown class id saves nothing (409) |
| GET | `/v1/load-special-fees/{paymentType}` | Special fees by type |
| PUT | `/v1/update-special-fee` | Amend a special fee |

### `/api/message` — Broadcasting

| Method | Path | Purpose |
|---|---|---|
| POST | `/v1/broadcast-sms` | Send a bulk SMS to a targeted audience (201; 404 when the audience has no recipients) |
| POST | `/v1/broadcast-email` | Reserved — not implemented yet |

---

## Reporting Subsystem

PDFs are generated server-side and streamed to the client as bytes.

| Report | Produced by | Template |
|---|---|---|
| Terminal report card | JasperReports | `reports/student_report_card.jrxml` |
| SBA report | JasperReports | `reports/sba_report.jrxml` |
| Master score sheet | OpenPDF (`PdfGenerationService`) | built in code; columns follow the class's subjects |
| Class report cards (batch) | JasperReports | `reports/student_report_card.jrxml`, one page per student |
| Expenses report | JasperReports | `reports/expenses_report.jrxml` (committed in `a399d90`; it reads the rows as `expensesRecords`, which `ExpensesReport` provides as an alias of `records`) |

Report cards combine subject scores, computed class/exam splits, grading-band interpretation, conduct ratings, attendance totals and promotion status.

**School branding.** Every report receives the same five parameters: `schoolName` (upper case), `schoolMotto`, `schoolAddress` (strings; `""` when the school hasn't set them, so templates never print "null") and `logo`, `signature` (`java.awt.Image`, null when not uploaded). A school only ever gets its own branding: there are no fallbacks to another school's motto, address, logo or signature. Logo and signature files live in a private Cloudflare R2 bucket; the institution stores their URLs; `BrandingAssetService` downloads and caches them. If an image can't be loaded the report is still produced, without it. Templates must not contain school-specific text or image paths.

> After changing a `.jrxml`, recompile the matching `.jasper` in Jaspersoft Studio 7.0.3 and commit both: the service loads the compiled `.jasper` files.

> The runtime image installs `libfreetype6`, `fontconfig` and `fonts-dejavu` — JasperReports needs real fonts present or PDF generation fails on a slim container.

**Fonts.** Every PDF uses **DejaVu Sans Condensed**, embedded with Unicode encoding, from the `jasperreports-fonts` dependency. The templates set it through a default style; the master sheet loads the same files. The built-in PDF fonts (Helvetica, Times) cover Latin-1 only, so Akan letters (Ɛ ɛ Ɔ ɔ) and ₵ would print blank. Conduct ticks are `\u2714` (✔). Don't use `pdfFontName`: it's ignored for fields whose font comes from a font extension. (The templates compiled in `a399d90` lost the DejaVu default style and use `pdfFontName` again, so Akan letters and ₵ print blank until they are fixed and recompiled.)

**Template check at startup.** `JasperReportService.verifyTemplates` loads every `.jasper` when the app starts and logs an ERROR for a missing template, a branding parameter the template doesn't declare (a `.jasper` not recompiled after its `.jrxml` changed), or a field the data bean doesn't have. Check the startup log after every template change.

**Responses.** All report PDFs go through `PdfResponses.pdf`: `Content-Disposition: inline` with a file name built from the parts passed in (e.g. `Basic-6-First-Term-2026-2027-master-sheet.pdf`; `report.pdf` when none are passed, which is currently the case for the report card, class report, SBA and master sheet endpoints; the expenses report is `expenses-<termId>.pdf`) and `Cache-Control: no-store` (report cards and expenses carry personal and financial data). A PDF that fails to generate is logged and answered with a 500 error body.

| Report | Data passed to the template |
|---|---|
| Report card | `GenerateStudentResult` (one per student); table dataset `SubjectsDataset` → `SubjectReportDTO` |
| SBA report | one `SbaReport`; table dataset `SbaRecordsDataset` → `SbaRecords` (students alphabetical) |
| Expenses report | one `ExpensesReport {semesterName, academicYear, records, totalAmount, recordCount, dateOfReport}`; table dataset over `records` → `ExpensesRecord` |
| Master score sheet | `MasterScoreSheet`; rows sorted by position (not ranked yet last), subjects alphabetical, one decimal place |

---

## Configuration

All secrets come from the environment (via `.env`, which is git-ignored). Required variables:

| Variable | Purpose |
|---|---|
| `MYSQL_URL`, `MYSQL_ROOT_PASSWORD` | Database connection (username is currently hardcoded to `root`) |
| `JWT_SECRET` | HS256 signing key |
| `JWT_ACCESS_EXPIRATION`, `JWT_REFRESH_EXPIRATION` | Token lifetimes (ms) |
| `SUBSCRIPTION_CODE` | Code required to register an institution |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | Message broker |
| `AGOO_SMS_URL`, `AGOO_BULK_SMS_URL`, `AGOO_API_KEY`, `AGOO_SENDER_ID` | Agoo SMS provider |
| `VYNFY_SMS_URL`, `VYNFY_API_KEY`, `VYNFY_SENDER_ID` | Vynfy SMS provider |
| `R2_ENDPOINT`, `R2_BUCKET`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, optional `R2_REGION` (default `auto`) | Cloudflare R2 bucket for school logos and signatures. Optional: while empty the app starts, uploads return 503 and reports print without images. Endpoint is `https://<account-id>.r2.cloudflarestorage.com`; keep the bucket private. |

Logging rolls to `logs/school-management.log` (10 MB per file, 14 days, 200 MB cap).

---

## Running Locally

```bash
# 1. Create the database
mysql -u root -p -e "CREATE DATABASE school_management;"

# 2. Provide a .env at the project root (see Configuration above)

# 3. Run with the Maven wrapper
./mvnw spring-boot:run

# Build a jar instead
./mvnw clean package
java -jar target/SchoolManagementSystem-0.0.1-SNAPSHOT.jar
```

Hibernate creates/updates the schema on boot (`ddl-auto=update`). The API listens on `:8080`.

### Docker

```bash
docker build -t eazymanage-api .
docker run -p 8080:8080 --env-file .env eazymanage-api
```

The Dockerfile is multi-stage (build on a JDK image, run on a JRE image) and installs the font packages JasperReports requires.

---

## Clients

This API serves the **EazyManage** desktop clients:

- **JavaFX desktop app** — the original deployed client.
- **Flutter desktop app** — the in-progress port (Windows + macOS), which adds offline-first queueing for payments, attendance and score uploads, syncing when connectivity returns.

Both authenticate with the same JWT flow and consume the endpoints above.

---

## Security Notes

- Secrets are environment-driven; `.env` and `logs/` are git-ignored.
- Passwords are BCrypt-hashed; sessions are stateless.
- Access and refresh tokens are type-tagged so they cannot be substituted for one another.
- The caller's identity and institution are always resolved server-side from the token, never trusted from the request body or headers.
- `ddl-auto=update` is convenient in development but should be replaced with a migration tool (Flyway/Liquibase) before further production schema changes.

---

## Project Facts

| Metric | Value |
|---|---|
| Java sources | 228 main + 16 test |
| Entities | 23 |
| Repositories | 23 |
| Services | 32 |
| Controllers | 7 |
| REST endpoints | 90 |
| Roles | 5 (4 with system access) |
