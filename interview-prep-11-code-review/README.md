# Assignment 11: Code review

**Area:** Code review · **Timebox:** 3 hours · **Branch:** `11-code-review` · **Solution:** [`solutions/11-code-review`](../solutions/11-code-review), read it only after you tried

## Start here

This section is the whole assignment. Read it in five minutes. The "Full brief" section below is the detailed reference for when you work on one specific point.

**This assignment has a different shape.** In assignments 01 to 10 you fixed code. Here you do not fix anything. A colleague opened a pull request. You review it. The deliverable is one file, `REVIEW.md`, with your findings, your three first comments to the author, and your merge decision. The code in this folder stays as it is.

### What the app is

ExpenseClaim is a one-screen app. You type an amount, pick a category (Travel, Meals, Equipment), add a receipt note, and tap "Submit". The app posts the claim to the claims service and shows it in a history list under the form, with its id and status. A total of all claims is shown above the list.

There is no real service. A fake one lives inside the app (`FakeClaimsService.kt`) and pretends to be the service. It is not part of the pull request and not part of the review.

The folder holds the app as it looks **after** the pull request was merged into a local branch. `PR.md` is the pull request: the title, the author's description, the list of files it touched, and the commit history. Read `PR.md` first. Then read the code in this order: `Models.kt`, `ClaimsApi.kt`, `ClaimsViewModel.kt`, `ClaimsScreen.kt`, then the test file `ClaimsViewModelTest.kt`. `FakeClaimsService.kt` and `MainActivity.kt` were not touched by the PR; read them only to understand what the service does.

The code is small on purpose: 6 Kotlin files in `app/src/main`, under 350 lines in total including comments.

### How the fake service behaves

The service answers `POST /v1/claims`. These are the scenarios the fake supports, not tasks.

| What you send | What the fake service does |
|---|---|
| A claim with an amount between 0.01 and 500 | `201 Created`. Answers the same claim with `id` set to `C-1001`, `C-1002`, ... and `status` set to `Pending`. |
| An amount over 500 | `422` with `{"error":"Claims over 500 EUR need a manager's approval"}`. |
| An amount of 0 or less | `400` with `{"error":"Amount must be more than 0"}`. |
| No `Authorization: Bearer ...` header | `401`. |
| A body that is not a claim | `400`. |

Every answer takes 300 ms to arrive.

### What you are asked to do

Review the pull request as if the author sat two desks away and the code would ship to real users next week. Find what is wrong, decide how serious each finding is, and say it in a way the author can act on.

There are problems of every severity in this PR: some would block the release, some are wrong but not urgent, some are matters of taste. Part of the exercise is telling them apart. Do not pad the review: a finding you cannot explain is not a finding.

You may run the app and the tests. Reading comes first, but running the code is allowed and cheap. Use it for ten minutes the way a user would, with logcat open. If you want to confirm a finding by changing code, do it on a scratch branch and throw the change away. Nothing you change in the code counts.

### What to deliver

1. **`REVIEW.md`.** The file has four sections with headings already in place. Fill them in:
   1. **Summary and decision.** Three lines that say what the PR does, what state it is in, and your decision: approve, request changes, or block. Define block as "the approach has to change, not only the code".
   2. **Findings table.** One row per finding: severity (Blocking, Major, Minor, Nit), file and line, what is wrong, why it matters, the fix in one line. Order by severity, most serious first. See the severity scale in the full brief.
   3. **The three comments you would write first.** Word them as you would post them to the author: kind, specific, actionable. Each one names the line, says what is wrong, says why in one or two sentences, and proposes a fix. Say in one line why these three come first.
   4. **What you would ask to be added to tests.** Which behaviours need a test before this merges, and what is wrong with the two tests that came with the PR.
2. **`NOTES.md`.** The file has three questions. Answer each in two to five lines. Write it in your own words.

### Rules and time

