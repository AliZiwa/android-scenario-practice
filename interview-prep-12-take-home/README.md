# Assignment 12: Take-home simulation

**Area:** Take-home · **Timebox:** 3 hours · **Branch:** `12-take-home` · **Solution:** [`solutions/12-take-home`](../solutions/12-take-home), read it only after you tried

## Start here

This section is the whole assignment. Read it in five minutes. The "Full brief" section below is the detailed reference for when you work on one specific point.

### This one has a different shape

In assignments 01 to 11 something was broken and you fixed it. Here nothing is broken. You get a product spec (`SPEC.md`), a working API client, a fake service, and an empty screen. You build the feature from the spec, with tests and notes, in three hours. That is what a real take-home looks like, and the timebox is the point: a reviewer learns more from what you chose to build first and what you wrote down about the rest than from a complete feature delivered late.

### What the app is

OnCallRoster is a one-screen app for a field technician. It shows this week's on-call shifts. Some shifts are swappable: the technician can ask a named colleague to take one. The app sends that request to the roster service and shows the shift as "Swap requested" straight away, before the service answers. If the service says no, the row goes back.

There is no real service. A fake one lives inside the app (`FakeRosterService.kt`) and pretends to be the two endpoints. You do not change the fake.

The starting code is small: 4 Kotlin files in `app/src/main`, about 250 lines including comments. Read them before you start, in this order: `SPEC.md` (not code, but first), `Models.kt`, `RosterApi.kt`, `FakeRosterService.kt`, `MainActivity.kt`. The test folder has only `MainDispatcherRule.kt`.

### How the fake service behaves

Once your screen works, try these. These are test scenarios, not tasks.

| What you do | What the fake does |
|---|---|
| Open the app | After 800 ms, seven shifts for "Ali", Mon 21 Dec to Sun 27 Dec. `S-3` (Wed) and `S-5` (Fri) are swappable. |
| Request a swap on `S-3`, type a name, Send | 800 ms later, `200 {"status":"requested"}`. The row stays "Swap requested". |
| Request a swap on `S-5`, type a name, Send | 800 ms later, `409 {"error":"already_swapped"}`. The row must go back to "Request swap" with "Already swapped by someone else". |
| Turn on "Simulate offline", then Send a swap | The request fails at once with an `IOException`, as a dropped connection would. The row must go back with "No connection, try again". |
| Turn on "Simulate offline", then Retry the list | The load fails the same way. The list must show a message and a Retry button. |
| Load the week again after a swap | `S-3` is swappable again. The fake does not remember swaps. That is a limit of the fake, not a bug. |

### What to build

The spec is in `SPEC.md`. In one paragraph: a list of this week's shifts with loading and error states and a Retry button; a "Request swap" button on swappable shifts that opens an inline name field and a Send button; an optimistic "Swap requested" state that rolls back with a message on `409` or on no connection; a "Simulate offline" switch; six unit tests; and `NOTES.md`.

Build it in this order, and stop at the time marks even if a step is not finished:

1. **0:00 to 0:20. Read.** `SPEC.md`, then the four Kotlin files. Write down, on paper, what `UiState` holds and what happens to it on each event. Decide the shape of one row.
2. **0:20 to 1:20. The list.** `RosterViewModel` with a constructor `RosterViewModel(api: RosterApi, io: CoroutineDispatcher = Dispatchers.IO)`, a `load()`, one `UiState`, and `RosterScreen` with the loading, error and ready states and the Retry button. Wire it in `MainActivity`. Write the two load tests now, with a fake `RosterApi` in the test file whose functions `delay(800)`.
3. **1:20 to 2:20. The swap.** The inline field, Send, the optimistic transition, the call, and the two rollbacks. Put the transition and the rollback in pure functions over the list of rows, in their own file, and test those functions first; the ViewModel then calls them.
4. **2:20 to 2:50. The remaining tests.** The four swap tests. For every test, do this check once: break the behaviour it tests, run it, see it fail, restore the behaviour.
5. **2:50 to 3:00. `NOTES.md`.** Three questions, two to five lines each. Say what is missing.

Stop at 3 hours even if not finished. A take-home reviewer reads the tests and the notes first.

### What to deliver

