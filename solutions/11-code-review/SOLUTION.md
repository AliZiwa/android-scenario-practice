# Assignment 11 solution: ExpenseClaim

This folder is the exercise in `../../interview-prep-11-code-review` with the review written. The code is unchanged: the solution of a review is the review. Read the exercise README first. Try the exercise yourself before you read this.

## How to use this folder

1. Put your `REVIEW.md` next to `REVIEW.md` in this folder. Compare the findings tables row by row: for each of the ten rows here, did you have it, and did you give it the same severity? A row you had at a different severity is worth more thought than a row you missed.
2. Read the three comments here, then yours. For each of yours, check: does it name the line, state the fact, say the consequence, propose the fix? Could the author start without replying?
3. Read "Common mistakes a reviewer makes" at the end. That is the review your review would have received.
4. Optional: open this folder in Android Studio as the project root and run `./gradlew testDebugUnitTest`. The two PR tests pass (both are findings). Run the app and reproduce the Blocking rows: type `12,50` and tap Submit; submit `0.10` then `0.20`; run `adb logcat -s Claims` while submitting.

## What is in this folder

| File | Status |
|---|---|
| `app/**` | Identical to the exercise. No fix was applied, on purpose. |
| `PR.md` | Identical to the exercise. The pull request under review. |
| `REVIEW.md` | New. The model review: summary and decision, the ten findings, the three comments, the tests to add, and "How the issues were found: the reading order". |
| `NOTES.md` | The three questions answered. |
| `SOLUTION.md` | This file. |

There are no fix tests in this assignment. The two tests in `ClaimsViewModelTest.kt` are the PR author's and pass on the code as it is; what is wrong with them is row 9.

## The ten issues

Severity, where, what, and the one-line fix. `REVIEW.md` has the "why it matters" column and the reproduction for each.

| # | Severity | Where | What | Fix in one line |
|---|---|---|---|---|
| 1 | Blocking | `ClaimsApi.kt` 50 and 25 | Live API key in source; logged on every request. | Delete the log; key from `BuildConfig` via `local.properties` or CI; rotate the key. |
| 2 | Blocking | `ClaimsViewModel.kt` 56 | `toDouble()` on user text, outside any `try`: `12,50`, `""` and `12.50 EUR` crash the app. | A `parseAmount(text): Long?` (or `BigDecimal?`) using the locale's `NumberFormat`; a message on null. |
| 3 | Blocking | `Models.kt` 19; `ClaimsScreen.kt` 76 and 86 | Money as `Double`; `sumOf` total prints `0.30000000000000004`; rows print `12.5`. | Cents in a `Long` (or `BigDecimal` scale 2) in the model and the JSON; currency formatting for display. |
| 4 | Major | `ClaimsViewModel.kt` 60 to 63 | Blocking HTTP call inside `launch(Dispatchers.Main)`. | `withContext(io) { api.submit(draft) }` with `io` injected. |
| 5 | Major | `ClaimsViewModel.kt` 40, 43 to 45, 74; `ClaimsScreen.kt` 35 to 36 | Activity `Context` held in the ViewModel for a Toast. | Remove it; `message` in `UiState`, Snackbar in the screen, `messageShown()` to clear. |
| 6 | Major | `ClaimsViewModel.kt` 53; `ClaimsScreen.kt` 72 | No guard against a second submit during a request. | `if (submitting) return` and `enabled = !state.submitting`; idempotency key for a real backend. |
| 7 | Major | `ClaimsViewModel.kt` 65 to 69 | `catch (e: Exception)` swallows all failures; success lines run after the `try` on failure; form cleared on failure. | Catch `IOException` and `ClaimsApiException`, set `error`; success update inside the `try`. |
| 8 | Minor | `ClaimsViewModel.kt` 39 and 68 | `MutableList` field aliased into state; same instance each time; `StateFlow` equality means a list-only change does not emit. | Delete the field; `copy(claims = it.claims + saved)`. |
| 9 | Minor | `ClaimsViewModelTest.kt` 16 to 23 and 32 | `starts empty` cannot fail; the other sleeps 500 ms for nothing and will race once row 4 is fixed. | Delete the first; rewrite the second on MockWebServer with a `StandardTestDispatcher`; add the seven tests in `REVIEW.md` section 4. |
| 10 | Nit | `PR.md`; `Models.kt` 21 | "Cosmetic" rename of a public field used by the reports screen; one commit named "wip". | Keep the name or split the rename out; squash with a real message. |

