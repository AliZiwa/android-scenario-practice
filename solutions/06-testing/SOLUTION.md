# Assignment 06 solution: ParcelTrack

This folder is the exercise in `../../interview-prep-06-testing` with the three fixes done, the tests rewritten, and `NOTES.md` answered. Read the exercise README first. Try the exercise yourself before you read this.

## How to use this folder

1. Open `solutions/06-testing` in Android Studio as the project root (not the repo root).
2. Run the unit tests: `./gradlew testDebugUnitTest`. All 17 tests pass (11 ViewModel, 6 age text) in under two seconds. The old suite took about four.
3. Run the app. Track `PT-1001`, wait 30 seconds, watch the status move. Change to `PT-0000`, track, and see "Carrier error 503. Showing status from just now."
4. To see a test catch its fix being removed: in `TrackingViewModel.track()`, delete the line `refreshJob?.cancel()` and run the tests. `tracking again replaces the refresh loop` fails. Put the line back.

## What changed, file by file

| File | Change |
|---|---|
| `TrackingViewModel.kt` | Constructor takes `api`, `clock`, `io`, `refreshTicks`. One `refreshJob`. `updatedAt` is an `Instant`. Age text comes from `ageText`. A `factory` for `MainActivity`. |
| `AgeText.kt` (new) | `ageText(updatedAt, now)`, a pure function with the five text rules. |
| `MainActivity.kt` | Builds the real `TrackingApi` with `FakeCarrier` and passes it in. The only place that knows about the carrier. |
| `TrackingViewModelTest.kt` | Replaced. 11 tests against MockWebServer, a `StandardTestDispatcher`, a `TestClock` and a `MutableSharedFlow` ticker. No sleeps. |
| `AgeTextTest.kt` (new) | 6 tests, one base instant, one assert per boundary. |
| `TestClock.kt` (new) | A `java.time.Clock` with `advance(Duration)`. |
| `NOTES.md` | The three questions answered. |

Unchanged: `Models.kt`, `TrackingApi.kt`, `TrackingScreen.kt`, `FakeCarrier.kt`, `MainDispatcherRule.kt`, all Gradle files.

## Fix 1: dependencies through the constructor

### The problem

```kotlin
class TrackingViewModel : ViewModel() {
    private val api = TrackingApi(
        baseUrl = "https://carrier.example/".toHttpUrl(),
        http = OkHttpClient.Builder().addInterceptor(FakeCarrier()).build(),
    )
    ...
    val result = withContext(Dispatchers.IO) { api.fetch(number) }
```

The ViewModel chooses its own carrier and its own thread. A test gets what the ViewModel chose. The only way to wait for the fake's 300 ms was `Thread.sleep(800)`, which is slow when it works and wrong when the machine is busy.

### The fix

```kotlin
class TrackingViewModel(
    private val api: TrackingApi,
    private val clock: Clock = Clock.systemUTC(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val refreshTicks: Flow<Unit> = everyThirtySeconds(),
) : ViewModel()
```

Each parameter has the real thing as its default, except `api`, which has no sensible default: the app should have one place that knows the carrier's address, and that place is `MainActivity`. A `viewModelFactory` passes it in.

In the test, one helper builds the ViewModel the same way every time:

```kotlin
private fun viewModel() = TrackingViewModel(
    api = TrackingApi(baseUrl = server.url("/"), http = OkHttpClient.Builder().retryOnConnectionFailure(false).build()),
    clock = clock,
    io = mainDispatcher.dispatcher,
    refreshTicks = ticks,
)
```

`retryOnConnectionFailure(false)` matters for the "no connection" test: with retries on, OkHttp would send a second request to a MockWebServer that has nothing left to answer, and the test would wait for a 10-second read timeout.

### Which test dispatcher

The exercise's `MainDispatcherRule` defaults to `UnconfinedTestDispatcher`, which runs a coroutine right away until its first suspension. This solution passes `StandardTestDispatcher()` to the rule instead. Nothing runs until the test calls `advanceUntilIdle()`. Two reasons:

1. You can see the "loading" state. The test `loading is true while the request runs and false after` collects every `UiState` into a list and asserts `[false, true, false]`. With an unconfined main dispatcher the collector is resumed late and sees only the last value, because `StateFlow` keeps only the latest value for a collector that is not running.
2. The order of events is explicit in the test. `track()` then `advanceUntilIdle()` reads as "tap, then let it finish".

The same dispatcher is the ViewModel's `io`, so `withContext(io)` does not switch threads and the blocking `api.fetch` runs on the test thread, in order.

### The tests

The five status tests (`tracking a parcel shows its status`, `loading is true while...`, `an unknown number...`, `a carrier error before any success...`, `no connection...`) replace the three old ones. `server.takeRequest().path` checks what was asked for, not only what came back.

## Fix 2: a pure function for the age text, and a `Clock`

### The problem

```kotlin
private fun ageText(): String {
    val minutes = (System.currentTimeMillis() - lastUpdatedMillis) / 60_000
    return if (minutes == 0L) "just now" else "$minutes minutes ago"
}
```

Three faults. It reads the real clock, so a test for "1 minute ago" needs a real minute. It says "1 minutes ago". It never says "hours". The old test `shows just now after an update` copied the formula, bug for bug, so it could not notice.

### The fix

`AgeText.kt`:

```kotlin
fun ageText(updatedAt: Instant, now: Instant): String {
    val minutes = Duration.between(updatedAt, now).toMinutes().coerceAtLeast(0)
    val hours = minutes / 60
    return when {
        minutes < 1 -> "just now"
        minutes == 1L -> "1 minute ago"
        minutes < 60 -> "$minutes minutes ago"
        hours == 1L -> "1 hour ago"
        else -> "$hours hours ago"
    }
}
```

