# Assignment 06: Testing

**Area:** Testing · **Timebox:** 3 hours · **Branch:** `06-testing` · **Solution:** [`solutions/06-testing`](../solutions/06-testing), read it only after you tried

## Start here

This section is the whole assignment. Read it in five minutes. The "Full brief" section below is the detailed reference for when you work on one specific point.

### What the app is

ParcelTrack is a one-screen app. You type a parcel tracking number and tap "Track". The app asks the carrier for the status and shows it, with "Updated just now" under it. After the first successful answer, the app asks the carrier again every 30 seconds and updates the screen.

There is no real carrier. A fake one lives inside the app (`FakeCarrier.kt`) and pretends to be the service. You do not change the fake.

The code is small on purpose. There are 6 Kotlin files in `app/src/main`, under 300 lines in total including comments. Read them all before you start, in this order: `Models.kt`, `TrackingApi.kt`, `TrackingViewModel.kt`, `TrackingScreen.kt`, `FakeCarrier.kt`, `MainActivity.kt`. Then read the one test file, `TrackingViewModelTest.kt`.

### How the fake carrier behaves

Type one of these numbers and tap Track. These are test scenarios, not tasks.

| Tracking number | What the fake carrier does |
|---|---|
| `PT-1001` (or any `PT-` plus four digits) | Found. The status moves one step forward on every request: Label created, In transit, Out for delivery, Delivered. Watch it change every 30 seconds. |
| `PT-0000` | Always `503 Service Unavailable`. Track `PT-1001` first, then change to `PT-0000` and track again to see a failed refresh. |
| anything else | `404 Not Found`. |

Every answer takes 300 ms to arrive.

### What is wrong

The app works. The tests are the problem. Run `TrackingViewModelTest`: it passes, and it takes about four seconds. Then read it. Fix these three problems, in this order:

1. **The ViewModel hides its dependencies, so the tests cannot control anything.** `TrackingViewModel` has no constructor parameters. It builds its own `OkHttpClient` with `FakeCarrier` inside, and it calls `withContext(Dispatchers.IO)` directly. The tests therefore talk to the fake through a real thread pool and wait with `Thread.sleep(800)`. On a slow machine they fail; on every machine they are slow. Fix: give the ViewModel constructor parameters for `TrackingApi`, the IO dispatcher, a `java.time.Clock`, and the refresh ticker (see fix 3). Give each one a default so `MainActivity` stays simple. Rewrite the tests against MockWebServer, a fake HTTP server that runs inside a unit test, with a test dispatcher. No `Thread.sleep` anywhere in the test folder.
2. **"Updated 3 minutes ago" reads the wall clock and gets the text wrong.** `ageText()` calls `System.currentTimeMillis()`, so no test can check "1 minute ago" without waiting a minute. The text is also wrong: it says "1 minutes ago", and after an hour it says "73 minutes ago". The old test `shows just now after an update` copies the same formula into the test, so it can never notice. Fix: move the text into a pure function `ageText(updatedAt: Instant, now: Instant): String` in a new file `AgeText.kt`. Rules: under 60 seconds "just now"; 1 minute "1 minute ago"; 2 to 59 minutes "N minutes ago"; 60 to 119 minutes "1 hour ago"; after that "N hours ago". The ViewModel gets `now` from the injected `Clock`. Test the function at the boundaries with plain `Instant` values.
3. **Every tap on Track starts another refresh loop, and old loops keep refreshing the old number.** Look at `track()`: it launches a coroutine with `while (true) { delay(30_000); load(number) }` where `number` was captured when you tapped. Tap Track for `PT-1001`, change to `PT-1002`, tap again: now two loops run, and every 30 seconds the screen flips between two parcels. Nothing tests this, and with `delay` inside `viewModelScope` a test that uses `advanceUntilIdle()` would never finish. Fix: keep one refresh `Job`; cancel it when `track()` is called again. Make the 30-second ticker an injected `Flow<Unit>` (default: a flow that emits every 30 seconds). In tests, inject a `MutableSharedFlow<Unit>` and emit to trigger one refresh. Write a test that tracks two numbers, emits one tick, and asserts exactly one request was made, for the second number.

### What to deliver

