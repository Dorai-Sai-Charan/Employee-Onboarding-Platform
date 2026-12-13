# Test Cases
## Employee Onboarding Platform (EOP) — server-java

| Field | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-08-19 |
| Status | All 54 cases passing |
| Related | [TESTING_GUIDE.md](TESTING_GUIDE.md), [FRD.md](FRD.md) |

## Summary

| Layer | Tool | Test classes | Cases | What it proves |
|---|---|---|---|---|
| Unit | JUnit 5 + Mockito | 8 | 44 | Business logic in each service is correct in isolation — no DB, no HTTP, no other services (all dependencies mocked) |
| API / Integration | JUnit 5 + RestAssured | 1 | 9 | The real HTTP endpoints, wired to a real Spring context and a real (H2, in-memory) database, behave correctly end-to-end — routing, security, validation, and persistence together |
| Smoke | JUnit 5 + Spring Boot Test | 1 | 1 | The whole application context (every bean, every entity mapping) wires up without error |
| **Total** | | **10** | **54** | |

Run everything: `cd server-java && mvn test`

---

## 1. Unit Tests (JUnit 5 + Mockito)

Each service is tested with its dependencies (repositories, other services) replaced
by Mockito mocks — these tests never touch a database or network call, so they run
in well under a second each and only fail if the logic itself is wrong.

### 1.1 `JwtServiceTest` — token generation & validation

| ID | Test | Expected Result |
|---|---|---|
| UT-JWT-01 | `generateToken_thenParseClaims_roundTripsAllFields` | A token generated for a user round-trips through parsing with the same subject, email, and role |
| UT-JWT-02 | `generateToken_forNewHire_carriesEmployeeId` | A New Hire's token carries their `employeeId` claim correctly |
| UT-JWT-03 | `parseClaims_tamperedToken_throwsJwtException` | A token with its signature altered is rejected |
| UT-JWT-04 | `parseClaims_signedWithDifferentSecret_throwsJwtException` | A token signed with a different secret is rejected |

### 1.2 `AuthServiceTest` — login

| ID | Test | Expected Result |
|---|---|---|
| UT-AUTH-01 | `login_validCredentials_returnsTokenAndUserDetails` | Correct email + password returns a signed token and the user's role |
| UT-AUTH-02 | `login_newHireWithEmployeeRecord_includesEmployeeId` | A New Hire's login response includes their linked `employeeId` |
| UT-AUTH-03 | `login_unknownEmail_throwsBadCredentials` | An email with no matching account is rejected (generic error, doesn't reveal the account doesn't exist) |
| UT-AUTH-04 | `login_wrongPassword_throwsBadCredentials` | A known email with the wrong password is rejected the same way as case 03 |

### 1.3 `EmployeeServiceTest` — employee creation, profile %, status computation

