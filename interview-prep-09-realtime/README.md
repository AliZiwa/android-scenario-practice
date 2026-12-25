# Assignment 09: Real-time (WebSocket)

**Area:** Real-time · **Timebox:** 3 hours · **Branch:** `09-realtime` · **Solution:** [`solutions/09-realtime`](../solutions/09-realtime), read it only after you tried

## Start here

This section is the whole assignment. Read it in five minutes. The "Full brief" section below is the detailed reference for when you work on one specific point.

### What the app is

DispatchFeed is a one-screen app. It shows a live feed of dispatch events ("Job J-43 assigned to van 7", "Job J-44 completed") as they arrive over a WebSocket, a connection that stays open so the server can push messages to the app at any time. Above the feed there is a status line ("Connected", "Connection lost") and the time of the last event. A "Reconnect" button opens the socket again.

There is no real server. A fake one lives inside the app (`FakeDispatchServer.kt`). It is a MockWebServer, a small HTTP server from the OkHttp project that is normally used only in tests. Here it runs inside the app process, on `localhost`, because an OkHttp interceptor (the fake used in assignments 06 to 08) cannot fake a WebSocket. That is why `app/build.gradle.kts` has MockWebServer as an `implementation` dependency and not only `testImplementation`, for this one assignment. You do not change the fake.

The code is small on purpose. There are 6 Kotlin files in `app/src/main`, under 400 lines in total including comments. Read them all before you start, in this order: `Models.kt`, `FeedRules.kt`, `FeedViewModel.kt`, `FeedScreen.kt`, `FakeDispatchServer.kt`, `MainActivity.kt`. Then read the one test file, `FeedRulesTest.kt`. It tests the pure functions. There is no test for the ViewModel.

### How the fake server behaves

Run the app and watch. These are test scenarios, not tasks. The fake counts connections from 1 in the order the app opens them.

| What you do | What you see |
|---|---|
| Nothing, the app just opened (connection 1) | "Connected", then one event every 2 seconds. After the fifth event the server closes the socket with code 1012 "service restart". The status says "Connection lost" and stays there. Nothing reconnects. |
| Tap "Reconnect" (connection 2) | "Connected" and events again. After 15 seconds the server sends the text `ping` and waits 3 seconds for the text `pong`. The app never answers, so at about 18 seconds the server closes with code 1011 "no pong". "Connection lost" again. |
| Tap "Reconnect" again (connection 3) | Three events, then the server goes silent for 20 seconds: no events, no ping, no close. The status still says "Connected" and the last event time gets older. Nothing on screen tells you the feed is stale. Then events continue. |
| Tap "Reconnect" twice, quickly | Two sockets are open at the same time. Both get events, and both listeners write into the same list from two OkHttp threads. The feed shows events out of order, and now and then the app crashes with `ConcurrentModificationException`. |

Event ids count up across connections, so you can see where one connection ended and the next began.

### What is wrong

The app shows events on a good day. On a normal day the connection drops and nothing brings it back, the listener writes UI state from the wrong thread, and a dead connection looks exactly like a quiet one. Fix these three problems, in this order:

1. **Nothing reconnects.** Look at `onClosed` and `onFailure` in `FeedViewModel`: they set the status to `Lost` and that is all. A server restart, a dropped Wi-Fi, a 1011 close: every one of them ends the feed until the user taps a button. Fix: reconnect on your own, with exponential backoff, a wait that doubles after each failed attempt: 1, 2, 4, 8, 16 seconds, capped at 30, and reset to the start when a connection opens. The wait is a `delay` in a coroutine in `viewModelScope`, so a test controls it with virtual time. The status line shows the wait and counts down: "Reconnecting in 4 s", "Reconnecting in 3 s". Put the numbers in a pure function `backoffMs(failures: Int): Long` in `FeedRules.kt`. Tests, in virtual time with a fake socket: three failures in a row lead to waits of 1, 2 and 4 seconds (`currentTime` says so), and a connection that opened resets the wait to 1 second.
2. **The listener writes UI state from an OkHttp thread.** `onMessage` runs on an OkHttp thread. It calls `events.add(0, event)` on a plain `MutableList`, and that same list instance is what `UiState.events` points at and what Compose reads on the main thread. Two sockets, or one socket and one recomposition, touch the list at the same time. Fix: the listener only sends into a channel; the ViewModel collects on the main thread and is the only writer of `_state`. Put the socket behind an interface, `DispatchSocket { fun connect(): Flow<SocketEvent>; fun send(text: String): Boolean }`, where `SocketEvent` is `Open`, `Message(text)`, `Closed(code, reason)` or `Failed(error)`. The real implementation, `OkHttpDispatchSocket`, wraps `OkHttpClient.newWebSocket` in a `callbackFlow`: each listener callback is one `trySend`, and `awaitClose` cancels the socket. Each state holds its own immutable list. Tests: events pushed by a fake socket appear newest first, in the order they arrived, also across a reconnect; a state that was already emitted is not changed by a later event.
3. **The heartbeat is ignored and silence looks like health.** The server sends `ping` and expects `pong`. `parseEvent("ping")` returns null and the exercise drops it, so every connection dies after about 18 seconds. And when the server goes quiet, nothing on screen changes. Fix: answer `ping` with `pong` through `DispatchSocket.send`. Add a watchdog: when no message of any kind has arrived for 10 seconds, show "Connection lost", drop the socket, and let fix 1 reconnect. The watchdog is a `delay`-based wait (for example `withTimeoutOrNull` around the next event) that restarts on every event, so a test controls it with virtual time. Tests: a `ping` event causes `send("pong")` on the fake socket and shows no event; 10 seconds of virtual silence flips the status and drops the socket; a message within 10 seconds restarts the wait.

