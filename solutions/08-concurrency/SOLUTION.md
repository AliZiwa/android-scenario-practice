# Assignment 08 solution: MorningBoard

This folder is the exercise in `../../interview-prep-08-concurrency` with the three fixes done, the tests written, and `NOTES.md` answered. Read the exercise README first. Try the exercise yourself before you read this.

## How to use this folder

1. Open `solutions/08-concurrency` in Android Studio as the project root (not the repo root).
2. Run the unit tests: `./gradlew testDebugUnitTest`. All 19 tests pass (8 ViewModel, 6 rules, 5 API) in under two seconds. The ViewModel tests run in virtual time and take a few milliseconds.
3. Run the app. All three sections appear after 0.6 s, not 1.8 s. Turn on "Simulate weather outage" and tap Refresh: the weather card says "Service error 503" and the technician and the jobs stay. Tap Refresh three times fast: one load, one set of answers.
4. To see a test catch its fix being removed: in `BoardViewModel.refresh()`, delete the line `loadJob?.cancel()` and run the tests. `a refresh during a load cancels the load, and only the new answers land` fails with six finished calls instead of three, and `two taps on refresh give one set of answers` fails with nine. Put the line back.
5. On the exercise code, `BoardViewModelTest.kt` does not compile: `Section` does not exist there. If you delete every assertion that mentions `Section`, the rest fail like this: the timing test sees `started == [profile]` after `runCurrent()` and `currentTime == 1800` at the end; the refresh-during-load test sees three started calls, not six, because the second tap was dropped by the flag; the two-taps test sees `currentTime == 3600`; the clearing test sees all three calls finish. `HttpBoardApiTest` and the three `jobsHeadline` tests pass on both; they are not fix tests.

## What changed, file by file

| File | Change |
|---|---|
| `BoardViewModel.kt` | `UiState` is three `Section` fields plus the switch; `loading` and `error` are gone. One `loadJob` in `viewModelScope`, cancelled on every `refresh()`. `load()` opens a `coroutineScope` with one `launch` per section; each child runs its call on `io` and writes its own section. `inFlight`, `GlobalScope`, `BoardException` and `orThrow()` are deleted. |
| `BoardRules.kt` | New `sealed interface Section<T>` (`Loading`, `Ready`, `Failed`) and `ApiResult<T>.toSection()`, both pure. `jobsHeadline` unchanged. |
| `BoardScreen.kt` | A `SectionBody` composable draws one `Section`: "Loading...", the message in the error colour, or the content. The global "Loading..." and error lines are gone. |
| `BoardViewModelTest.kt` (new) | 8 tests with a `StandardTestDispatcher`, a `FakeBoardApi` that `delay`s and records calls, a collected state list, and a `ViewModelStore`. No sleeps. |
| `BoardRulesTest.kt` | 3 tests added for `toSection`. The 3 `jobsHeadline` tests unchanged. |
| `NOTES.md` | The three questions answered. |

Unchanged: `Models.kt`, `BoardApi.kt`, `FakeBoardService.kt`, `MainActivity.kt`, `HttpBoardApiTest.kt`, `MainDispatcherRule.kt`, all Gradle files.

## Fix 1: the three calls start together

### The problem

```kotlin
val (profile, jobs, weather) = withContext(io) {
    val profile = api.profile().orThrow()
    val jobs = api.jobsToday().orThrow()
    val weather = api.weather(simulate).orThrow()
    Triple(profile, jobs, weather)
}
```

One coroutine, three calls, each one waits for the one before it. Nothing in the second call needs the first call's answer. With a 600 ms service the board takes 1.8 s. With a real network and a slow weather provider it takes "the sum of three slow things", every morning.

### The fix

The first move most people make, and the one the README names, is `async`:

```kotlin
coroutineScope {
    val profile = async(io) { api.profile() }
    val jobs = async(io) { api.jobsToday() }
    val weather = async(io) { api.weather(simulate) }
    // ... await() all three, write the state once
}
```

The three `async` blocks are children of the `coroutineScope`. They start together, the scope returns when all three are done, and the load now takes as long as the slowest call: 600 ms. That is fix 1, and the timing test passes with it.

This solution ends with `launch` instead of `async`, because of fix 2: each section has its own place in the state, so there is no need to await the three values together. `async` is for when you need the values to build one thing; `launch` is for when each result has its own home. The final code is in fix 2 below. Both shapes pass the fix 1 tests.

