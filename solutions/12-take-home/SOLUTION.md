# Assignment 12 solution: OnCallRoster

This folder is the exercise in `../../interview-prep-12-take-home` with the feature built from `SPEC.md`, the tests written, and `NOTES.md` answered. Read the exercise README and `SPEC.md` first. Try the exercise yourself, with the clock running, before you read this.

This assignment has a different shape from 01 to 11. Nothing was broken, so there are no "fixes" here. There is what was built, the order it was built in, the one piece of logic that mattered, the tests, and what a take-home reviewer looks at.

## How to use this folder

1. Open `solutions/12-take-home` in Android Studio as the project root (not the repo root).
2. Run the unit tests: `./gradlew testDebugUnitTest`. All 21 tests pass (10 ViewModel, 11 rules) in under two seconds. They run in virtual time and take a few milliseconds.
3. Run the app. After 800 ms, seven shifts. Tap "Request swap" on Wed 23 Dec (`S-3`), type a name, Send: "Swap requested" at once, and it stays. Do the same on Fri 25 Dec (`S-5`): "Swap requested" at once, then 800 ms later the button comes back with "Already swapped by someone else". Turn on "Simulate offline" and Send on `S-3`: the button comes back at once with "No connection, try again". Tap Retry with the switch on: "No connection" and a Retry button.
4. To see a test catch its line being removed: in `RosterViewModel.send()`, move `updateRows { it.markRequested(id) }` from before `viewModelScope.launch` to after the API call returns. Five tests fail, starting with `send shows swap requested at once and keeps it when the service confirms` (the row is still `Editing(colleague=Sam)` before time advances) and `a second send while the swap is in flight makes no second call` (two calls instead of one). Put the line back.
5. On the exercise code the two test files do not compile, because the classes they test do not exist there. That is the shape of a take-home: the tests are the proof of the feature, not of a fix. The list under "The tests" says, for each test, which change makes it fail; every one of those changes was made once and the failure was seen.

## What was built, file by file

| File | What it holds |
|---|---|
| `RosterRules.kt` (new) | The state types (`SwapState`, `ShiftRow`, `RosterList`) and every change to them as pure functions: `toRosterList`, `toRow`, `startEditing`, `editColleague`, `markRequested`, `rollback`, `rollbackMessage`, `dayLabel`. 88 lines, no coroutine in it. |
| `RosterViewModel.kt` (new) | `UiState(list, simulateOffline)`. Constructor `(api: RosterApi, io: CoroutineDispatcher)`. `init { load() }`. One `loadJob`. `load()`, `onSimulateOffline()`, `startSwap()`, `onColleagueChanged()`, `send()`. A `factory(api)`. 102 lines. |
| `RosterScreen.kt` (new) | The switch, then `when` over the list state, then a `LazyColumn` of `ShiftCard`s. Each card draws its own `SwapState`. No decision in it. 105 lines. |
| `MainActivity.kt` | The placeholder replaced by `RosterScreen(viewModel)` with the factory. The `api` was already built here. |
| `RosterViewModelTest.kt` (new) | 10 tests with a `StandardTestDispatcher`, a `FakeRosterApi` that `delay`s and records calls. No sleeps. |
| `RosterRulesTest.kt` (new) | 11 tests over plain lists. |
| `NOTES.md` | The three questions answered. |

Unchanged: `Models.kt`, `RosterApi.kt`, `FakeRosterService.kt`, `SPEC.md`, `MainDispatcherRule.kt`, all Gradle files. In total `app/src/main` is 548 lines of Kotlin including comments; the 254 given lines plus 294 written ones.

## The order it was built in and why (this matters in a take-home)

A reviewer reads the commit list before the code. The order says what you thought was risky and what you thought was important. This solution was built in this order, and each step was a commit:

1. **0:00 to 0:20. Read, and decide the state on paper.** `SPEC.md`, then the four files. The fake says three things the spec does not: the offline failure is immediate, `S-5` is the `409` shift, a reload forgets swaps. The state decided on paper: one `UiState`; the list is `Loading`, `Failed(message)` or `Ready(rows)`; a row is the `Shift` plus one of `NotSwappable`, `Available`, `Editing(name)`, `Requested`, plus an optional message. Four row states, because the spec has four things a row can show.
2. **0:20 to 0:40. The state types and the load mapping, with tests.** `RosterRules.kt` with the types, `toRosterList`, `toRow` and `dayLabel`, and their four tests. No ViewModel yet. This is the cheapest way to find out the state shape is wrong, before anything depends on it.
3. **0:40 to 1:10. The ViewModel's `load()` and the two load tests.** Constructor with `api` and `io`, `init { load() }`, one `loadJob`, `onSimulateOffline`. The fake `RosterApi` in the test file. Tests: load success, load failure with Retry. At this point nothing is on screen, but the wiring is proven.
4. **1:10 to 1:30. The screen for the list.** `RosterScreen` with the switch, the three list states, the Retry button and cards without any swap controls. `MainActivity` wired. First run on a device: seven shifts after 800 ms, Retry works, the switch makes the load fail. A reviewer who stops reading here still finds a working, tested slice.
5. **1:30 to 2:10. The swap transitions, with tests, then the ViewModel's `send()`.** `startEditing`, `editColleague`, `markRequested`, `rollback`, `rollbackMessage` in the rules, with their seven tests. Then `startSwap`, `onColleagueChanged` and `send` in the ViewModel: each one is a call into the rules, and `send` is the only one with a coroutine.
6. **2:10 to 2:40. The swap tests, and the swap on screen.** The six swap tests in `RosterViewModelTest`, then the `Editing` and `Requested` branches in `ShiftCard`. Second run on a device: the three scenarios from "How to use this folder".
7. **2:40 to 2:55. Break each test once.** The list under "The tests".
8. **2:55 to 3:00. `NOTES.md`.**

Two things about this order. The screen came after the state and the tests at every step, because a screen is the slowest thing to check and the easiest thing to make look done. And the swap was split in two: the rules first, with tests that run in a millisecond, and the coroutine code second, when the rules were already known to be right.

## The optimistic update as a pure function

Spec item 3 is the whole difficulty of this take-home. "Shows the shift as Swap requested immediately, then confirms with the API, and on failure goes back with a message." Most of the ways to get this wrong come from putting the transition inside the coroutine that makes the call. This solution keeps it out.

```kotlin
fun List<ShiftRow>.markRequested(id: String): List<ShiftRow> = change(id) { row ->
    if (row.swap is SwapState.Editing) row.copy(swap = SwapState.Requested, message = null) else row
}

fun List<ShiftRow>.rollback(id: String, message: String): List<ShiftRow> = change(id) { row ->
    if (row.swap is SwapState.Requested) row.copy(swap = SwapState.Available, message = message) else row
}

fun SwapResult.rollbackMessage(): String? = when (this) {
    SwapResult.Requested -> null
    SwapResult.AlreadySwapped -> "Already swapped by someone else"
    SwapResult.NoConnection -> "No connection, try again"
    is SwapResult.ServerError -> "Swap failed, error $code"
}
```

Three functions from values to values. The ViewModel's `send()` is what is left when the logic is taken out:

```kotlin
fun send(id: String) {
    val row = rowsNow().firstOrNull { it.shift.id == id } ?: return
    val editing = row.swap as? SwapState.Editing ?: return
    val colleague = editing.colleague.trim()
    if (colleague.isEmpty()) return
    val offline = _state.value.simulateOffline

    updateRows { it.markRequested(id) }
    viewModelScope.launch {
        val result = withContext(io) { api.requestSwap(id, SwapRequest(colleague), offline) }
        val message = result.rollbackMessage() ?: return@launch
        updateRows { it.rollback(id, message) }
    }
}
```