### What to deliver

1. **The three fixes** above.
2. **A test suite that proves each fix**, in virtual time, with no `Thread.sleep`, no `Dispatchers.IO` and no real socket in the ViewModel tests. File name `FeedViewModelTest.kt`, with a fake `DispatchSocket` written in the test file: every `connect()` is a new connection, the test pushes events into the newest one and reads what the ViewModel sent back. Two rules that are special to this ViewModel: never call `advanceUntilIdle()`, because the watchdog always has a timer armed and "idle" never comes (use `runCurrent()` and `advanceTimeBy()`), and end every test by clearing the ViewModel through a `ViewModelStore`, so no timer is left running. Keep the real socket to one test class, `OkHttpDispatchSocketTest.kt`, against MockWebServer acting as a WebSocket server (`MockResponse().withWebSocketUpgrade(listener)`): at least one test that `Open` then one `Message` arrive, with `withTimeout(5_000)` in `runBlocking`. Add tests for `backoffMs` to `FeedRulesTest.kt`. For every test, do this check once: break the behaviour it tests, run it, see it fail, restore the behaviour. Say in `NOTES.md` which test you did this with.
3. **`NOTES.md`.** The file has three questions. Answer each in two to five lines. Write it in your own words.

### Rules and time

- No AI-written code and no AI-written notes. Documentation is open.
- Commit as you go. One fix with its tests per commit is a good rhythm.
- Three hours in total. Suggested split: 30 minutes to read the code, run the app and watch the four scenarios; 1 hour 30 minutes on the three fixes with their tests; 45 minutes on the "break it and see it fail" check and cleanup; 15 minutes on `NOTES.md`. Stop at 3 hours even if not finished.
- If you run out of time, write in `NOTES.md` what is missing. Two fixes with honest tests beat three fixes with tests that cannot fail.
- What you will learn and how hard this is: see `LEARNING.md` in this folder.
- Out of scope: no Hilt or other DI framework, no Turbine, Scarlet or other library beyond what is in `libs.versions.toml`, no UI tests, no new features. Do not change `FakeDispatchServer.kt`. Do not catch up on events missed while reconnecting; that is question 3 in `NOTES.md`, not code.

### When you are done

Work on a branch named `09-realtime`. When you stop, open [`solutions/09-realtime/SOLUTION.md`](../solutions/09-realtime/SOLUTION.md) and compare it with your branch, fix by fix. The "Common mistakes" section at the end is the review you would have received.

---

## Full brief (reference)

### The app in detail

Kotlin, Compose, ViewModel + StateFlow, OkHttp WebSocket + kotlinx.serialization (JSON tree only, no `@Serializable`). No Room, no Navigation, no Retrofit. Same toolchain as assignments 01 to 08 (Gradle 9.6.0 wrapper, AGP 9.4.1, Kotlin 2.4.20, Compose BOM 2026.09.00, OkHttp 5.5.0, coroutines 1.11.0, JDK 17, minSdk 26). Open `interview-prep-09-realtime` in Android Studio as the project root.

Two things in the build are special to this assignment. `app/build.gradle.kts` has `implementation(libs.okhttp.mockwebserver)` because the fake server runs inside the app; it brings JUnit 4 into the app as a transitive dependency, which a production app would never accept. `AndroidManifest.xml` has `android:usesCleartextTraffic="true"` because the socket to `localhost` is plain `ws://`, not `wss://`.

Files in `app/src/main/java/dev/aliziwa/dispatchfeed`:

| File | What it does |
|---|---|
| `Models.kt` | `DispatchEvent(id, text, at)` and `ConnectionStatus` (`Connecting`, `Connected`, `Lost`). Fix 1 adds `Reconnecting(inSeconds)`. |
| `FeedRules.kt` | Pure functions: `parseEvent(text)`, `statusText(status)`, `timeText(at, zone)`. Fix 1 adds `backoffMs(failures)`. |
| `FeedViewModel.kt` | Holds `UiState`. Opens the socket with its own `WebSocketListener`. All three problems are here. |
| `FeedScreen.kt` | The one Compose screen: status line, last event time, the button, the list. You should not need to change it beyond the button. |
| `FakeDispatchServer.kt` | The fake dispatch service: a MockWebServer in the app process. Do not change it. |
| `MainActivity.kt` | Builds the `OkHttpClient` and reads the fake's URL, passes them to the ViewModel through a factory. After fix 2 this is where `OkHttpDispatchSocket` is built. |

The service contract. The app opens a WebSocket to `/feed`. The server sends text messages. An event is `{"id":7,"text":"Job J-43 assigned to van 7","at":"2026-12-24T10:00:00Z"}`. A heartbeat is the plain text `ping`; the client must answer with the plain text `pong` within 3 seconds. The server closes with `1012` on a restart and with `1011` when a `pong` is missing. The client sends nothing else.

Test files in `app/src/test/java/dev/aliziwa/dispatchfeed`: `FeedRulesTest.kt` (six tests for the pure functions), `MainDispatcherRule.kt` (swaps `Dispatchers.Main` for a test dispatcher). The team has no tests for the ViewModel and none for the socket.

### Behaviour contract

What the app must do when you are finished. Every line but the last can be tested without a device and without waiting, and the review checks each one.

- The ViewModel opens one connection when it is created. When a connection closes or fails, the ViewModel waits `backoffMs(failures)` and opens the next one, for as long as the ViewModel lives.
- `backoffMs` is 1000, 2000, 4000, 8000, 16000 for failures 0 to 4, and 30000 for every value above. A connection that opened resets `failures` to 0, so the wait after it drops is 1 second.
- While waiting, the status is `Reconnecting(n)` and `n` counts down one per second. `statusText` says "Reconnecting in 4 s".
- `reconnectNow()` (the button) drops the current connection or wait, resets the backoff and connects at once. The dropped wait never connects on its own later.
- Every `SocketEvent` is handled by the collector of the socket's flow, on the main thread. `_state` has no other writer. `UiState.events` is a new list on every event; no list in an emitted state is changed afterwards. The screen keeps the newest 50 events.
- Events are newest first in the order they arrived, across reconnects. `lastEventAt` is the `at` of the newest event.
- A `Message("ping")` causes `send("pong")` and adds no event. Any text that is not an event is dropped.
- When no event of any kind arrives for 10 seconds, the status becomes `Lost`, the collection of the socket's flow is cancelled (which cancels the OkHttp socket), and the reconnect loop takes over. Any event within 10 seconds restarts the wait.
- Clearing the ViewModel cancels the connection and the loop. No coroutine runs outside `viewModelScope`.
- `OkHttpDispatchSocket.connect()` emits `Open`, then each text message as `Message`, then `Closed(code, reason)` with the server's code when the server closes, and the flow completes. Cancelling the collection cancels the socket.
- No ViewModel test uses `Thread.sleep`, `Dispatchers.IO`, `advanceUntilIdle()` or a real socket. The whole suite runs in under two seconds.
- Everything the app does today, it still does: the app runs against the fake, and the feed stays alive through the restart, the ping, and the 20 second stall.

### Deliverables in detail