### Notes on the rows people miss

**Row 3 is the one most reviews lose.** `Double` looks normal for an amount, and the screen shows `12.5` rather than something alarming until two amounts are added. The test is simple: what does `0.1 + 0.2` print? If a reviewer does not know the answer by heart, the fix for the reviewer is to learn it now; it comes up in every app that shows a price.

**Row 4 is hidden by the fake.** A real server would throw `NetworkOnMainThreadException` on the first submit. The fake interceptor answers before OkHttp opens a socket, so the only symptom on the emulator is a 300 ms freeze and a progress bar that never appears. This is why "tested manually on a Pixel emulator" is a statement about the fake, not about the code. The reviewer's job is to read `launch(Dispatchers.Main)` next to a function documented as "blocking; the caller picks the thread" and not need the emulator.

**Row 7 has two halves.** The first is the width of the catch. The second is the position of the success lines. Many reviews name one. The fix for the second half is a line move; the fix for the first half is naming the two exception types. After row 4 is fixed, `catch (e: Exception)` would also catch `CancellationException`, which is how a coroutine learns it was cancelled; swallowing it makes a cancelled submit run the "Submitted" lines.

**Row 8 is latent, and saying so is part of the finding.** The screen updates today only because `submitting` and `amountText` change in the same `copy` as the list. A reviewer who writes "the UI never updates" has not read line 68; a reviewer who writes "works today because other fields change in the same update, breaks on the first list-only change" has. Minor, not Major, because no user sees it in this PR.

**Row 9: the sleep is dead code, not a slow test.** Trace it: `MainDispatcherRule()` installs an unconfined test dispatcher as Main; `launch(Dispatchers.Main)` on an unconfined dispatcher runs the body immediately; the body blocks on the fake for 300 ms; `submit()` returns with the claim already in the list. The sleep then waits 500 ms for nothing. The day row 4 is fixed, the call moves to IO and the sleep becomes a real race. A test that passes for a reason the author did not intend is worse than a missing test, because it looks like coverage.

## The three comments, worded

The three Blocking rows, in the words a colleague would post. After each one, a note on the wording.

### Comment 1, on `ClaimsApi.kt` line 25