Read it as four decisions:

1. **The optimistic write happens before `launch`.** It is a plain state update on the caller's thread. With a `StandardTestDispatcher` nothing has run yet when `send()` returns, and `state.value` already says `Requested`. That is the line the test `send shows swap requested at once` reads.
2. **The row's state is the guard.** `send()` returns unless the row is `Editing`. The first Send moved it to `Requested`, so the second Send finds `Requested` and returns. There is no `isSending` flag to keep in step with the state, and no lock. This is assignment 08's lesson (one `Job` instead of an `inFlight` flag) applied to a per-row interaction. It also means a confirmed row cannot be sent twice, which the spec implies and the service would answer with `409` anyway.
3. **`rollback` checks before it writes.** The answer can arrive after a Retry reloaded the list. The row is `Available` again, from the server. A `rollback` that wrote without looking would put the message under a row that was never requested in this list. The guard `row.swap is SwapState.Requested` makes a late answer harmless. The rules test `rollback leaves alone a row that is not waiting for an answer` pins that down with no ViewModel at all.
4. **The failure stays a value.** `SwapResult` comes in, a message or null comes out, `when` in between. No exception for a `409`, no `catch`. A `ServerError(code)` is not in the spec; it rolls back with "Swap failed, error {code}" rather than leaving the row stuck in "Swap requested" forever, which is what silent failure would look like here.

Why `markRequested` also has a guard (`is SwapState.Editing`): a transition that can produce an invalid state (a shift that cannot be swapped showing "Swap requested") is a footgun for the next person who calls it from somewhere else. One line closes it, and one rules test proves it.

Why the message is on the row and not in `UiState`: the spec puts the message under the shift that failed, and two rows can fail in a row. A single `error: String?` would show the second message under both.

## The tests

`FakeRosterApi` is the whole test double. Every call records what was asked (`loads` holds the offline flag per load; `swaps` holds shift id, colleague and flag per swap), reads its answer, `delay`s 800 ms of virtual time, and returns. Answers are read when the call starts, like a server that answers what was true when the request arrived; that is what lets `retry during a load drops the first answer` change the answer between two loads. With the offline flag on it answers `NoConnection`, like the real fake.

`RosterViewModelTest`, ten tests, and the change that makes each one fail (each change was made once):

| Test | What it checks | Fails when |
|---|---|---|
| `the week loads and shows a button only on swappable shifts` | `Loading` before, three rows after, `Available` only on `S-3` and `S-5`, one load with the flag off, `currentTime == 800` | `init { load() }` is deleted (every ViewModel test fails), or `toRow` ignores `swappable` |
| `a failed load shows a message, and Retry loads again` | `Failed("Service error 503")`, then `Loading` right after `load()`, then the rows; two loads | the `Loading` write at the top of `load()` is deleted |
| `retry during a load drops the first answer` | first load answers `503`, Retry at 100 ms answers the week; collected states never hold `Failed` | `loadJob?.cancel()` is deleted (the `Failed` state lands at 800 before the rows at 900) |
| `simulate offline reaches the load and shows no connection` | `Failed("No connection")`, `loads == [false, true]` | the flag is not passed to `api.shifts` |
| `send shows swap requested at once and keeps it when the service confirms` | `Editing("")` after the tap; `Requested` and no call yet right after `send()`; after `advanceUntilIdle()` one call `("S-3", "Sam", false)`, still `Requested`, `currentTime == 1600` | the optimistic write is moved after the call (the row reads `Editing(colleague=Sam)` before time advances) |
| `a 409 rolls the row back with the message` | `Requested` at once, then `Available` with "Already swapped by someone else"; `S-3` untouched | `rollbackMessage` returns null for `AlreadySwapped` (the row stays `Requested`) |
| `no connection rolls the row back with its own message` | switch on; `Requested` at once, then `Available` with "No connection, try again"; the call carried `offline = true` | `rollbackMessage` returns null for `NoConnection` |
| `a second send while the swap is in flight makes no second call` | two Sends, one call; a third Send after the confirmation, still one call, still `Requested` | the optimistic write is moved after the call (two calls) |
| `after a rollback the swap can be asked for again` | a rolled-back row can be opened, typed into (message cleared) and sent, and the second call carries `offline = false` | `startEditing` does not clear the message, or `rollback` leaves the row `Requested` |
| `send with a blank name makes no call and changes nothing` | `"   "` is not sent; the row stays `Editing("   ")` | the `isEmpty()` check is deleted (one call with `with = ""`) |

