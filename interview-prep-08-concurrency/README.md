# Assignment 08: Concurrency

**Area:** Concurrency · **Timebox:** 3 hours · **Branch:** `08-concurrency` · **Solution:** [`solutions/08-concurrency`](../solutions/08-concurrency), read it only after you tried

## Start here

This section is the whole assignment. Read it in five minutes. The "Full brief" section below is the detailed reference for when you work on one specific point.

### What the app is

MorningBoard is a one-screen app. It is the board a field technician looks at before leaving the depot. It has three sections: who is working today and which van they drive, the list of today's jobs, and the weather. Each section comes from its own endpoint of the board service. A "Refresh" button loads all three again. A switch, "Simulate weather outage", makes the weather endpoint fail on the next load.

There is no real service. A fake one lives inside the app (`FakeBoardService.kt`) and pretends to be the three endpoints. You do not change the fake. Every answer takes 600 ms to arrive.

The code is small on purpose. There are 7 Kotlin files in `app/src/main`, under 400 lines in total including comments. Read them all before you start, in this order: `Models.kt`, `BoardApi.kt`, `BoardRules.kt`, `BoardViewModel.kt`, `BoardScreen.kt`, `FakeBoardService.kt`, `MainActivity.kt`. Then read the two test files, `HttpBoardApiTest.kt` and `BoardRulesTest.kt`. They test the HTTP layer and a pure function. There is no test for the ViewModel.

### How the fake service behaves

Run the app and try these. These are test scenarios, not tasks.

| What you do | What you see |
|---|---|
| Nothing, the app just opened | "Loading..." for about two seconds, then all three sections at once. Each endpoint takes 600 ms; three endpoints take 1.8 s. |
| Tap "Refresh" | The same wait. The temperature changes on every refresh, so you can see a load land. |
| Turn on "Simulate weather outage", tap "Refresh" | After 1.8 s the whole screen shows "Service error 503". The technician and the jobs are gone too, although their endpoints answered. |
| Turn the switch off, tap "Refresh" | Everything comes back. |
| Tap "Refresh" twice, quickly | Most of the time the second tap does nothing and nothing says so. Sometimes two loads run. You cannot see the difference on screen; read `refresh()`. |

### What is wrong

The app works on a good day. On a normal day it is slow, on a bad day it hides data it already has, and under the surface its coroutines have no owner. Fix these three problems, in this order:

1. **The three calls run one after another.** Look at `load()` in `BoardViewModel`: inside one `withContext(io)` block it calls `api.profile()`, then `api.jobsToday()`, then `api.weather()`. Each one waits for the one before it. The three endpoints do not depend on each other, so the load takes 1.8 s where 0.6 s would do. Fix: start the three calls together as children of one `coroutineScope`, on the injected `io` dispatcher, and let the load take as long as the slowest call. Test, in virtual time, with a fake `BoardApi` whose functions `delay(600)`: all three calls have started before any has finished, and the whole load takes 600 ms (`currentTime`), not 1800.
2. **One failed section takes the other two down.** The weather endpoint answers `503` when the switch is on. `load()` turns that answer into a thrown `BoardException` (see `orThrow()`), catches it, and clears all three sections to show one error. The technician and the jobs were already fetched and are thrown away. After fix 1 the problem gets worse: a child of `coroutineScope` that throws cancels its siblings, so the profile and jobs calls are cancelled mid-flight. Fix: each section gets its own state, `Loading`, `Ready(value)` or `Failed(message)`, and a failed answer changes its own section and nothing else. Do it without exceptions: `BoardApi` already answers with a sealed `ApiResult`; map it to the section state instead of throwing. Delete `orThrow()` and `BoardException`. Tests: with the switch on, the weather section is `Failed` and the profile and jobs are `Ready`; a call that fails after 50 ms does not cancel the two calls that are still running (the fake records which calls finished).
3. **Refresh has no owner and no single job.** `refresh()` launches on `GlobalScope`, so the load belongs to nobody: it keeps running after the ViewModel is cleared and writes into a state no screen reads. It guards against double loads with `private var inFlight`, a plain field checked and written from inside the launched coroutine, on whichever IO thread picks it up: two taps close together can both read `false`, and a tap that comes later is dropped with no feedback. Fix: one `Job` in `viewModelScope`; `refresh()` cancels the previous job before launching the next (`loadJob?.cancel()`), so a tap always means "load again" and the answers of the old load never reach the screen. No `GlobalScope`, no shared `var` flag. Tests: a refresh during a load cancels the load, and only the new answers land; two taps in a row give one set of answers; clearing the ViewModel (through a `ViewModelStore`) stops the load. A test cannot see which scope a coroutine was launched in, so it checks what the scope is for: cancellation.