> **Blocking.** Line 25 logs the live API key on every request, and line 50 keeps it in source. Anyone with the repo, the APK or `adb logcat` can read it, and a `Log.d` is not stripped from release builds by default.
>
> Could you: (1) remove the `Log.d` line (log the path if you need the trace, never the token), (2) move the key to a `BuildConfig` field fed from `local.properties` locally and from a CI secret on the build server, and (3) rotate this key today, since it is already in the branch history and rotation is the only thing that undoes that.
>
> Happy to pair on the Gradle part, it is about ten lines. If you want the long version of why: [Log info disclosure](https://developer.android.com/privacy-and-security/risks/log-info-disclosure).

Why this wording: the severity word is first, so the author knows the weight before the detail. The three steps are numbered and each is a thing to do, not a thing to think about. "Rotate today" is said once, with the reason, because it is the one step the author might otherwise skip. The offer to pair takes the sting out of a Blocking label on a security problem without softening the label.

### Comment 2, on `ClaimsViewModel.kt` line 56

> **Blocking.** `toDouble()` throws on `12,50` (what most users in Europe type), on an empty field, and on `12.50 EUR`. It runs before the coroutine and outside the `try`, so the exception goes straight to the click handler and the app crashes.
>
> Suggest a small `parseAmount(text: String): Long?` (cents, or `BigDecimal?`) that uses `NumberFormat.getInstance(locale)`, returns null on anything it cannot read, and a `message` in the state when it returns null. Then `submit()` starts with `val amount = parseAmount(current.amountText) ?: return showMessage("Enter an amount like 12,50")`.
>
> Three tests would pin it: `"12,50"`, `""`, `"abc"`. All three run without a device.

Why this wording: three concrete inputs, so the author can reproduce in ten seconds. The fix is a signature, not a paragraph, and it is shaped so that row 3's fix fits into it (the return type is already the money type). The tests are named so the author knows what "done" looks like.

### Comment 3, on `Models.kt` line 19

> **Blocking.** `amount: Double`. Try it on the emulator: submit 0.10, then 0.20, and the total reads `0.30000000000000004 EUR`. Submit 12.50 and the row reads `12.5 EUR`. Binary floating point cannot hold most decimal amounts exactly, and the error grows as the total grows.
>
> Suggest `amountCents: Long` in `Claim` and in the JSON (the service team will thank you: it is what they store), or `BigDecimal` with `setScale(2)` if you prefer. Display goes through `NumberFormat.getCurrencyInstance(locale)`, so the user also gets their own decimal separator back.
>
> This touches the same lines as comment 2, so one commit for both is fine.

Why this wording: the reproduction comes before the theory, because "try it" is more convincing than "floating point" to someone who has used `Double` for years. Two acceptable fixes are offered, with a preference, so the author keeps a choice. The last line links the two comments so the author plans one change, not two.

## The merge decision and why

**Request changes.**

- Not "approve": three Blocking rows. One would be enough. The severity scale in the README says so, and the decision has to follow the table, not the overall impression of the PR.
- Not "block": the structure is the right structure. `ViewModel` with one `StateFlow`, an API class that is the only thing that knows HTTP, a screen that renders state and calls two kinds of functions. Every row in the table is a change inside that structure; none of them says "start again". "Block" is for a PR where the fix is a different design, and saying "block" here would tell the author the wrong thing about their work.
- The one condition named in the summary is the key rotation, because it is the only finding where waiting for the next revision makes things worse: every hour the key is in a branch others can fetch is an hour it may be copied.

What the author hears, in order: the shape is right; three things cannot ship and here is how to fix each; four more before merge; the rest when convenient. That order is the review.

## Common mistakes a reviewer makes

1. **Nitpicking first.** Twelve comments on naming, spacing and `Category.label`, and the key leak is comment thirteen. The author fixes the first twelve, the reviewer approves out of fatigue, the key ships. Severity first, always.
2. **Rewriting the author's design.** "I would have used a sealed `SubmitResult` and a repository layer" is a different PR. The review is about whether this code can ship, not whether you would have written it. Keep design preferences for a follow-up conversation, or for the day the design is the problem (it is not here).
3. **Missing the money type.** `Double` reads as normal. It is the most expensive row in the table and the easiest to walk past.
4. **Approving on manual testing.** "Tested manually on a Pixel emulator" and a green test file are not evidence; they are claims. The emulator talked to a fake that never opens a socket, with an English locale, with amounts that happen to be representable. The review checks the code against what real users and a real server do.
5. **Everything is Major.** A table with ten Major rows gives the author no order. If you cannot say what a user loses, it is not Blocking; if you cannot say what breaks, it is not Major.
6. **Inventing issues.** "StateFlow should be SharedFlow", "the enum should be a sealed class", "the fake should use Retrofit". A finding is a fact at a line with a consequence. Padding the table makes the real rows look like padding too.
7. **Questions instead of statements.** "Have you considered that `toDouble()` might throw?" asks the author to do the reviewer's work. The reviewer knows it throws; say so, say on what input, say the fix.
8. **Skipping the test file.** The tests are part of the diff. A test that cannot fail is a finding; a test that passes by accident is a finding; and the tests the PR does not have are the reviewer's list for section 4.
9. **Naming one half of a two-part problem.** Row 7: the wide catch, or the lines after the try, but not both. Row 1: the log, but not the constant, or the constant, but not the rotation.
10. **Reviewing the description instead of the diff.** The description says "no behaviour change". The diff renames a public field. The reviewer who reads the description and skims the diff approves a compile break in the reports screen.

## What the rubric would say

| Dimension | Score | Why |
|---|---|---|
| Correctness | 5 | All three Blocking rows and all four Major rows found; every row names a line and a fact that can be checked there; nothing invented. |
| Architecture and boundaries | 5 | The `Context` in the ViewModel (row 5) and the HTTP call on Main (row 4) are named as the wrong layer holding the wrong thing, and the fix says where each belongs: the message in state and the Snackbar in the screen; the call in `withContext(io)` with the dispatcher injected. The swallowed error (row 7) is named as an error that never reaches the screen. |
| Code quality and idiom | 5 | Each fix is one idiomatic line: cents in a `Long` or `BigDecimal`, locale `NumberFormat`, `withContext` with an injected dispatcher, a `submitting` guard, two named exception types, `it.claims + saved`, `message` in `UiState`. |
| Tests | 5 | The tautology and the dead sleep are both named with the reason the sleep "works"; seven tests are asked for, each with its double (MockWebServer, `StandardTestDispatcher`, pure functions for parsing and totals). |
| Communication | 5 | Severity follows consequence; the three comments each have location, fact, consequence, fix and a test; the decision follows from the table and names the one urgent condition; the summary is three lines. |

Total 25 of 25.