`RosterRulesTest`, eleven tests over three rows (Monday not swappable, Wednesday and Friday swappable), expected values typed by hand: the load mapping for `Loaded`, `ServerError` and `NoConnection`; `startEditing` opens an available row and no other; opening clears an old message; typing changes one row; `markRequested` moves an editing row and leaves the others; `markRequested` ignores a row whose field is not open (fails when its guard is removed); `rollback` puts a requested row back with the message; `rollback` ignores a row that is not waiting and an unknown id (fails when its guard is removed); the four `rollbackMessage` strings; `dayLabel`.

What is not tested, and why: `HttpRosterApi` (given as complete, same shape as the tested clients in 06 and 08), `RosterScreen` (no UI tests in this program), and `factory()` (two lines of library calls).

## What a reviewer looks at first

In this order, and usually in the first ten minutes:

1. **The commit list.** Does the order make sense? Did the list land before the swap? Did tests land with the code or in one lump at the end?
2. **`NOTES.md`.** Does it say what is missing? A note that names a gap costs nothing. A gap the reviewer finds in the code costs twice: once for the gap, once for not saying so.
3. **The tests.** Are the six from the spec there? Do they assert the state before the answer, or only after? Is there a `Thread.sleep`? Does the fake `delay` or block? Is any expected value computed with the same code it tests?
4. **`send()`**, or whatever the optimistic update is called. Is the transition before the call? What stops a second tap? What happens to an answer that arrives after a reload?
5. **The state type.** One `UiState`? A sealed list state, or a `loading: Boolean` next to an `error: String?` next to a list, where two can be true at once?
6. **Only then the screen.** Does it decide anything it should not? Does a row know about the other rows?

What a reviewer does not do: run the app first. A take-home that looks finished and has no tests reads as "not finished". One that stops at the list with two honest tests and a note reads as "knows what matters".

## What was left out on purpose

- **A Cancel for the inline field.** Not in the spec. Once "Request swap" is tapped, the field stays open until Send. Five lines (`cancelEditing` in the rules, a `TextButton`), and the first thing to add after asking whether a tap outside the row should close it instead. Named in `NOTES.md`.
- **A swap status from the server.** The fake does not remember a swap, so a Retry after a successful Send shows "Request swap" again. "Swap requested" is screen state only, lost on Retry and on process death. Fixing that needs a `status` on `Shift` from the service, which is not this app's decision.
- **Picking the week.** `THIS_WEEK` is a constant. The spec says this week; the fake knows one week.
- **A test for `HttpRosterApi`.** Given as complete. The thirty minutes went to the ViewModel tests.
- **A "pending" and a "confirmed" flavour of `Requested`.** The screen shows both the same ("Swap requested"), so one state is enough. A second state whose only reader is a test is not a state.
- **A `Cancel` of the swap job on reload.** `load()` cancels the previous load, not swaps in flight. A swap's late answer is made harmless by `rollback`'s guard instead. Cancelling it would also be defensible; this is the smaller change.

## Common mistakes in take-homes