Why `coroutineScope` and not `viewModelScope.launch` three times: three loose launches have no common parent, so "the load is done" has no meaning, and cancelling "the load" means keeping three jobs by hand. `coroutineScope` makes the three children one unit: one thing to wait for, one thing to cancel.

Why `withContext(io)` inside the child and a `suspend` interface outside: `HttpBoardApi` blocks (OkHttp's `execute`), so the call must run on a background dispatcher. The interface is `suspend` so that the test fake can `delay` in virtual time instead of blocking; a blocking fake cannot be held open and cancelled by a test scheduler. In a production app you would make `HttpBoardApi` main-safe itself (the `withContext` inside it) and drop the dispatcher from the ViewModel; here the dispatcher stays in the ViewModel so the tests can own it, as in assignments 06 and 07.

### The tests

- `the three calls start together and the load takes 600 ms, not 1800`: after `runCurrent()` the fake has `started == [profile, jobs, weather]` and `finished == []`; after `advanceUntilIdle()` all three finished and `currentTime == 600L`. On the sequential code `started` is `[profile]` at that point and the end time is 1800.
- `the three sections show the service's answers`: the three `Ready` values after the load.

`FakeBoardApi` is the whole test double for this file. `answer(name, result)` records `started`, `delay`s, records `finished`, returns. A call cancelled during its delay is in `started` and never in `finished`. That one list is how every cancellation test in the file reads what happened.

## Fix 2: a state per section, and no exception for a 503

### The problem

```kotlin
fun <T> ApiResult<T>.orThrow(): T = when (this) {
    is ApiResult.Ok -> value
    is ApiResult.ServerError -> throw BoardException("Service error $code")
    ApiResult.NoConnection -> throw BoardException("No connection")
}
...
} catch (e: BoardException) {
    _state.update { it.copy(loading = false, profile = null, jobs = emptyList(), weather = null, error = e.message) }
}
```

`HttpBoardApi` already says "the weather service answered 503" as a value. `orThrow()` turns that value into an exception, the exception leaves `load()` with no memory of which call failed, and the catch has only one thing it can do: clear everything and show one message. The technician and the jobs, fetched a second earlier, are gone.

After fix 1 the same `throw` does more damage. A child of `coroutineScope` that throws cancels its parent, and the parent cancels the other children. If the weather call fails after 50 ms, the profile and jobs calls are cancelled at 50 ms, mid-flight. The mutation run for this solution shows it: with `async` plus `orThrow()`, the test `a call that fails fast does not cancel the two still running` fails at 100 ms with the profile section already `Failed("No connection")`, although the profile call never failed.

### The fix

In `BoardRules.kt`:

```kotlin
sealed interface Section<out T> {
    data object Loading : Section<Nothing>
    data class Ready<T>(val value: T) : Section<T>
    data class Failed(val message: String) : Section<Nothing>
}

fun <T> ApiResult<T>.toSection(): Section<T> = when (this) {
    is ApiResult.Ok -> Section.Ready(value)
    is ApiResult.ServerError -> Section.Failed("Service error $code")
    ApiResult.NoConnection -> Section.Failed("No connection")
}
```

In the ViewModel:

```kotlin
data class UiState(
    val profile: Section<Profile> = Section.Loading,
    val jobs: Section<List<Job>> = Section.Loading,
    val weather: Section<Weather> = Section.Loading,
    val simulateWeatherDown: Boolean = false,
)

private suspend fun load(simulate: Boolean) {
    _state.update { it.copy(profile = Section.Loading, jobs = Section.Loading, weather = Section.Loading) }
    coroutineScope {
        launch {
            val result = withContext(io) { api.profile() }
            _state.update { it.copy(profile = result.toSection()) }
        }
        launch {
            val result = withContext(io) { api.jobsToday() }
            _state.update { it.copy(jobs = result.toSection()) }
        }
        launch {
            val result = withContext(io) { api.weather(simulate) }
            _state.update { it.copy(weather = result.toSection()) }
        }
    }
}
```

Read it as three decisions:

1. The failure stays a value from the HTTP layer to the screen. `ApiResult` in, `Section` out, `when` in between. No `throw`, no `catch`, no `BoardException`.
2. Each child writes one field. A `copy` of one field cannot touch the other two, so "a failed section does not touch the others" is true by construction, not by discipline.
3. Each section lands when its own call returns. With three equal latencies that is invisible; with a slow weather provider the technician and the jobs show up first and the weather card says "Loading..." on its own.

Why not `supervisorScope`: it changes the third rule of structured concurrency (a failing child cancels its siblings) into "a failing child fails alone". That is the right tool when children can really throw: a parser you do not control, a library that throws on timeout. Each child then still needs its own `try` to turn the throw into state, or the exception goes to the uncaught handler and crashes the app. Here no child throws, so `supervisorScope` would be a word in the code with nothing to do. If the reviewer asks "what if `api.profile()` throws anyway?", the honest answer is: that would be a bug in `HttpBoardApi`, which already catches `IOException` and the serialization exceptions; a bug should crash loudly in development, not become a "Service error" card.

In `BoardScreen.kt`, one composable draws any section:

```kotlin
@Composable
private fun <T> SectionBody(section: Section<T>, ready: @Composable (T) -> Unit) {
    when (section) {
        Section.Loading -> Text("Loading...", style = MaterialTheme.typography.bodySmall)
        is Section.Failed -> Text(section.message, color = MaterialTheme.colorScheme.error)
        is Section.Ready -> ready(section.value)
    }
}
```

### The tests

- `a weather outage fails the weather section and leaves the profile and the jobs on screen`: the switch on, a refresh, `weather == Failed("Service error 503")`, profile and jobs `Ready`, and the fake saw `outageFlags == [false, true]`, so the switch really reached the API.
- `a call that fails fast does not cancel the two still running`: the fake's weather call takes 50 ms and answers `NoConnection`. At `advanceTimeBy(100)`: `finished == [weather]`, weather `Failed("No connection")`, profile and jobs still `Loading`. After `advanceUntilIdle()`: `finished == [weather, profile, jobs]`, both `Ready`, `currentTime == 600L`.
- `a refresh after an outage loads the weather again`: `Failed`, then `Loading` on the next refresh, then `Ready`.
- In `BoardRulesTest`: the three `toSection` cases, expected values typed by hand.

## Fix 3: one job, owned by the ViewModel

### The problem

```kotlin
private var inFlight = false

@OptIn(DelicateCoroutinesApi::class)
fun refresh() {
    GlobalScope.launch(io) {
        if (inFlight) return@launch
        inFlight = true
        load()
        inFlight = false
    }
}
```

Three faults in six lines.

1. `GlobalScope` has no parent. Nothing cancels the load when the ViewModel is cleared; it runs to the end and writes into a state no screen reads. The `@OptIn(DelicateCoroutinesApi::class)` is the library telling you so.
2. `inFlight` is a plain `var` read and written from inside the coroutine, on whichever IO thread picks it up. Two taps close together launch two coroutines, and both can read `false` before either writes `true`. It is not `@Volatile`, so one thread may not even see the other's write. A flag is not a lock.
3. When the flag does work, the behaviour is "drop the tap silently". The user taps Refresh during a load, nothing happens, and nothing says why.

### The fix

```kotlin
private var loadJob: kotlinx.coroutines.Job? = null

fun refresh() {
    val simulate = _state.value.simulateWeatherDown
    loadJob?.cancel()
    loadJob = viewModelScope.launch { load(simulate) }
}
```

One job. `viewModelScope` is its parent, so clearing the ViewModel cancels it, and the three section children under `coroutineScope` go with it. `cancel()` before `launch` means a tap always does the same thing: drop whatever is in flight, start again. No flag, no race, no silent drop. The cancelled children stop at their next suspension point (the fake's `delay`, or the end of `withContext` for the blocking `HttpBoardApi`, whose `Thread.sleep` cannot be interrupted), and their `_state.update` never runs.

`simulate` is read in `refresh()`, not inside `load()`, so a load carries the switch position at the moment of the tap. Flipping the switch during a load does not change what the running load asked for.

The type is written out as `kotlinx.coroutines.Job?` because this package has its own `Job` (a technician's job). An `import kotlinx.coroutines.Job` would shadow it, and `Section<List<Job>>` would silently become a list of coroutine jobs. That is a real mistake this solution made once and the compiler caught.

Why "replace" and not "ignore while loading": both are defensible products. Replace is simpler to get right (no flag, no state to keep in step), it is what the user expects from a Refresh button, and it is what the brief asked for. If the product wanted "ignore", the state is the flag: disable the button while any section is `Loading`, and still keep one `Job`.

### The tests

- `a refresh during a load cancels the load, and only the new answers land`: the first load starts at 0; at 100 the fake's profile answer is changed to "Van 9" and `refresh()` is called; after `advanceUntilIdle()`: `started.size == 6`, `finished == [profile, jobs, weather]` (the second load only), the profile section is `Ready(Van 9)`, no collected state ever held `Ready(Van 7)`, and `currentTime == 700L` (100 plus 600; the cancelled delays are removed from the scheduler, so the clock never reaches the first load's 600).
- `two taps on refresh give one set of answers`: after the first load, `refresh(); runCurrent(); refresh()`. The first tap's three calls started and were cancelled, the second tap's three finished: `started.size == 9`, `finished.size == 6`, `currentTime == 1200L`.
- `clearing the ViewModel cancels the load`: the ViewModel is created with `ViewModelProvider(ViewModelStore(), factory)`, the load runs for 100 ms, `store.clear()`, `advanceUntilIdle()`: nothing finished, the profile is still `Loading`. A test cannot see which scope a coroutine was launched in; it can check the one thing `viewModelScope` is for. With `GlobalScope` in place of `viewModelScope` this is the only test that fails, and it fails with all three calls finished.

What each mutation of this fix breaks, measured: delete `loadJob?.cancel()` and the first two tests fail (six and nine finished calls). Put `GlobalScope.launch(io)` back in place of `viewModelScope.launch` and only the clearing test fails. Make `load()` sequential again and five tests fail, starting with the timing test.

## Common mistakes the review would have marked

1. `async` inside `viewModelScope.launch` without a `coroutineScope`, or three separate `viewModelScope.launch` calls. The calls run in parallel, but "the load" is no longer one thing to cancel, and fix 3 becomes three jobs by hand.
2. `async` with `await()` on all three and `try` around the awaits, keeping `orThrow()`. The timing test passes, and the first 503 cancels the other two calls mid-flight. The mutation run shows the profile section marked `Failed` at 100 ms for a weather failure.
3. `supervisorScope` to stop the cancellation, with the `throw` kept. It works, and it is more code than the fix: a scope, a throw, and a `try` in every child, where a `when` would do. The review asks "what throws here, and why?".
4. `catch (e: Exception)` or `catch (e: IllegalStateException)` around the load. `CancellationException` is an `IllegalStateException`, so the catch swallows the cancellation from fix 3 and writes a "Job was cancelled" error into the state of a load that was supposed to disappear. The mutation run shows exactly that message in the profile section.
5. Keeping one `loading: Boolean` and one `error: String?` in `UiState` next to the three sections. Two sources of truth for the same fact; they drift.
6. Writing all three sections in one `update` after awaiting all three. Correct, but the technician waits for the weather provider. The per-section write is one line more and the screen fills as answers arrive.
7. Fixing `GlobalScope` but keeping `inFlight`. There is now a `Job` and a flag that describe the same thing, and the flag still has no lock. Delete the flag; the `Job` is the state.
8. Reading the switch inside `load()` instead of in `refresh()`. The load then asks for whatever the switch says at the moment the weather child runs, not what it said when the user tapped. Pick one and test it.
9. Testing the "clear" behaviour by calling `onCleared()` directly from a subclass, or by cancelling `viewModelScope` from the test. Both test the test. `ViewModelStore.clear()` is what the framework does.
10. A fake that blocks with `Thread.sleep`. The test scheduler cannot cancel it, `currentTime` stays at 0, and the suite takes real seconds. The fake must `delay`.
11. Not breaking each fix once. The rubric asks for it, and the counts above (six instead of three, nine instead of six, 1800 instead of 600) are what you should see.

## What the rubric would say

| Dimension | Score | Why |
|---|---|---|
| Correctness | 5 | Every line of the behaviour contract has a test that fails without it; the load takes 600 ms, a failed section leaves the others alone, a second tap replaces the load, clearing stops it. |
| Architecture and boundaries | 5 | The ViewModel talks to `BoardApi` and an injected dispatcher; every coroutine is a child of `viewModelScope`; failure is a value from the HTTP layer to the composable; `toSection` and `jobsHeadline` are pure. |
| Code quality and idiom | 5 | `coroutineScope` with one child per section; one `Job`, cancelled on refresh; no `GlobalScope`, no flag, no exception for a 503, no `supervisorScope` where nothing throws. |
| Tests | 5 | A `delay`-based fake that records started and finished calls; `currentTime` for parallelism; a collected state list for "never landed"; `ViewModelStore.clear()` for the scope; each test was broken once and the failures are written down. |
| Communication | 5 | `NOTES.md` gives the three rules of structured concurrency in this ViewModel, names the lines that broke them, says why a 503 is a value, and answers the fixed-order question with the sequential shape and its timing. |

Total 25 of 25.