- No AI-written review and no AI-written notes. Documentation is open.
- Commit as you go. `REVIEW.md` with the findings table, then the comments and the decision, then `NOTES.md` is a good rhythm.
- Three hours in total. Suggested split: 45 minutes to read `PR.md`, the code and the tests, and to run the app; 1 hour 30 minutes to write the findings table; 30 minutes to word the three comments and the decision; 15 minutes to check your review against the rubric. Stop at 3 hours even if not finished.
- If you run out of time, write in `NOTES.md` what is missing. Six findings with the right severity beat fifteen findings that are all "Major".
- What you will learn and how hard this is: see `LEARNING.md` in this folder.
- Out of scope: do not fix the code, do not review `FakeClaimsService.kt` or the Gradle files, do not propose a DI framework or new libraries, no UI tests.

### When you are done

Work on a branch named `11-code-review`. When you stop, open [`solutions/11-code-review/SOLUTION.md`](../solutions/11-code-review/SOLUTION.md) and compare its findings table with yours, row by row. Then read `solutions/11-code-review/REVIEW.md`, the model review. The "Common mistakes a reviewer makes" section at the end of `SOLUTION.md` is the review your review would have received.

---

## Full brief (reference)

### The app in detail

Kotlin, Compose, ViewModel + StateFlow, OkHttp + kotlinx.serialization. No Room, no Navigation, no Retrofit. Same toolchain as assignments 01 to 10 (Gradle 9.6.0, AGP 9.4.1, Kotlin 2.4.20, Compose BOM 2026.09.00, OkHttp 5.5.0, JDK 17). Open `interview-prep-11-code-review` in Android Studio as the project root.

Files in `app/src/main/java/dev/aliziwa/expenses`:

| File | In the PR | What it does |
|---|---|---|
| `Models.kt` | Yes | `Category` and `Claim`. `Claim` is also used by the reports screen of the main app, which is not in this folder. |
| `ClaimsApi.kt` | Yes | `POST /v1/claims`, blocking, returns the saved `Claim` or throws `ClaimsApiException`. |
| `ClaimsViewModel.kt` | Yes | Holds `UiState`. `submit()` builds the claim, posts it, updates the history. |
| `ClaimsScreen.kt` | Yes | The one Compose screen: the form, the Submit button, the total, the list. |
| `FakeClaimsService.kt` | No | The fake service, as an OkHttp interceptor. Not part of the review. |
| `MainActivity.kt` | No | Creates the ViewModel and shows the screen. |

Test files in `app/src/test/java/dev/aliziwa/expenses`: `ClaimsViewModelTest.kt` (the two tests the PR added, part of the review), `MainDispatcherRule.kt` (swaps `Dispatchers.Main` for a test dispatcher; was already in the project).

The service contract: `POST /v1/claims` with a JSON body `{"amount": 12.5, "category": "TRAVEL", "receiptNote": "Taxi"}` and an `Authorization: Bearer <key>` header answers `201` with `{"id": "C-1001", "amount": 12.5, "category": "TRAVEL", "receiptNote": "Taxi", "status": "Pending"}`, or `400`, `401`, `422` with `{"error": "..."}`.

### Severity scale

Use these four words and nothing else in the findings table.

| Severity | Meaning | What happens to the PR |
|---|---|---|
| Blocking | Users lose money or data, the app crashes on normal input, or a secret leaks. | Must be fixed before merge. One Blocking finding means the decision cannot be "approve". |
| Major | Wrong behaviour on a path users will hit, or a design choice that forces a rewrite later (a leak, a wrong thread, a swallowed error). | Fix before merge, or merge with a ticket only if the team lead agrees in writing. |
| Minor | Works today, will break with the next change, or costs the next reader time. | Fix now if cheap, otherwise a follow-up with a ticket number in the comment. |
| Nit | Naming, wording, formatting, a description that does not match the diff. | The author decides. Mark it "nit:" so they know. |

### What a finding looks like

A finding has five parts, and the table has a column for each: where (file and line), what is wrong (one sentence, the fact), why it matters (what a user or the next engineer sees), the fix (one line, concrete), and the severity. "This is not idiomatic" is not a finding. This one is, taken from another codebase: "`OrdersViewModel.kt` line 40: `orders.first()` throws on an empty list; a new user with no orders crashes the app on open; use `firstOrNull()` and show the empty state."

### Deliverables in detail