1. **The three fixes** above.
2. **A test suite that proves each fix**, with no `Thread.sleep`, no real network and no real clock. Keep `TrackingViewModelTest.kt` as the file name and replace what is inside. Add `AgeTextTest.kt` for the pure function. For every test, do this check once: break the behaviour it tests, run it, see it fail, restore the behaviour. Say in `NOTES.md` which test you did this with.
3. **`NOTES.md`.** The file has three questions. Answer each in two to five lines. Write it in your own words.

### Rules and time

- No AI-written code and no AI-written notes. Documentation is open.
- Commit as you go. One fix with its tests per commit is a good rhythm.
- Three hours in total. Suggested split: 30 minutes to read the code, run the app and run the old tests; 1 hour 30 minutes on the three fixes with their tests; 45 minutes on the "break it and see it fail" check and cleanup; 15 minutes on `NOTES.md`. Stop at 3 hours even if not finished.
- If you run out of time, write in `NOTES.md` what is missing. Two fixes with honest tests beat three fixes with tests that cannot fail.
- What you will learn and how hard this is: see `LEARNING.md` in this folder.
- Out of scope: no Hilt or other DI framework, no Turbine or other test library beyond what is in `libs.versions.toml`, no UI tests, no new features.

### When you are done

Work on a branch named `06-testing`. When you stop, open [`solutions/06-testing/SOLUTION.md`](../solutions/06-testing/SOLUTION.md) and compare it with your branch, fix by fix. The "Common mistakes" section at the end is the review you would have received.

---

## Full brief (reference)

### The app in detail

Kotlin, Compose, ViewModel + StateFlow, OkHttp + kotlinx.serialization. No Room, no Navigation, no Retrofit. Same toolchain as assignments 01 to 05 (Gradle 9.6.0, AGP 9.4.1, Kotlin 2.4.20, Compose BOM 2026.09.00, OkHttp 5.5.0, JDK 17). Open `interview-prep-06-testing` in Android Studio as the project root.

Files in `app/src/main/java/dev/aliziwa/parceltrack`:

| File | What it does |
|---|---|
| `Models.kt` | `Parcel` (what the carrier answers) and `FetchResult` (`Found`, `NotFound`, `ServerError`, `NoConnection`). |
| `TrackingApi.kt` | `GET /v1/parcels/{number}`, blocking, returns a `FetchResult`. Already testable. Not part of the exercise. |
| `TrackingViewModel.kt` | Holds `UiState`. `track()` loads and starts the refresh loop. All three problems are here. |
| `TrackingScreen.kt` | The one Compose screen. You should not need to change it. |
| `FakeCarrier.kt` | The fake carrier, as an OkHttp interceptor. Do not change it. |
| `MainActivity.kt` | Creates the ViewModel. After fix 1 this is where the real `TrackingApi` with `FakeCarrier` is built. |

The service contract: `GET /v1/parcels/{number}` answers `200` with `{"number": "PT-1001", "status": "In transit", "location": "Regional hub"}`, or `404`, or another error code.

Test files in `app/src/test/java/dev/aliziwa/parceltrack`: `TrackingViewModelTest.kt` (the four tests the team has today), `MainDispatcherRule.kt` (swaps `Dispatchers.Main` for a test dispatcher).

### Behaviour contract

What the app must do when you are finished. Every line can be tested without a device and without waiting, and the review checks each one.

- `track()` loads the number in `UiState.number`. While loading, `loading` is true. On `Found`, `parcel` is set, `updatedAgo` is "just now", `error` is null.
- On `NotFound`, `parcel` and `updatedAgo` are null and `error` is "No parcel with that number".
- On `ServerError` or `NoConnection` after an earlier success, `parcel` stays as it was and `error` ends with "Showing status from N minutes ago." using the injected clock. Before any success, the error has no "Showing status" part.
- `ageText` follows the rules in fix 2 at every boundary: 59 seconds, 60 seconds, 119 seconds, 120 seconds, 59 minutes, 60 minutes, 119 minutes, 120 minutes.
- After a successful `track()`, one tick of the refresh flow causes exactly one request, for the number that was tracked last. Calling `track()` again cancels the previous refresh loop. A tick before any `track()` causes no request.
- No test in the folder uses `Thread.sleep`, the real network, `Dispatchers.IO`, or `System.currentTimeMillis()`. The whole suite runs in under two seconds.
- Everything the app does today, it still does.

