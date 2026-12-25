# Review: PR #41, Add expense submission and claim history

This is the model review. It is written the way it would be posted: the author reads sections 1, 3 and 4 first, and the table in section 2 is the full list they work through. The last section, "How the issues were found", is for you, not for the author.

## 1. Summary and decision

The PR adds the claim form, the submit call and the history list, in the right structure: a `ViewModel` with one `StateFlow`, an API class that knows HTTP, a screen that only renders state.
It cannot ship as it is: the live API key is in the source and in logcat, a comma in the amount crashes the app, and amounts are `Double`, so totals are wrong by construction.
**Request changes.** Not block: every problem is a local fix inside the structure you chose. One thing cannot wait for the next revision: rotate the key today, it is already in the branch history.

## 2. Findings

Line numbers are the ones in this folder. Rows 1 to 3 block the merge. Rows 4 to 7 must be fixed before merge too, or agreed as follow-ups in writing. Rows 8 to 10 are for the next revision or a ticket.

| # | Severity | File and line | What is wrong | Why it matters | Fix in one line |
|---|---|---|---|---|---|
| 1 | Blocking | `ClaimsApi.kt` 50 and 25 | The live API key is a constant in source, and line 25 writes it to logcat on every request. | Anyone with the repo, the APK or `adb logcat` has the key. Logcat is readable by other apps on older devices and ends up in bug reports. A "TODO before release" does not stop a merge to `main` from shipping. | Delete the `Log.d`; read the key from a `BuildConfig` field fed by `local.properties` or CI; rotate this key now. |
| 2 | Blocking | `ClaimsViewModel.kt` 56 | `amountText.trim().toDouble()` throws `NumberFormatException` on `12,50`, on an empty field, and on `12.50 EUR`. It runs outside the `try` and outside the coroutine, so the exception reaches the click handler and kills the app. | Most of Europe types a comma. Every submit crashes for those users. An empty field crashes for everyone. | Parse with a function that returns null on bad input (`NumberFormat.getInstance(locale).parse` or a small `parseAmount(text): BigDecimal?`), show a message on null, never call `toDouble()` on user text. |
| 3 | Blocking | `Models.kt` 19, `ClaimsScreen.kt` 76 and 86 | `amount` is a `Double`. The total is `sumOf { it.amount }`, and rows print `${claim.amount}`. | Submit 0.10 and 0.20: the screen says "Total: 0.30000000000000004 EUR". Submit 12.50: the row says "12.5 EUR". Money has to be exact and show two decimals; a `Double` does neither, and the error grows with the number of claims. | Store the amount as cents in a `Long` (or a `BigDecimal` with scale 2) in `Claim` and in the JSON; format for display with the locale's currency format. |
| 4 | Major | `ClaimsViewModel.kt` 60 to 63 | `viewModelScope.launch(Dispatchers.Main)` runs `api.submit(draft)`, a blocking HTTP call, on the main thread. | The UI freezes for the length of the request (300 ms today, seconds on a slow network). With a real server Android throws `NetworkOnMainThreadException`; the fake never opens a socket, which is why manual testing did not show it. `Dispatchers.Main` is also redundant: `viewModelScope` is already on Main. | `val saved = withContext(io) { api.submit(draft) }` with `io: CoroutineDispatcher = Dispatchers.IO` as a constructor parameter, so a test can pass a test dispatcher. |
| 5 | Major | `ClaimsViewModel.kt` 40, 43 to 45, 74; `ClaimsScreen.kt` 35 to 36 | The ViewModel keeps the `Context` the screen gives it. `LocalContext.current` inside an Activity is the Activity. | A ViewModel outlives the Activity on rotation, so it holds a dead Activity (a leak) and toasts into it. Showing UI from the ViewModel also cannot be tested: the test never sees "Submitted". | Remove `attach` and the field; put `message: String?` in `UiState`, show it with a `SnackbarHost` in the screen, clear it with `messageShown()`. |
| 6 | Major | `ClaimsViewModel.kt` 53, `ClaimsScreen.kt` 72 | Nothing stops a second `submit()` while the first is in flight. The button stays enabled and `submit()` does not check `submitting`. | Two taps are two `POST`s and two claims. The user gets paid twice or has to explain a duplicate. Today the frozen main thread (row 4) hides the race; fixing row 4 exposes it. | `if (_state.value.submitting) return` at the top of `submit()` and `enabled = !state.submitting` on the button; for a real backend, an idempotency key per draft. |
| 7 | Major | `ClaimsViewModel.kt` 65 to 69 | `catch (e: Exception)` swallows every failure and only logs it; the state update and the "Submitted" toast come after the `try`, so they run on failure as well, and line 68 clears the form. | On a 422 ("needs a manager's approval") the user sees "Submitted", the claim is not in the list, and the amount and note they typed are gone. Once row 4 is fixed the block suspends, and `catch (e: Exception)` will also catch `CancellationException`, so a cancelled coroutine runs the "success" lines. | Catch `IOException` and `ClaimsApiException` only, set `error = e.message` in the catch, and move the success update (add to list, clear the form, "Submitted") inside the `try` after the call. |
| 8 | Minor | `ClaimsViewModel.kt` 39 and 68 | `claims` is a `MutableList` field, and the same instance is put into `UiState.claims` every time. | `StateFlow` drops a value that `equals` the current one. The screen updates today only because `submitting` and `amountText` change in the same `copy`. The first path that only changes the list (a remove, a refresh) will not reach the screen. The list in the published state is also mutated after publication, which breaks the "state is a snapshot" rule. | Delete the field; `_state.update { it.copy(claims = it.claims + saved) }`. |
| 9 | Minor | `ClaimsViewModelTest.kt` 16 to 23 and 32 | `starts empty` asserts the default values of `UiState`; it passes with the ViewModel body deleted. `submitting a claim adds it to the history` uses `Thread.sleep(500)`, which does nothing here: because of row 4 the whole submit runs synchronously on the unconfined test dispatcher before `submit()` returns. | The first test cannot fail. The second one passes for the wrong reason and will become a 500 ms race the day row 4 is fixed. Neither test covers a failure, a bad amount, or a double tap. | Delete the first; rewrite the second against MockWebServer with an injected `StandardTestDispatcher` and `advanceUntilIdle()`; add the tests in section 4. |
| 10 | Nit | `PR.md` description; `Models.kt` 21 | The description says the rename of `Claim.note` to `receiptNote` is "cosmetic, no behaviour change to existing screens". `Claim` is used by the reports screen, so that screen no longer compiles until it is updated, and the JSON key changes. The history is one commit named "wip". | The reviewer cannot trust the description, and the next person running `git bisect` or `git blame` learns nothing from "wip". | Either keep `note`, or make the rename its own PR that touches the reports screen; squash into one commit with the PR title as the message. |

