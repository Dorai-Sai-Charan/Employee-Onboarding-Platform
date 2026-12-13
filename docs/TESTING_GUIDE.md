# Testing Guide — How to Present This Tomorrow
## Employee Onboarding Platform (EOP)

This is a talking-points + live-demo script, not another spec. Pair it with
[TEST_CASES.md](TEST_CASES.md) (the actual case list) on screen if you want
detail to point at.

---

## 1. The 60-second framing (say this first)

> "We test at two layers. **Unit tests** check business logic in isolation —
> no database, no network, milliseconds each. **API tests** run the entire
> application for real — real HTTP requests, a real database — and check
> that everything wired together actually works, the same way the frontend
> uses it. Unit tests tell you *which* piece of logic is wrong; API tests
> tell you the *system* works end-to-end. We use both because they catch
> different classes of bugs — and both actually did, during development."

That last line is your hook — you have three real examples, not
hypotheticals. Use them (§3 below).

## 2. The numbers

| | |
|---|---|
| Total tests | **54** |
| Unit tests (JUnit 5 + Mockito) | 44, across 8 service classes |
| API/integration tests (JUnit 5 + RestAssured) | 9, driving the real running app over HTTP |
| Smoke test (Spring context load) | 1 |
| Pass rate | 54/54 |
| Run time | ~35 seconds (`mvn test`) |

## 3. A bug a unit test actually caught

This is your strongest slide — it's proof testing isn't theater.

**The bug:** `EmployeeService.recomputeStatus` decided an employee's overall
onboarding status (`NOT_STARTED` / `IN_PROGRESS` / `COMPLETED`) by checking
whether *any* category — profile, tasks, approvals, access — was above 0%.
But an empty category (no tasks assigned yet) was defined as "100% complete"
by convention (nothing to do = nothing outstanding). Combine those two rules
and a **brand-new employee with 0% profile and zero tasks/approvals/access
assigned** read as `IN_PROGRESS` instead of `NOT_STARTED` — because the
empty categories were vacuously "100%," which counted as "progress."

**How it was caught:** `UT-EMP-10` (`recomputeStatus_nothingStartedAtAll_isNotStarted`)
asserted the obvious case — nothing done at all should read `NOT_STARTED` —
and failed:
```
expected: NOT_STARTED
 but was: IN_PROGRESS
```

**The fix:** separated "percentage for display" (where empty = 100% is the
right convention) from "has anything actually happened" (where empty must
count as *no* progress, not full progress) — see `hasAnyRealProgress()` in
`EmployeeService`.

## 4. Two bugs the API tests caught (that unit tests structurally couldn't)

This is the pitch for *why you need both layers* — these two only exist
when the whole stack runs together.

**Bug A — wrong HTTP status on auth failure.** `AT-03` expected 401 for a
request with no token, got 403. Root cause: Spring Security's exception
handlers were using `response.sendError()`, which triggers a container
*forward* to `/error` — and that forwarded request runs back through the
same security filter chain a second time. `JwtAuthFilter` (like most of
Spring's own filters) skips re-running on error dispatches, so the second
pass saw "no authentication" and overwrote the correct 403 with a 401. Fix:
write the response directly instead of calling `sendError()`. **A unit test
could never have found this** — it only exists in the interaction between
Spring MVC, Spring Security, and the servlet container's error-dispatch
mechanism, which only a real running server exercises.

**Bug B — Spring couldn't resolve `@PathVariable` names.** `AT-01`
(employee/task creation) intermittently returned 400 with *"parameter name
information not available via reflection."* Spring needs either the
`-parameters` compiler flag or an explicit `@PathVariable("name")` to bind
URL path segments to method arguments — and depending on which class files
were currently on disk vs. loaded in a running process, this silently
worked or didn't. Fixed two ways: named every `@PathVariable`/`@RequestParam`
explicitly (works regardless of compiler flags), and added `-parameters`
explicitly to the Maven compiler plugin so it can't regress silently again.

**The narrative payoff:** unit tests found a *logic* bug; API tests found
*two wiring/infrastructure* bugs that only show up when the real framework
stack is actually running — which is exactly the division of labor these
two layers are supposed to provide.

## 5. Live demo script

Do this in order — each step takes under a minute:

1. **Show the count.** `cd server-java && mvn test` — let it run, land on
   `Tests run: 54, Failures: 0, Errors: 0`.
2. **Open one unit test** (`EmployeeServiceTest.java`) — point at
   `recomputeStatus_nothingStartedAtAll_isNotStarted` and tell the bug story
   from §3. Show it's mocks only (`@Mock`, `@InjectMocks`) — no real DB.
3. **Open the API test** (`EmployeeOnboardingApiTest.java`) — point at
   `taskLifecycle_createByHr_thenCompleteByNewHire` and explain it's driving
   real HTTP endpoints (`given().post("/api/employees")...`) against a real
   (if in-memory) database, logging in as two *different* users mid-test.
4. **Optional, if you want a live "break it" moment:** temporarily change
   `EmployeeServiceTest`'s expected value on one assertion (e.g. flip
   `.isEqualTo(100)` to `.isEqualTo(99)` in `updateProfile_allFourOptionalFieldsFilled_profileCompletionIs100`),
   rerun `mvn test`, show the red failure output with the actual-vs-expected
   diff, then revert it. This is the fastest way to prove the tests aren't
   just decoration — they really do fail when something's wrong.

## 6. Anticipated questions

**"Why not test the React frontend too?"** — Answer honestly: verified
manually with a full click-through of every button (create employee, add/
complete task, request/approve/reject approval, log/grant access request) —
zero console errors, confirmed the data actually landed in both MySQL and
MongoDB. No automated frontend test suite yet; that's a reasonable next
step, scoped out for now to keep the project focused.

**"What about the Node service?"** — Same answer: no Jest/Supertest suite
yet. It's a thin dispatch service (write an audit entry, send an email) —
lower risk than the Java core domain, and the next thing to add test
coverage to if this continues.

**"Do you test the database itself?"** — The API tests do, indirectly:
every assertion in `EmployeeOnboardingApiTest` only passes if data actually
persisted to and was read back from a real database (H2 for tests, MySQL in
production — same JPA/Hibernate code path either way).

**"Why H2 for tests instead of real MySQL?"** — Tests need to be fast and
not depend on a shared, stateful external database. H2 in-memory gives an
identical SQL/JPA code path without needing MySQL running, and resets clean
on every test run (`ddl-auto: create-drop`).