### What to deliver

1. **The three fixes** above.
2. **A test suite that proves each fix**, in virtual time, with no `Thread.sleep`, no `Dispatchers.IO` and no real waiting. File name `BoardViewModelTest.kt`. Write the fake `BoardApi` in the test file: every function `delay`s, records when it started and when it finished, and answers what the test told it to. Add tests for any new pure function to `BoardRulesTest.kt`. For every test, do this check once: break the behaviour it tests, run it, see it fail, restore the behaviour. Say in `NOTES.md` which test you did this with.
3. **`NOTES.md`.** The file has three questions. Answer each in two to five lines. Write it in your own words.

### Rules and time

- No AI-written code and no AI-written notes. Documentation is open.
- Commit as you go. One fix with its tests per commit is a good rhythm.
- Three hours in total. Suggested split: 30 minutes to read the code, run the app and try the five scenarios; 1 hour 30 minutes on the three fixes with their tests; 45 minutes on the "break it and see it fail" check and cleanup; 15 minutes on `NOTES.md`. Stop at 3 hours even if not finished.
- If you run out of time, write in `NOTES.md` what is missing. Two fixes with honest tests beat three fixes with tests that cannot fail.
- What you will learn and how hard this is: see `LEARNING.md` in this folder.
- Out of scope: no Hilt or other DI framework, no Turbine or other test library beyond what is in `libs.versions.toml`, no UI tests, no new features. Do not change `FakeBoardService.kt` or `HttpBoardApi`; you may change the `BoardApi` interface if your design needs it, but the solution does not.

### When you are done

Work on a branch named `08-concurrency`. When you stop, open [`solutions/08-concurrency/SOLUTION.md`](../solutions/08-concurrency/SOLUTION.md) and compare it with your branch, fix by fix. The "Common mistakes" section at the end is the review you would have received.

---

## Full brief (reference)

### The app in detail

Kotlin, Compose, ViewModel + StateFlow, OkHttp + kotlinx.serialization. No Room, no Navigation, no Retrofit. Same toolchain as assignments 01 to 07 (Gradle 9.6.0 wrapper, AGP 9.4.1, Kotlin 2.4.20, Compose BOM 2026.09.00, OkHttp 5.5.0, coroutines 1.11.0, JDK 17, minSdk 26). Open `interview-prep-08-concurrency` in Android Studio as the project root.

Files in `app/src/main/java/dev/aliziwa/morning`:

| File | What it does |
|---|---|
| `Models.kt` | `Profile`, `Job`, `Weather` (what the endpoints answer) and `ApiResult<T>` (`Ok(value)`, `ServerError(code)`, `NoConnection`). |
| `BoardApi.kt` | The `BoardApi` interface (three `suspend` functions, one per endpoint) and `HttpBoardApi`, the OkHttp implementation. Blocking inside; the ViewModel calls it under `withContext(io)`. Tested, not part of the exercise. |
| `BoardRules.kt` | `jobsHeadline(jobs)`, a pure function for the line above the job list. Fix 2 adds the section state and its mapping here. |
| `BoardViewModel.kt` | Holds `UiState`. `refresh()` and `load()`. All three problems are here, together with `BoardException` and `orThrow()`. |
| `BoardScreen.kt` | The one Compose screen. Fix 2 changes how each section is drawn. |
| `FakeBoardService.kt` | The fake service, as an OkHttp interceptor. Do not change it. |
| `MainActivity.kt` | Builds `HttpBoardApi` with the fake inside and passes it to the ViewModel through a factory. The only place that knows the service. |