## 3. The three comments I would write first

These three come first because each one on its own stops the merge, and each is a small, local change the author can start on before reading the rest.

### Comment 1, on `ClaimsApi.kt` line 25

> **Blocking.** Line 25 logs the live API key on every request, and line 50 keeps it in source. Anyone with the repo, the APK or `adb logcat` can read it, and a `Log.d` is not stripped from release builds by default.
>
> Could you: (1) remove the `Log.d` line (log the path if you need the trace, never the token), (2) move the key to a `BuildConfig` field fed from `local.properties` locally and from a CI secret on the build server, and (3) rotate this key today, since it is already in the branch history and rotation is the only thing that undoes that.
>
> Happy to pair on the Gradle part, it is about ten lines. If you want the long version of why: [Log info disclosure](https://developer.android.com/privacy-and-security/risks/log-info-disclosure).

### Comment 2, on `ClaimsViewModel.kt` line 56

> **Blocking.** `toDouble()` throws on `12,50` (what most users in Europe type), on an empty field, and on `12.50 EUR`. It runs before the coroutine and outside the `try`, so the exception goes straight to the click handler and the app crashes.
>
> Suggest a small `parseAmount(text: String): Long?` (cents, or `BigDecimal?`) that uses `NumberFormat.getInstance(locale)`, returns null on anything it cannot read, and a `message` in the state when it returns null. Then `submit()` starts with `val amount = parseAmount(current.amountText) ?: return showMessage("Enter an amount like 12,50")`.
>
> Three tests would pin it: `"12,50"`, `""`, `"abc"`. All three run without a device.

### Comment 3, on `Models.kt` line 19

> **Blocking.** `amount: Double`. Try it on the emulator: submit 0.10, then 0.20, and the total reads `0.30000000000000004 EUR`. Submit 12.50 and the row reads `12.5 EUR`. Binary floating point cannot hold most decimal amounts exactly, and the error grows as the total grows.
>
> Suggest `amountCents: Long` in `Claim` and in the JSON (the service team will thank you: it is what they store), or `BigDecimal` with `setScale(2)` if you prefer. Display goes through `NumberFormat.getCurrencyInstance(locale)`, so the user also gets their own decimal separator back.
>
> This touches the same lines as comment 2, so one commit for both is fine.

## 4. What to add to tests

The two tests in the PR:

- `starts empty`: asserts `""`, an empty list and `false`, which are the defaults in `UiState`. It passes with every line of the ViewModel deleted. Remove it.
- `submitting a claim adds it to the history`: proves that a happy-path submit adds one claim. The `Thread.sleep(500)` is dead code today (the submit runs to completion inside `submit()` because the HTTP call is on the unconfined test main dispatcher) and becomes a race the day the call moves to IO. Rewrite it: inject the API and the IO dispatcher through the constructor, point the API at MockWebServer, use `MainDispatcherRule(StandardTestDispatcher())` and `advanceUntilIdle()`, and assert on `server.takeRequest()` as well as on the state.

Tests required before merge, one line each. HTTP through MockWebServer; coroutine time through the test dispatcher; nothing sleeps.

1. `submitting 12,50 shows a message and does not crash`: pure, no server needed if `parseAmount` is its own function; also `""` and `"abc"`.
2. `two claims of 0.10 and 0.20 total 0.30`: a pure test on whatever computes the total; it fails with `Double`.
3. `a 422 shows the service's message and keeps the form`: `server.enqueue(MockResponse().setResponseCode(422).setBody("""{"error":"..."}"""))`; assert `error`, assert the amount text is still there, assert the list is unchanged, assert no "Submitted".
4. `no connection shows a message`: `SocketPolicy.DISCONNECT_AT_START` with `retryOnConnectionFailure(false)`.
5. `a second submit during a request is ignored`: `StandardTestDispatcher`, call `submit()` twice before `advanceUntilIdle()`, assert `server.requestCount == 1`.
6. `a successful submit adds the claim, clears the form and sets the message`: the rewritten happy path; also asserts the request body has the right JSON keys, which pins the `receiptNote` contract.
7. `the request carries the Authorization header`: `server.takeRequest().getHeader("Authorization")` starts with `Bearer `; this is the test that lets you delete the `Log.d` without losing the trace.

## How the issues were found: the reading order

This is the order I read in, and what each step gave. The whole pass took about forty minutes before writing anything.

1. **`PR.md` before any code.** Write down the claims: "cosmetic rename, no behaviour change", "tested manually", "two tests, both green", "Toast for feedback", "API key wired in, BuildConfig later". Each claim is a question to carry into the code. Two became findings on their own (10, and the "BuildConfig later" half of 1). "Tested manually" and "Toast" became places to look harder (4, 5). One commit named "wip" went straight into row 10.
2. **`Models.kt`, 23 lines.** The type of every field. `amount: Double` is row 3 before the screen is even open. The rename is visible here (`receiptNote`), and the comment says the reports screen uses the class: row 10's second half.
3. **`ClaimsApi.kt`.** Read the imports first: `android.util.Log` in an API class is a flag. Then the companion object: a `const val` that starts with `ek_live_` is row 1. Then every use of it: line 25 logs it. Note what is fine: the error body is parsed defensively, the response is closed with `use`, the exception type carries the code. Say that in the review too.
4. **`ClaimsViewModel.kt`, top to bottom, fields first.** `import android.content.Context` and `android.widget.Toast` in a ViewModel: row 5 before reading a function. `private val claims = mutableListOf<Claim>()` next to a `StateFlow` of a data class with a `List`: row 8, confirmed at line 68. Then `submit()` line by line: `toDouble()` outside everything (row 2); `launch(Dispatchers.Main)` with a blocking call inside (row 4); no check of `submitting` (row 6); `catch (e: Exception)` with the success lines after it (row 7).
5. **`ClaimsScreen.kt`.** Looking for the other end of each ViewModel finding: `attach(context)` at line 36 (row 5), the button without `enabled` at line 72 (row 6), `sumOf` and `${claim.amount}` at lines 76 and 86 (row 3, where the user sees it). Nothing new in the screen itself; that is a good sign for the author.
6. **`ClaimsViewModelTest.kt`.** For each test, ask "what change in the ViewModel would make this fail?". For `starts empty`, nothing. For the second, ask "why does the sleep work?" and trace it: unconfined main, blocking call, done before `submit()` returns. Row 9.
7. **Run it, ten minutes.** `12,50` crashes on the first try. `0.10` then `0.20` shows the long total. `adb logcat -s Claims` shows the token. Tap Submit twice fast: two rows. Enter 600: the screen freezes for a moment (the progress bar never gets a frame, row 4), then "Submitted" appears, no new row, and the form is empty. Each of the top findings now has a reproduction line in the table, which is what turns "I think" into "I saw".
8. **Severity last.** With the full list, ask for each row what a user loses. Money, crash, secret: Blocking. Wrong thread, leak, double claim, lie on failure: Major. Latent list bug and weak tests: Minor. Description and history: Nit. Then write the three comments for the three Blocking rows, and the decision follows from the table.

Things noticed and left out of the review, on purpose: `Category.label` is UI text inside a model (taste, and the author's call); the hardcoded "EUR" (a product question for the team, raised in chat, not on this PR); the ViewModel building its own `OkHttpClient` (the same pattern as the rest of the app today, so a follow-up ticket, mentioned in row 9's fix because the tests need the injection anyway).