1. **Gold-plating.** A week picker, pull to refresh, a snackbar, animations, a repository layer with a cache, Hilt. None of it is in the spec, all of it costs time, and every extra piece is one more place to find a bug. The reviewer asked for an optimistic update with two rollbacks and six tests. Build that.
2. **No tests, or tests at the end.** The spec lists six tests by name. Leaving them for the last twenty minutes means they do not exist, or they are `assertNotNull(viewModel.state.value)`. Write the two load tests when `load()` exists and the four swap tests when `send()` exists. The fake `RosterApi` is twenty lines; write it first.
3. **Not reading the fake.** The fake says `S-5` is the `409` shift, the offline failure is immediate, a reload forgets swaps, and every answer takes 800 ms. People who skip it test the `409` path on `S-3`, wonder why "Simulate offline" does not show a loading state, and file "the swap is lost on Retry" as a bug in their own code.
4. **Silent failure.** A `ServerError` that is not in the spec, or a `catch (e: Exception)` that writes nothing, leaves the row in "Swap requested" forever. The user believes the request went out. Every answer from the service must land somewhere the user can see, even the ones the spec forgot to mention.
5. **The optimistic update inside the coroutine.** `viewModelScope.launch { markRequested; call; rollback }` works in the app and fails the test "before time advances": with a `StandardTestDispatcher` the `markRequested` has not run yet when `send()` returns. On a device it also runs one frame late. Do the optimistic write before `launch`.
6. **An `isSending` flag next to the row state.** A flag and a state that describe the same fact drift apart: the flag stays true after an exception, or is per ViewModel when it should be per row. The row's `Requested` state already says a swap is in flight. Use it.
7. **A rollback that does not look.** `rows.map { if (it.id == id) it.copy(swap = Available, message = msg) else it }` with no check for `Requested`. Correct until a Retry happens during a swap. Then a late `409` writes "Already swapped by someone else" under a freshly loaded, available row.
8. **One `error: String?` in `UiState` for swap failures.** Two rows fail, both show the second message. The spec puts the message on the shift. Put it on the row.
9. **`loading: Boolean` plus `error: String?` plus `rows: List<...>`.** Three fields, eight combinations, three of them meaningful. A sealed `RosterList` has three states and no impossible ones.
10. **A fake that blocks.** `Thread.sleep(800)` in the test fake makes the suite take real seconds, makes the "before the answer" assertion a race, and cannot be cancelled by the scheduler. The fake must `delay`.
11. **A dishonest `NOTES.md`.** "Everything works" when the switch is not wired, or no mention of the Cancel button that is missing. Reviewers compare the notes with the code. The notes that help you are the ones that name the gaps first.
12. **Not stopping at three hours.** A reviewer who sees a six-hour take-home with a three-hour timebox learns something too, and it is not about Kotlin.

## What the rubric would say

| Dimension | Score | Why |
|---|---|---|
| Correctness | 5 | Every spec item holds and has a test: the list with its three states and Retry, the inline field, the optimistic update, both rollbacks with the exact messages, the switch on both calls, no duplicate send; the one gap (no Cancel) is named in the notes, not found in the code. |
| Architecture and boundaries | 5 | The ViewModel talks to the `RosterApi` interface and an injected dispatcher; one `UiState` with a sealed `RosterList` and one `ShiftRow` type; `markRequested`, `rollback` and `rollbackMessage` are pure functions in their own file with their own tests; the screen decides nothing. |
| Code quality and idiom | 5 | One `loadJob`, cancelled on Retry; the row's state is the guard, no flag; `when` over sealed results, no exception for a `409`; the optimistic write before `launch`; a rollback that checks before it writes; names say what things are. |
| Tests | 5 | The six from the spec plus four, in virtual time, with a `delay`-based fake that records calls and reads answers at call start; `state.value` read before and after `advanceUntilIdle()`; a collected state list for "never landed"; eleven rules tests with hand-typed expected values; each test was broken once and the failures are written down. |
| Communication | 5 | `NOTES.md` says the list came first and why, names the two functions and the guard in `rollback`, lists what is missing in order of importance, and asks the product question that decides the next step; the commit order matches the build order. |

Total 25 of 25.
