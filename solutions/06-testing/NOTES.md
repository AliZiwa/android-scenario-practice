# Notes: assignment 06 (model answers)

These are the answers the review expected. Each one is short on purpose.

## 1. Which dependencies did you inject into the ViewModel, and why those?

Four constructor parameters, each one replacing something the old code reached for on its own:

- `api: TrackingApi`. The old code built an `OkHttpClient` with `FakeCarrier` inside the ViewModel. Now the test points the api at MockWebServer and decides every answer. No default: the app has exactly one place that knows about the carrier (`MainActivity`).
- `io: CoroutineDispatcher`, default `Dispatchers.IO`. The old `withContext(Dispatchers.IO)` put the HTTP call on a real thread pool. Now the test passes its test dispatcher, so the call runs on the test thread in order.
- `clock: Clock`, default `Clock.systemUTC()`. The old `System.currentTimeMillis()` could not be moved. Now `TestClock.advance` moves it.
- `refreshTicks: Flow<Unit>`, default a flow that emits every 30 seconds. The old `while (true) { delay(30_000) }` could not be driven. Now `ticks.emit(Unit)` is one refresh.

In a bigger app I would still inject all four, but the dispatcher and clock would usually come from a DI graph instead of a default parameter.

## 2. There are two kinds of time in this app. How did you control each one in tests?

Coroutine time is what `delay` waits on. It is controlled by the test scheduler: `StandardTestDispatcher` as `Dispatchers.Main` and as the IO dispatcher, and `advanceUntilIdle()` to run what is queued. In this solution the 30-second `delay` never runs in a test at all, because the ticker is injected; the test emits a tick instead.

Wall-clock time is what "3 minutes ago" is measured against. It is controlled by `TestClock`, a `java.time.Clock` with an `advance(Duration)` method. The ViewModel calls `clock.instant()`, so the test can say "three minutes passed" between two fetches without waiting.

`Thread.sleep` controls neither. It stops the test thread and hopes the other threads finish first. That is why the old suite took four seconds and failed on a slow machine.

## 3. How do you know a test is worth having?

I break the behaviour, run the test, see it fail, and restore the behaviour. Examples from this suite:

- Delete `refreshJob?.cancel()`: `tracking again replaces the refresh loop` fails with 4 requests instead of 3 and a request for `PT-1001` after the tick.
- Change `minutes == 1L -> "1 minute ago"` to the plural: `one minute is singular` fails.
- Pass `clock.instant()` instead of `now` into `ageText` in `fail`: nothing fails. That told me the two were the same value there, so there was nothing to test.

The old `shows nothing before tracking` asserted the default `UiState`. It passes with the whole ViewModel deleted and replaced by `MutableStateFlow(UiState())`. It is gone. `shows just now after an update` recomputed the expected text with the same formula as the code, bug included. It is replaced by `AgeTextTest`, which writes the expected strings by hand.

## Not finished

Nothing missing. One thing left out on purpose: no test for `everyThirtySeconds()` itself. It is three lines of library calls; a test would need virtual time and would test `delay`, not our code.