### Deliverables in detail

1. **Fix 1, injection.** Constructor: `TrackingViewModel(api: TrackingApi, clock: Clock = Clock.systemUTC(), io: CoroutineDispatcher = Dispatchers.IO, refreshTicks: Flow<Unit> = everyThirtySeconds())`. `MainActivity` builds the `TrackingApi` with `FakeCarrier` and passes it in through a `viewModelFactory`. In tests, `api` points at `MockWebServer`, `io` is `mainDispatcher.dispatcher`, `clock` is `Clock.fixed(...)` or a small mutable clock you write, `refreshTicks` is a `MutableSharedFlow<Unit>()`.
2. **Fix 2, the clock.** `AgeText.kt` holds `ageText(updatedAt: Instant, now: Instant): String` and nothing else. The ViewModel keeps `updatedAt: Instant?` as a private field and calls `ageText(updatedAt, clock.instant())` where the old code called `ageText()`. `AgeTextTest.kt` covers each boundary with one assert per case, built from one base `Instant` plus `Duration`.
3. **Fix 3, one refresh job.** A `private var refreshJob: Job?`. `track()` cancels it and launches a new one that loads once and then collects `refreshTicks`, loading on each tick. The default ticker is `flow { while (true) { delay(30_000); emit(Unit) } }`. The test for this fix tracks `PT-1001`, changes the number to `PT-1002`, tracks again, emits one tick, then asserts `server.requestCount == 3` and the last recorded request path ends with `PT-1002`.
4. **Tests.** Use `server.enqueue(MockResponse().setBody(...))` for answers, `setResponseCode(404)` and `setResponseCode(503)` for errors, and `server.takeRequest()` to check what was sent. Build one small `viewModel(...)` helper in the test class so every test reads the same way. Delete `shows nothing before tracking` or make it assert something that can fail.
5. **`NOTES.md`.** Three questions, two to five lines each.

Suggested commit order: fix 1 with the rewritten status tests; `AgeText.kt` with `AgeTextTest`; fix 2 wired into the ViewModel with its test; fix 3 with its test; `NOTES.md`.

### Rubric (1 to 5 each, 20 to pass)

| Dimension | What 5 looks like |
|---|---|
| Correctness | Every line of the behaviour contract holds and has a test that fails without it; the three old problems are gone |
| Architecture and boundaries | Dependencies come in through the constructor with sensible defaults; the ViewModel has no knowledge of OkHttp, the fake carrier or the wall clock; `ageText` is a pure function |
| Code quality and idiom | One refresh `Job`, cancelled on re-track; `Flow<Unit>` ticker; `Clock` and `Instant`, not `Long` millis; no catch-all; names say what things are |
| Tests | Right double at each boundary: MockWebServer for HTTP, a test dispatcher for coroutine time, a fixed or mutable `Clock` for wall time, a `MutableSharedFlow` for the ticker; no sleeps; every test was seen to fail once |
| Communication | `NOTES.md` names the injected dependencies and the two kinds of time in plain words and matches the code; commits land one fix at a time |

### References

- Coroutines in tests: [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test) (StandardTestDispatcher, UnconfinedTestDispatcher, `Dispatchers.setMain`, `advanceUntilIdle`)
- Why an infinite `delay` loop hangs a test: [`runTest`](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-test/kotlinx.coroutines.test/run-test.html)
- Driving a flow from a test with `MutableSharedFlow`: [Testing Kotlin flows on Android](https://developer.android.com/kotlin/flow/test)
- Fakes, stubs and mocks: [Use test doubles in Android](https://developer.android.com/training/testing/fundamentals/test-doubles)
- Passing dependencies through the constructor: [Manual dependency injection](https://developer.android.com/training/dependency-injection/manual)
- Injecting time: [`java.time.Clock`](https://docs.oracle.com/javase/8/docs/api/java/time/Clock.html) (`Clock.fixed` and why a `Clock` parameter helps testing)
- Fake HTTP server: [MockWebServer](https://github.com/square/okhttp/blob/master/mockwebserver/README.md)