| ID | Test | Expected Result |
|---|---|---|
| UT-EMP-01 | `createEmployee_validRequest_createsLoginAndEmployeeRecord` | HR creating an employee also creates their login account, status starts `NOT_STARTED` |
| UT-EMP-02 | `createEmployee_emailAlreadyUsed_throwsIllegalArgument` | Duplicate email is rejected |
| UT-EMP-03 | `createEmployee_managerIdDoesNotExist_throwsResourceNotFound` | A non-existent manager ID is rejected |
| UT-EMP-04 | `createEmployee_selectedUserIsNotAManager_throwsIllegalArgument` | Assigning an IT/HR account as "manager" is rejected — must actually hold the MANAGER role |
| UT-EMP-05 | `updateProfile_allFourOptionalFieldsFilled_profileCompletionIs100` | Filling phone/address/emergency contact ×2 brings profile completion to 100% |
| UT-EMP-06 | `updateProfile_onlyPhoneFilled_profileCompletionIsPartial` | Filling 1 of 4 optional fields (plus name+department already set) computes to 50% |
| UT-EMP-07 | `updateProfile_employeeDoesNotExist_throwsResourceNotFound` | Updating a non-existent employee is rejected |
| UT-EMP-08 | `recomputeStatus_noTasksApprovalsOrAccessItemsAndFullProfile_isCompleted` | 100% profile + nothing outstanding anywhere = `COMPLETED` |
| UT-EMP-09 | `recomputeStatus_someTasksStillPending_isInProgress` | Any pending task moves status to `IN_PROGRESS` |
| UT-EMP-10 | `recomputeStatus_nothingStartedAtAll_isNotStarted` | Zero profile completion and no real activity anywhere stays `NOT_STARTED` — **this test caught a real bug during development** (see [TESTING_GUIDE.md](TESTING_GUIDE.md#a-bug-a-unit-test-actually-caught)) |

### 1.4 `TaskServiceTest` — task ownership & authorization

| ID | Test | Expected Result |
|---|---|---|
| UT-TASK-01 | `createTask_forExistingEmployee_isSavedAsPending` | A new task is created with status `PENDING` |
| UT-TASK-02 | `updateStatus_byNewHireWhoOwnsTheTask_succeeds` | A New Hire can update the status of their own task |
| UT-TASK-03 | `updateStatus_byNewHireForSomeoneElsesTask_throwsAccessDenied` | A New Hire cannot update another employee's task |
| UT-TASK-04 | `updateStatus_byManagerOnNewHireOwnedTask_throwsAccessDenied` | A Manager cannot update a task owned by NEW_HIRE (not their task type) |
| UT-TASK-05 | `updateStatus_byHrAdmin_isAllowedRegardlessOfOwnerRole` | HR/Admin can update any task regardless of who owns it (override) |
| UT-TASK-06 | `updateStatus_taskDoesNotExist_throwsResourceNotFound` | Updating a non-existent task is rejected |

### 1.5 `ApprovalServiceTest` — manager approval workflow

| ID | Test | Expected Result |
|---|---|---|
| UT-APR-01 | `listAll_returnsEveryApprovalRegardlessOfStatusOrManager` | The org-wide approvals list returns every approval, any status |
| UT-APR-02 | `createApproval_assignsTheEmployeesManagerAsDecider` | A new approval is auto-assigned to the employee's own manager |
| UT-APR-03 | `decide_byAssignedManager_approves` | The assigned manager can approve; decision timestamp is set |
| UT-APR-04 | `decide_byManagerNotAssignedToThisEmployee_throwsAccessDenied` | A different manager cannot decide someone else's approval |
| UT-APR-05 | `decide_withStatusPending_isRejectedAsInvalidInput` | Submitting `PENDING` as a "decision" is invalid (must be APPROVED/REJECTED) |
| UT-APR-06 | `decide_approvalItemDoesNotExist_throwsResourceNotFound` | Deciding a non-existent approval is rejected |

### 1.6 `AccessRequestServiceTest` — IT provisioning queue

| ID | Test | Expected Result |
|---|---|---|
| UT-ACC-01 | `createAccessRequest_startsAsPending` | A new access request starts `PENDING` |
| UT-ACC-02 | `grant_byItUser_setsGrantedByAndTimestamp` | Granting sets status `GRANTED`, records who granted it and when |
| UT-ACC-03 | `grant_accessRequestDoesNotExist_throwsResourceNotFound` | Granting a non-existent request is rejected |
| UT-ACC-04 | `listQueue_withStatusFilter_queriesByThatStatusOnly` | Filtering the queue by status only returns matching items |
| UT-ACC-05 | `listQueue_withNoFilter_returnsEverything` | No filter returns the full queue |

### 1.7 `UserServiceTest` — HR-provisioned Manager/IT/HR accounts

| ID | Test | Expected Result |
|---|---|---|
| UT-USR-01 | `createUser_managerRole_savesWithGeneratedTempPassword` | HR creating a Manager/IT account generates a temp password |
| UT-USR-02 | `createUser_emailAlreadyExists_throwsIllegalArgument` | Duplicate email is rejected |
| UT-USR-03 | `createUser_newHireRole_isRejected` | This endpoint refuses `NEW_HIRE` — those accounts only come from the employee-creation flow |
| UT-USR-04 | `findByRole_returnsOnlyMatchingUsers` | Filtering users by role returns only that role |

### 1.8 `DashboardServiceTest` — role-scoped dashboard data

| ID | Test | Expected Result |
|---|---|---|
| UT-DASH-01 | `summaryFor_hrAdmin_seesAllEmployeesAndOrgWideCounts` | HR/Admin's dashboard includes every employee and org-wide pending counts |
| UT-DASH-02 | `summaryFor_manager_seesOnlyOwnDirectReports` | A Manager's dashboard is scoped to only their direct reports |
| UT-DASH-03 | `summaryFor_it_seesAllEmployeesAndAccessCountOnly` | IT sees all employees plus the access-request count, no approval count |
| UT-DASH-04 | `summaryFor_newHire_seesOnlyOwnRecord` | A New Hire's dashboard shows only their own record |
| UT-DASH-05 | `summaryFor_newHireWithNoLinkedEmployee_throwsResourceNotFound` | A New Hire account with no linked employee record fails cleanly rather than crashing |

---

## 2. API / Integration Tests (RestAssured)

`EmployeeOnboardingApiTest` — runs the **full Spring Boot application** on a random
port with a real (H2, in-memory) database, and drives it purely over HTTP, exactly
like the React frontend does. Nothing is mocked here.

| ID | Test | Expected Result |
|---|---|---|
| AT-01 | `login_withValidSeededHrAdmin_returnsJwtAndRole` | `POST /api/auth/login` with correct credentials returns 200, a token, and the role |
| AT-02 | `login_withWrongPassword_returns401` | Wrong password returns 401 |
| AT-03 | `protectedEndpoint_withNoToken_returns401` | Calling a protected endpoint with no token returns 401 (not 403 — see the finding below) |
| AT-04 | `createEmployee_asHrAdmin_thenAppearsInEmployeeList` | HR creates an employee via the real API, then it shows up in `GET /api/employees` |
| AT-05 | `createEmployee_asNonHrRole_isForbidden` | A Manager token calling the HR-only create-employee endpoint gets 403 |
| AT-06 | `taskLifecycle_createByHr_thenCompleteByNewHire` | HR creates a task → the New Hire logs in and marks it complete → HR sees 100% task completion — a full real workflow across two different logged-in users |
| AT-07 | `dashboardSummary_forHrAdmin_includesPendingCounts` | `GET /api/dashboard/summary` returns real counts from the database |
| AT-08 | `approvalWorkflow_requestDecideThenListAll_reflectsDecision` | HR requests an approval → Manager approves it → the org-wide `GET /api/approvals` list reflects the decision |
| AT-09 | `listAllApprovals_asItRole_isForbidden` | IT cannot call the HR/Manager-only org-wide approvals list |

**Finding from AT-03**, worth mentioning in the presentation: this test originally
failed — the app returned 403 for an unauthenticated request instead of the
correct 401. Root cause and fix are in [TESTING_GUIDE.md](TESTING_GUIDE.md#a-bug-a-unit-test-actually-caught).

---

## 3. Smoke Test

| ID | Test | Expected Result |
|---|---|---|
| ST-01 | `EopApplicationTests.contextLoads` | The entire Spring context — every entity, repository, security bean, controller, and scheduled job — wires up without error against the test database |

---

## 4. What's intentionally *not* covered (and why)

| Area | Reason |
|---|---|
| `NodeIntegrationService` (calls to server-node) | Thin wrapper around an HTTP call, wrapped in try/catch by design so a failure never affects the caller — the meaningful behavior (never blocking the main flow) is structural, not logic to unit test |
| `ReminderScheduler` | Time-based batch job; would need a fixed clock/time-travel setup to test meaningfully — reasonable next addition, not done for this pass |
| React frontend | No component/E2E test suite yet — verified manually via a full click-through of every button (see chat history) instead of an automated suite, per the "keep it simple for now" direction on this project |
| `server-node` (audit/notifications) | No Jest/Supertest suite yet — same reasoning as above |