1. **The feature**, as far as you got in order: the list before the swap, the swap before the polish.
2. **Tests**, file names `RosterViewModelTest.kt` and `RosterRulesTest.kt` (or whatever you called the pure functions' file). The six tests in `SPEC.md` item 6, in virtual time, no `Thread.sleep`, no real network, no `Dispatchers.IO`. Say in `NOTES.md` which test you broke on purpose and what you saw.
3. **`NOTES.md`.** The file has three questions. Answer each in two to five lines. Write it in your own words. If something is missing, say so there; a reviewer who finds out from the code instead of from the notes marks it twice.

### Rules and time

- No AI-written code and no AI-written notes. Documentation is open.
- Commit as you go. One step of the build order per commit is a good rhythm. A reviewer reads the commit list to see the order you built things in.
- Three hours in total. Suggested split: 20 minutes to read the spec and the code; 60 minutes on the list with loading and error; 60 minutes on the swap with the optimistic update and rollback; 30 minutes on the tests; 10 minutes on `NOTES.md`. Stop at 3 hours even if not finished.
- If you run out of time, write in `NOTES.md` what is missing. A working list with two honest tests and clear notes beats a complete swap with no tests.
- What you will learn and how hard this is: see `LEARNING.md` in this folder.
- Out of scope: no Hilt or other DI framework, no Turbine or other test library beyond what is in `libs.versions.toml`, no UI tests, nothing beyond `SPEC.md`. Do not change `FakeRosterService.kt`; you may change `RosterApi.kt` and `Models.kt` if your design needs it, but the solution does not.

### When you are done

Work on a branch named `12-take-home`. When you stop, open [`solutions/12-take-home/SOLUTION.md`](../solutions/12-take-home/SOLUTION.md) and compare it with your branch, step by step. The "Common mistakes in take-homes" section at the end is the review you would have received.

---

## Full brief (reference)

### The app in detail

Kotlin, Compose, ViewModel + StateFlow, OkHttp + kotlinx.serialization. No Room, no Navigation, no Retrofit. Same toolchain as assignments 01 to 11 (Gradle 9.6.0 wrapper, AGP 9.4.1, Kotlin 2.4.20, Compose BOM 2026.09.00, OkHttp 5.5.0, coroutines 1.11.0, JDK 17, minSdk 26). Open `interview-prep-12-take-home` in Android Studio as the project root.

Files in `app/src/main/java/dev/aliziwa/roster`:

| File | What it does |
|---|---|
| `Models.kt` | `THIS_WEEK`, `Shift`, `SwapRequest` (the POST body), and the two sealed results: `ShiftsResult` (`Loaded`, `ServerError`, `NoConnection`) and `SwapResult` (`Requested`, `AlreadySwapped`, `ServerError`, `NoConnection`). Given. |
| `RosterApi.kt` | The `RosterApi` interface (two `suspend` functions) and `HttpRosterApi`, the OkHttp implementation. Blocking inside; call it under `withContext(io)`. Each function takes a `simulateOffline` flag that sets the `X-Simulate: offline` header. Given, complete, not part of the exercise. |
| `FakeRosterService.kt` | The fake service, as an OkHttp interceptor. Given. Do not change it. |
| `MainActivity.kt` | Builds `HttpRosterApi` with the fake inside and shows a placeholder text. You replace the placeholder with your screen and pass `api` to your ViewModel. |
| `RosterViewModel.kt` | Yours to write. |
| `RosterScreen.kt` | Yours to write. |
| `RosterRules.kt` | Yours to write: the pure functions over the list of rows (the suggested name; any name is fine). |

Test files in `app/src/test/java/dev/aliziwa/roster`: `MainDispatcherRule.kt` (swaps `Dispatchers.Main` for a test dispatcher). Nothing else. There are no tests for `HttpRosterApi` in this folder; it is the same shape as the tested clients in assignments 06 and 08.

### Behaviour contract

What the app must do when you are finished. Every line can be tested without a device and without waiting, and the review checks each one.

- The ViewModel loads `THIS_WEEK` once when it is created. While the call runs, the list state is loading. On `Loaded`, the rows are on screen in the service's order; a swappable shift has a "Request swap" button, the others have none.
- On `ServerError(code)` the list state is failed with "Service error {code}"; on `NoConnection` it is failed with "No connection". Retry (`load()`) goes back to loading, then to the new answer.
- Tapping "Request swap" on a row puts that row in an editing state with an empty name. Typing changes the name of that row only. Send with a blank name does nothing.
- Send with a name moves the row to "Swap requested" before the call is made (that is, before any virtual time passes), and makes exactly one call, with that shift id and that name.
- A `Requested` answer leaves the row as "Swap requested". An `AlreadySwapped` answer puts the row back to "Request swap" with the message "Already swapped by someone else". A `NoConnection` answer puts it back with "No connection, try again". Other rows are never touched.
- While a swap is in flight, a second Send for the same row makes no second call. After the answer, the row's state decides: a confirmed row cannot be sent again; a rolled-back row can.
- The "Simulate offline" switch is read at the moment of the tap (load or send) and passed to the API call as `simulateOffline`.
- The optimistic transition and the rollback are pure functions of the row list; they can be tested with no ViewModel, no dispatcher and no fake.
- No test uses `Thread.sleep`, `Dispatchers.IO` or the real network. The whole suite runs in under two seconds.

### Deliverables in detail

1. **State.** One `data class UiState` with the list state and the switch. The list state is one of loading, failed with a message, or ready with a `List<ShiftRow>`. A `ShiftRow` holds the `Shift`, the row's swap state (not swappable, available, editing with the typed name, requested) and an optional message. Keep the names you like; keep the shape: one state object, no `loading: Boolean` next to an `error: String?` next to a list.
2. **ViewModel.** `RosterViewModel(api: RosterApi, io: CoroutineDispatcher = Dispatchers.IO)`, an `init { load() }`, and one function per event: `load()`, `onSimulateOffline(Boolean)`, `startSwap(id)`, `onColleagueChanged(id, name)`, `send(id)`. `load()` keeps one `Job` and cancels the previous one. `send(id)` reads the row, returns if the row is not in the editing state or the name is blank, applies the optimistic transition, then launches the call and applies the rollback if the answer asks for it. A `factory(api)` for `MainActivity`.
3. **Pure functions.** In `RosterRules.kt`: the mapping from `ShiftsResult` to the list state, `markRequested(rows, id)`, `rollback(rows, id, message)`, and the message for each `SwapResult`. `rollback` changes a row only if that row is in the requested state, so an answer that arrives after a reload changes nothing.
4. **Screen.** `RosterScreen(viewModel)`: a top bar, a row with the switch, then `when` over the list state: "Loading...", or the message with a Retry button, or a `LazyColumn` of rows. Each row draws its own swap state. Keep it dumb; every decision is in the ViewModel or the rules.
5. **Tests.** `MainDispatcherRule(StandardTestDispatcher())`, and pass `mainDispatcher.dispatcher` as `io`, so `withContext(io)` and `viewModelScope` share one scheduler. A fake `RosterApi` in the test file: every function `delay(800)`, records each call (which shift, which name, the offline flag), answers what the test told it to, and answers `NoConnection` when the flag is on, like the real fake. One small `viewModel(api)` helper. For the "before the call answers" assertions, read `state.value` right after `send(id)` and before `advanceUntilIdle()`. Expected values are typed by hand, never computed.
6. **`NOTES.md`.** Three questions, two to five lines each.

Suggested commit order: the state and the rules with their tests; the ViewModel's `load()` with the two load tests; the screen for the list; the swap in the rules and the ViewModel with the four swap tests; the swap in the screen; `NOTES.md`.

### Rubric (1 to 5 each, 20 to pass)

For a take-home the rubric reads a little differently. "What 5 looks like" is written for a feature built from a spec, not for a fix.

| Dimension | What 5 looks like |
|---|---|
| Correctness | The spec, including both rollbacks and the no-duplicate rule, holds and has a test for each line; the loading and failed states of the list are real and Retry works; what was not built is named in the notes, not discovered in the code |
| Architecture and boundaries | The ViewModel talks to the `RosterApi` interface and an injected dispatcher; the state is one `UiState` with a sealed list state and one row type; the optimistic update and the rollback are pure state transitions with no coroutine in them |
| Code quality and idiom | One `Job` for the load; the row's state is the guard against a duplicate send, not a separate flag; sealed results mapped with `when`, no exception for a `409`; a dumb screen; names say what things are |
| Tests | The six listed tests, in virtual time, with a `delay`-based fake that records calls; the "before the answer" assertions read the state before time advances; the pure functions have their own tests; no sleeps; each test was seen to fail once |
| Communication | `NOTES.md` says what was built first and why, where the optimistic update lives, what rollback checks, and what is missing; it matches the code; the commit list shows the order |

### References

- Where state lives and what a state holder does: [UI layer](https://developer.android.com/topic/architecture/ui-layer) and [State holders and UI state](https://developer.android.com/topic/architecture/ui-layer/stateholders)
- Virtual time in tests: [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test) (`StandardTestDispatcher`, `advanceUntilIdle`, `Dispatchers.setMain`)
- Collecting a flow in `backgroundScope` during a test: [Testing Kotlin flows on Android](https://developer.android.com/kotlin/flow/test)
- Fakes, stubs and mocks: [Use test doubles in Android](https://developer.android.com/training/testing/fundamentals/test-doubles)
- Why a cancelled coroutine stops at its next suspension: [Cancellation and timeouts](https://kotlinlang.org/docs/coroutines-cancellation.html)