The service contract. `GET /v1/profile` answers `200` with `{"name":"Ali","van":"Van 7"}`. `GET /v1/jobs/today` answers `200` with a JSON array of `{"id":"J-101","customer":"Green Valley Dairy","address":"14 Mill Road","time":"08:30"}`. `GET /v1/weather` answers `200` with `{"temperatureC":19,"condition":"Light rain"}`, or `503` when the request carries the header `X-Simulate: weather-down`. Anything else is `404`. Every answer takes 600 ms.

Test files in `app/src/test/java/dev/aliziwa/morning`: `HttpBoardApiTest.kt` (five tests against MockWebServer, a fake HTTP server that runs inside the test), `BoardRulesTest.kt` (three tests for `jobsHeadline`), `MainDispatcherRule.kt` (swaps `Dispatchers.Main` for a test dispatcher). The team has no tests for the ViewModel.

### Behaviour contract

What the app must do when you are finished. Every line can be tested without a device and without waiting, and the review checks each one.

- The ViewModel starts one load when it is created. The three calls start together. With a service that answers in 600 ms, the load is finished at virtual time 600, not 1800.
- Each section (`profile`, `jobs`, `weather`) is `Loading`, `Ready(value)` or `Failed(message)` on its own. A section is `Ready` with the endpoint's answer as soon as its own call returns, whether or not the other calls are done.
- `ServerError(code)` shows as "Service error {code}"; `NoConnection` shows as "No connection". A failed call changes its own section and nothing else.
- A call that fails does not cancel the calls that are still running. They finish and their sections become `Ready`.
- `refresh()` reads the switch at the moment of the tap and passes it to the weather call. A refresh after an outage, with the switch off, shows the weather again.
- `refresh()` cancels the running load before starting a new one. The answers of a cancelled load never reach `UiState`. Two taps give one set of answers.
- Clearing the ViewModel cancels the running load. No coroutine in the ViewModel runs outside `viewModelScope`.
- `jobsHeadline` is "No jobs today", "1 job, at 10:00" or "3 jobs, first at 08:30" (the earliest time, whatever the list order).
- No test in the folder uses `Thread.sleep`, `Dispatchers.IO` or the real network for the ViewModel. The whole suite runs in under two seconds.
- Everything the app does today, it still does.

### Deliverables in detail