Both instants are parameters. The function has no idea what time it is. `coerceAtLeast(0)` handles a clock that went backwards (it happens on real devices after a time sync) by saying "just now" instead of a negative number.

The ViewModel keeps `updatedAt: Instant?` and calls `clock.instant()` when it needs now. On a failed refresh:

```kotlin
private fun fail(message: String) {
    val since = updatedAt
    val note = if (since == null) "" else " Showing status from ${ageText(since, clock.instant())}."
    _state.update { it.copy(loading = false, error = message + note) }
}
```

### The tests

`AgeTextTest` has one base instant and a helper `after(Duration)`. Each test checks the two edges of one rule: 0 and 59 seconds, 60 and 119 seconds, 120 seconds and 59 minutes, 60 and 119 minutes, 120 minutes and 27 hours, and the backwards clock. The expected strings are typed by hand. They are never computed.

`TestClock` is a `java.time.Clock` subclass with `advance(Duration)`. `Clock.fixed` would be enough for "just now"; the mutable one lets `a failed refresh keeps the parcel and says how old it is` move three minutes between the fetch and the failed refresh.

## Fix 3: one refresh loop, driven by an injected ticker

### The problem

```kotlin
fun track() {
    val number = _state.value.number
    viewModelScope.launch {
        load(number)
        while (true) {
            delay(REFRESH_EVERY_MS)
            load(number)
        }
    }
}
```

Every tap launches another loop. Nothing cancels the old one. After two taps there are two loops, and the old one still holds the old `number`. The screen flips between two parcels every 30 seconds.

There is a second, testing problem: `delay` inside `viewModelScope` on a test dispatcher is a task on the test scheduler that re-arms itself forever. `advanceUntilIdle()` runs tasks until there are none, so it never returns. (`runTest`'s own documentation describes this for infinite loops.)

### The fix

```kotlin
private var refreshJob: Job? = null

fun track() {
    val number = _state.value.number
    refreshJob?.cancel()
    refreshJob = viewModelScope.launch {
        load(number)
        refreshTicks.collect { load(number) }
    }
}
```

One job. Cancelling it ends the old `collect`. The loop no longer contains a `delay`; it waits on `refreshTicks`, a `Flow<Unit>`. In the app, `everyThirtySeconds()` is a flow that delays 30 seconds and emits, forever. In the test, `refreshTicks` is a `MutableSharedFlow<Unit>()`, and `ticks.emit(Unit)` is one refresh, exactly when the test says.

Why the ticker and not `advanceTimeBy(30_000)`: `advanceTimeBy` would work for one tick, but the loop would still be an infinite scheduled task in `viewModelScope`, `advanceUntilIdle()` could never be used anywhere in the suite, and `runTest` would have to be convinced the loop is background work. Injecting the ticker moves the question of "when" out of the ViewModel entirely, which is the same move as injecting the clock.

Note what `track()` captures: `number` is read once, when you tap. A later edit of the text field does not change what the loop refreshes until you tap again. The test `editing the number without tapping track does not change what is refreshed` pins that down, because the other reading ("refresh whatever is in the field") is a plausible bug to introduce while fixing this.

### The tests

- `a tick refreshes the tracked number`: track, one tick, two requests, new status on screen.
- `tracking again replaces the refresh loop, so a tick makes one request for the new number`: track `PT-1001`, track `PT-1002`, one tick, exactly three requests, paths `PT-1001`, `PT-1002`, `PT-1002`. Without `refreshJob?.cancel()` this sees four requests, one of them for `PT-1001`.
- `a tick before any track makes no request`: no collector yet, so `emit` has no one to deliver to.
- `editing the number without tapping track does not change what is refreshed`.

## Common mistakes the review would have marked

1. Keeping `Thread.sleep` and lowering the number. Faster, still a race.
2. Injecting the api but keeping `Dispatchers.IO`. The HTTP call still runs on another thread and the test still has to wait for it.
3. Injecting the clock but computing the text in the ViewModel. The boundary tests then need a ViewModel, a server and a dispatcher to test a string.
4. Testing `ageText` with expected values computed by the same arithmetic. The test agrees with the code by construction.
5. Fixing the duplicate loop but keeping `while (true) { delay(...) }`. The first `advanceUntilIdle()` in the suite hangs.
6. Reading `_state.value.number` inside the loop. The refresh then follows what is typed, not what was tracked. Pick one reading and test it.
7. Keeping `shows nothing before tracking`. A test that passes with the code deleted is not a test.
8. Not breaking each fix once. The rubric asks for it, and it is the only way to know the test is real.

## What the rubric would say

| Dimension | Score | Why |
|---|---|---|
| Correctness | 5 | Every line of the behaviour contract has a test that fails without it; the suite runs in under two seconds. |
| Architecture and boundaries | 5 | Four injected dependencies with defaults; `MainActivity` is the only place that knows the carrier; `ageText` is pure. |
| Code quality and idiom | 5 | One `Job`, cancelled on re-track; `Flow<Unit>` ticker; `Instant` and `Duration`, not millis; `when` over a sealed result. |
| Tests | 5 | MockWebServer for HTTP, `StandardTestDispatcher` for coroutine time, `TestClock` for wall time, `MutableSharedFlow` for the ticker; each test was broken once. |
| Communication | 5 | `NOTES.md` names each injected dependency and the two kinds of time, and matches the code. |

Total 25 of 25.