1. **Summary and decision.** Line 1: what the PR does. Line 2: its state (for example "the structure is right, three things cannot ship"). Line 3: the decision and the one condition that matters most. The decision follows from the table: any Blocking row means "request changes" or "block"; "block" only when the approach itself is wrong.
2. **Findings table.** Columns: `#`, `Severity`, `File and line`, `What is wrong`, `Why it matters`, `Fix in one line`. Sorted Blocking, Major, Minor, Nit. Line numbers are the ones in this folder. A row may cover two lines when they are one problem (for example a field and the place it is used). If two findings share a root cause, say so in the "Fix" column instead of repeating the fix.
3. **The three comments.** Each comment: the location, one sentence that states the fact, one or two sentences on the consequence, a proposed fix, and, where it helps, a test that would pin it. Address the author directly. No "obviously", no "just", no "why did you". Write them so a tired colleague could act on each without asking you a question.
4. **Tests.** Say what each of the two existing tests proves (if anything) and what to do with them. Then list the tests you would require before merge, as sentence-length names ("submitting 12,50 shows a message and does not crash"), with one line each on what double you would use (MockWebServer for HTTP, a test dispatcher for coroutines).
5. **`NOTES.md`.** Three questions, two to five lines each.

Suggested commit order: `REVIEW.md` with the findings table; the three comments and the decision; the test section; `NOTES.md`.

### Rubric (1 to 5 each, 20 to pass)

| Dimension | What 5 looks like |
|---|---|
| Correctness | Found every Blocking problem and every Major one; did not invent issues; each row states a fact that can be checked at the line it names |
| Architecture and boundaries | Recognised the findings where the wrong layer holds the wrong thing (a lifecycle object, a thread choice, an error that never reaches the screen) as boundary problems, not as style; named where each belongs |
| Code quality and idiom | Each fix in the table is the idiomatic one and fits in one line: it names the type, the API or the pattern to use, never "handle this better" |
| Tests | Judged each existing test by whether it can fail; asked for the tests that pin every Blocking and Major finding, with the right double for each |
| Communication | Severity matches consequence; the three comments are ones a colleague would thank you for; the decision follows from the table; the summary fits in three lines |

### References

These pages back the findings a reviewer of any Android PR should be able to make. Read them after your first pass through the code, not before: before, they work as hints.

- Keeping work off the main thread and injecting dispatchers: [Best practices for coroutines in Android](https://developer.android.com/kotlin/coroutines/coroutines-best-practices) (main-safety, "don't hardcode Dispatchers")
- What happens when real network code runs on the main thread: [`NetworkOnMainThreadException`](https://developer.android.com/reference/android/os/NetworkOnMainThreadException)
- Why a ViewModel must not hold a `Context`: [ViewModel overview](https://developer.android.com/topic/libraries/architecture/viewmodel) (the "ViewModels shouldn't hold any references of lifecycle-related APIs" paragraph)
- One-shot messages (Toast, Snackbar) as UI state instead of a call from the ViewModel: [UI events](https://developer.android.com/topic/architecture/ui-layer/events)
- Secrets in logs: [Log info disclosure](https://developer.android.com/privacy-and-security/risks/log-info-disclosure); secrets out of source: [Secrets Gradle plugin](https://github.com/google/secrets-gradle-plugin) (keys from `local.properties` into `BuildConfig`)
- Why `catch (e: Exception)` around suspending code is a problem: [Cancellation and timeouts](https://kotlinlang.org/docs/coroutines-cancellation.html) (`CancellationException` is how a coroutine learns it was cancelled)
- Why a `StateFlow` does not emit when the new value equals the old one: [`StateFlow`](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/-state-flow/) ("values in state flow are conflated using `Any.equals`")
- Money: [`BigDecimal`](https://docs.oracle.com/javase/8/docs/api/java/math/BigDecimal.html); parsing numbers the way the user's locale writes them: [`NumberFormat`](https://docs.oracle.com/javase/8/docs/api/java/text/NumberFormat.html) (`getInstance(Locale)`, `parse`)
- Coroutines in tests, for the tests you will ask for: [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test); fake HTTP server: [MockWebServer](https://github.com/square/okhttp/blob/master/mockwebserver/README.md)