1. **Fix 1, backoff.** `backoffMs(failures: Int): Long` in `FeedRules.kt`, with two tests in `FeedRulesTest.kt` (the doubling, the cap). In the ViewModel, one loop in one `Job`: `connect, serve until it ends, wait, repeat`. Keep a `failures` counter in the loop: set it to 0 when a connection opened, increase it after each wait. The wait is a small `suspend` function that updates the status to `Reconnecting(left)` and `delay(1_000)` once per second. `reconnectNow()` cancels the loop job and starts a new one. In the test, `socket.fail()` ends the newest connection with `Failed`; then `runCurrent()` shows `Reconnecting(1)`, `advanceTimeBy(1_000); runCurrent()` shows the second `connect()` and `currentTime == 1_000L`.
2. **Fix 2, the thread boundary.** `DispatchSocket.kt` holds `SocketEvent` and the interface; `OkHttpDispatchSocket.kt` holds the OkHttp implementation (`callbackFlow`, `trySend` in every callback, `close()` of the channel in `onClosed` and `onFailure`, `awaitClose { webSocket.cancel() }`, and `.buffer(Channel.UNLIMITED)` so a busy collector never drops a message). In `onClosing`, call `webSocket.close(1000, null)` so OkHttp completes the handshake and calls `onClosed` with the server's code. `send(text)` sends on the socket that is open now and returns false if there is none. The ViewModel constructor becomes `FeedViewModel(socket: DispatchSocket)`; `MainActivity` builds `OkHttpDispatchSocket(OkHttpClient(), FakeDispatchServer.url)`. Delete the `MutableList`; build each new state with `it.copy(events = (listOf(event) + it.events).take(50))`.
3. **Fix 3, heartbeat and watchdog.** In `onText`: if the text is `ping`, `socket.send("pong")` and return. The watchdog: inside one `coroutineScope` per connection, one child collects the flow and signals a conflated `Channel<Unit>` on every event; the scope body loops on `withTimeoutOrNull(10_000) { heartbeat.receiveCatching() }`. Null means silence: set `Lost`, cancel the collector, leave the loop. A closed result means the connection ended on its own. The function returns whether the socket ever opened, which is what fix 1 needs for the reset. Read the "Timeout" part of [Cancellation and timeouts](https://kotlinlang.org/docs/coroutines-cancellation.html) first.
4. **Tests.** `MainDispatcherRule(StandardTestDispatcher())`. One `feedTest { viewModel, socket -> ... }` helper that builds the ViewModel through `ViewModelProvider(ViewModelStore(), factory)`, calls `runCurrent()` so the first `connect()` has happened, runs the body, and clears the store in a `finally`. A small `advance(ms)` helper that calls `advanceTimeBy(ms)` then `runCurrent()`. To see a status that is replaced in the same instant (the `Lost` before `Reconnecting(1)`), collect every `UiState` into a list in `backgroundScope` with `UnconfinedTestDispatcher(testScheduler)`. Expected values are typed by hand, never computed. The real-socket test uses `runBlocking`, not `runTest`: inside `runTest`, `withTimeout` counts virtual time and fires at once.
5. **`NOTES.md`.** Three questions, two to five lines each.

Suggested commit order: `backoffMs` with its tests; `DispatchSocket`, `OkHttpDispatchSocket` and the real-socket test; the ViewModel on the interface with the ordering tests; the reconnect loop with the backoff tests; `pong` and the watchdog with their tests; `NOTES.md`.

### Rubric (1 to 5 each, 20 to pass)

| Dimension | What 5 looks like |
|---|---|
| Correctness | Every line of the behaviour contract holds and has a test that fails without it; the feed survives the restart, the ping and the stall against the fake |
| Architecture and boundaries | The ViewModel talks to `DispatchSocket` and never sees OkHttp; the listener only forwards into a channel; one coroutine owns the connection and every event is handled on the main thread; `backoffMs`, `parseEvent` and `statusText` are pure |
| Code quality and idiom | `callbackFlow` with `awaitClose`; one loop `Job` in `viewModelScope`, cancelled on `reconnectNow()` and with the ViewModel; `delay` and `withTimeoutOrNull` for time, never `Thread.sleep` or a `Timer`; immutable lists in the state; names say what things are |
| Tests | A fake socket with one channel per connection that records what was sent; `currentTime` as the proof of the backoff; a collected state list for a status that is replaced at once; `ViewModelStore.clear()` at the end of every test; real sockets only in `OkHttpDispatchSocketTest` and nowhere else; every test was seen to fail once |
| Communication | `NOTES.md` names the thread boundary in the code, gives the backoff numbers and the reset rule, and says plainly what is lost while reconnecting and what a production system does about it; commits land one fix at a time |

### References

- OkHttp's WebSocket client (`newWebSocket`, `WebSocketListener`, `send`, `close`, `cancel`): [`WebSocketListener` API page](https://square.github.io/okhttp/5.x/okhttp/okhttp3/-web-socket-listener/index.html) (the `WebSocket` interface is linked from it)
- Turning a callback API into a flow: [Kotlin flows on Android](https://developer.android.com/kotlin/flow#callback), the "Convert callback-based APIs to flows" section
- `callbackFlow` and `awaitClose`: [`callbackFlow`](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/callback-flow.html)
- `withTimeoutOrNull` and why cancellation only lands where a coroutine suspends: [Cancellation and timeouts](https://kotlinlang.org/docs/coroutines-cancellation.html)
- Virtual time in tests: [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test) (`StandardTestDispatcher`, `advanceTimeBy`, `runCurrent`, `Dispatchers.setMain`)
- Collecting a flow in `backgroundScope` during a test: [Testing Kotlin flows on Android](https://developer.android.com/kotlin/flow/test)
- Why `advanceUntilIdle()` never returns on a loop that always re-arms a timer: [`runTest`](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-test/kotlinx.coroutines.test/run-test.html)
- Fakes, stubs and mocks: [Use test doubles in Android](https://developer.android.com/training/testing/fundamentals/test-doubles)
- The fake server, in the app and in the real-socket test: [MockWebServer](https://github.com/square/okhttp/blob/master/mockwebserver/README.md) (`MockResponse.withWebSocketUpgrade` is in the API, not in this README)