1. **Fix 1, parallel calls.** Keep the constructor `BoardViewModel(api: BoardApi, io: CoroutineDispatcher = Dispatchers.IO)`. In `load()`, open a `coroutineScope` and start one child per call: `async(io) { api.profile() }` and `await()`, or one `launch` per section (the solution uses `launch`; see `SOLUTION.md` for why). `coroutineScope` returns when the last child is done, and cancelling the load cancels all three children. Read [Composing suspending functions](https://kotlinlang.org/docs/composing-suspending-functions.html) first. In the test, the fake's `delay(600)` runs in virtual time: `runCurrent()` runs what is due now, `advanceUntilIdle()` runs everything, `currentTime` reads the clock.
2. **Fix 2, a state per section.** A sealed `Section<T>` with `Loading`, `Ready(value)` and `Failed(message)` in `BoardRules.kt`, and a pure `ApiResult<T>.toSection(): Section<T>`. `UiState` becomes three `Section` fields plus the switch; `loading` and `error` go away. Each child writes its own field with `_state.update { it.copy(weather = result.toSection()) }`. In `BoardScreen`, one small composable draws a `Section`: "Loading...", the message in the error colour, or the content. Why not `supervisorScope`: it stops a failing child from cancelling its siblings, which you would need if a child could throw; here no child throws, because the failure is a value. Say that in `NOTES.md`. Read the "Supervision" part of [Coroutine exceptions handling](https://kotlinlang.org/docs/exception-handling.html) so you can explain the difference.
3. **Fix 3, one job in `viewModelScope`.** A `private var loadJob: kotlinx.coroutines.Job?` (written out, because this package has its own `Job` class). `refresh()` reads the switch, calls `loadJob?.cancel()`, then `loadJob = viewModelScope.launch { load(simulate) }`. Delete `inFlight`, `GlobalScope` and the `@OptIn(DelicateCoroutinesApi::class)`. The cancellation test: construct the ViewModel, `advanceTimeBy(100)`, change what the fake will answer, `refresh()`, `advanceUntilIdle()`; then the fake's `finished` list has three entries, the state shows the new answer, no collected state ever showed the old answer, and `currentTime` is 700. The clearing test: create the ViewModel with `ViewModelProvider(ViewModelStore(), factory)`, start the load, call `store.clear()`, `advanceUntilIdle()`, and assert that nothing finished.
4. **Tests.** `MainDispatcherRule(StandardTestDispatcher())`, and pass `mainDispatcher.dispatcher` as `io`, so the ViewModel's `withContext(io)` and `viewModelScope` share one scheduler. One small `viewModel(api)` helper. To collect every `UiState`, launch `viewModel.state.toList(states)` in `backgroundScope` with `UnconfinedTestDispatcher(testScheduler)`. Expected values are typed by hand, never computed.
5. **`NOTES.md`.** Three questions, two to five lines each.

Suggested commit order: fix 1 with the fake api and the timing test; `Section` and `toSection` with their rules tests; fix 2 in the ViewModel and the screen with the two outage tests; fix 3 with the three cancellation tests; `NOTES.md`.

### Rubric (1 to 5 each, 20 to pass)

| Dimension | What 5 looks like |
|---|---|
| Correctness | Every line of the behaviour contract holds and has a test that fails without it; the load takes 600 ms, a failed section leaves the others alone, a second tap replaces the load |
| Architecture and boundaries | The ViewModel talks to the `BoardApi` interface and an injected dispatcher; every coroutine is a child of `viewModelScope`; failure is a value from the API to the screen; `toSection` and `jobsHeadline` are pure |
| Code quality and idiom | `coroutineScope` with one child per call; one `Job`, cancelled on refresh; no `GlobalScope`, no shared `var` flag, no exception for an expected failure, no `supervisorScope` where nothing throws; names say what things are |
| Tests | A fake with `delay` that records started and finished calls; `currentTime` as the proof of parallelism; a collected state list as the proof that a cancelled load never landed; `ViewModelStore.clear()` for the scope; no sleeps; every test was seen to fail once |
| Communication | `NOTES.md` explains structured concurrency in this ViewModel in plain words, says why a 503 is a value and not an exception, and matches the code; commits land one fix at a time |

### References

- `async`, `await` and what happens when a child fails: [Composing suspending functions](https://kotlinlang.org/docs/composing-suspending-functions.html) (the "Structured concurrency with async" section)
- `supervisorScope` and why a failing child cancels its siblings by default: [Coroutine exceptions handling](https://kotlinlang.org/docs/exception-handling.html) (the "Supervision" section)
- Why cancellation only lands where a coroutine suspends: [Cancellation and timeouts](https://kotlinlang.org/docs/coroutines-cancellation.html)
- Inject dispatchers, avoid `GlobalScope`, launch in `viewModelScope`: [Best practices for coroutines in Android](https://developer.android.com/kotlin/coroutines/coroutines-best-practices)
- Why `GlobalScope` is marked delicate: [`GlobalScope`](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-global-scope/)
- `viewModelScope` is cancelled when the ViewModel is cleared: [Use Kotlin coroutines with lifecycle-aware components](https://developer.android.com/topic/libraries/architecture/coroutines)
- Clearing a store clears its ViewModels: [`ViewModelStore`](https://developer.android.com/reference/androidx/lifecycle/ViewModelStore)
- Virtual time in tests: [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test) (`StandardTestDispatcher`, `advanceTimeBy`, `runCurrent`, `advanceUntilIdle`, `Dispatchers.setMain`)
- Collecting a flow in `backgroundScope` during a test: [Testing Kotlin flows on Android](https://developer.android.com/kotlin/flow/test)
- Fakes, stubs and mocks: [Use test doubles in Android](https://developer.android.com/training/testing/fundamentals/test-doubles)
- Fake HTTP server, used by `HttpBoardApiTest`: [MockWebServer](https://github.com/square/okhttp/blob/master/mockwebserver/README.md)
