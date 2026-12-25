# Assignment 09 solution: DispatchFeed

This folder is the exercise in `../../interview-prep-09-realtime` with the three fixes done, the tests written, and `NOTES.md` answered. Read the exercise README first. Try the exercise yourself before you read this.

## How to use this folder

1. Open `solutions/09-realtime` in Android Studio as the project root (not the repo root).
2. Run the unit tests: `./gradlew testDebugUnitTest`. All 23 tests pass (11 ViewModel, 9 rules, 3 socket) in under two seconds. The ViewModel tests run in virtual time and take a few milliseconds; the three socket tests open a real socket on localhost and take a few milliseconds each.
3. Run the app. After the fifth event the status goes "Reconnecting in 1 s", then "Connecting...", then "Connected", and the feed continues. At 15 seconds the server's `ping` is answered and nothing happens on screen; the connection lives on. Tap "Reconnect now" once: the third connection stalls after three events, and after 10 seconds of silence the status flips to "Connection lost", then "Reconnecting in 1 s", then "Connected" on a fresh connection.
4. To see a test catch its fix being removed: in `FeedViewModel.onText()`, delete the line `socket.send(PONG)` and run the tests. `a ping is answered with pong and is not shown as an event` fails with `expected:<[pong]> but was:<[]>`. Put the line back.
5. On the exercise code, `FeedViewModelTest.kt` and `OkHttpDispatchSocketTest.kt` do not compile: `DispatchSocket`, `SocketEvent`, `OkHttpDispatchSocket`, `reconnectNow()` and `ConnectionStatus.Reconnecting` do not exist there, and the exercise ViewModel takes an `OkHttpClient` and a URL. The three new tests in `FeedRulesTest` fail to compile for the same reason (`backoffMs`, `Reconnecting`). What each test fails with when its fix alone is removed from this solution is written down at the end of each fix below; every one of those failures was observed.

## What changed, file by file

| File | Change |
|---|---|
| `Models.kt` | `ConnectionStatus.Reconnecting(inSeconds)` added. |
| `FeedRules.kt` | `backoffMs(failures)` added; `statusText` says "Reconnecting in 4 s". |
| `DispatchSocket.kt` (new) | `SocketEvent` (`Open`, `Message`, `Closed`, `Failed`) and the `DispatchSocket` interface (`connect(): Flow<SocketEvent>`, `send(text)`). |
| `OkHttpDispatchSocket.kt` (new) | The OkHttp implementation: a `callbackFlow` per connection, `trySend` in every callback, `awaitClose { webSocket.cancel() }`, unlimited buffer, `send` on the open socket. |
| `FeedViewModel.kt` | Constructor takes a `DispatchSocket`. One `loop` job: connect, serve, wait with backoff, repeat. `serveOneConnection()` collects one flow with a silence watchdog. `onText` answers `ping` and builds a new immutable list per event. The `WebSocketListener` and the `MutableList` are gone. `reconnect()` became `reconnectNow()`. |
| `FeedScreen.kt` | The button calls `reconnectNow()` and says "Reconnect now". Nothing else. |
| `MainActivity.kt` | Builds `OkHttpDispatchSocket(OkHttpClient(), FakeDispatchServer.url)` and passes it in. The only file that knows the ViewModel talks to OkHttp. |
| `FeedViewModelTest.kt` (new) | 11 tests with a `StandardTestDispatcher`, a `FakeSocket` with one channel per connection, `advanceTimeBy` and `runCurrent`, and a `ViewModelStore` cleared at the end of every test. No sleeps, no `advanceUntilIdle()`. |
| `OkHttpDispatchSocketTest.kt` (new) | 3 tests against MockWebServer with `withWebSocketUpgrade`, in `runBlocking` with a real `withTimeout(5_000)`. The only real-time tests in the folder. |
| `FeedRulesTest.kt` | 3 tests added for `backoffMs` and the new status. The 6 existing tests unchanged. |
| `NOTES.md` | The three questions answered. |

Unchanged: `FakeDispatchServer.kt`, `MainDispatcherRule.kt`, `AndroidManifest.xml`, all Gradle files.

## Fix 1: reconnect with exponential backoff

### The problem

```kotlin
override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
    _state.update { it.copy(status = ConnectionStatus.Lost) }
}

override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
    _state.update { it.copy(status = ConnectionStatus.Lost) }
}
```

The connection ends and the ViewModel writes one word on the screen. A server restart (`1012`), a missed heartbeat (`1011`), a change of network: each one ends the feed until the user notices and taps. A feed that needs a human to keep it alive is not a feed.

### The fix

The ViewModel has one loop, in one job, for as long as it lives:

```kotlin
private fun start() {
    loop?.cancel()
    loop = viewModelScope.launch { connectForever() }
}

private suspend fun connectForever() {
    var failures = 0
    while (true) {
        _state.update { it.copy(status = ConnectionStatus.Connecting) }
        val opened = serveOneConnection()
        if (opened) failures = 0
        waitBeforeReconnect(backoffMs(failures))
        failures++
    }
}

private suspend fun waitBeforeReconnect(waitMs: Long) {
    var left = waitMs / 1_000
    while (left > 0) {
        _state.update { it.copy(status = ConnectionStatus.Reconnecting(left)) }
        delay(1_000)
        left--
    }
}
```

And in `FeedRules.kt`:

```kotlin
fun backoffMs(failures: Int): Long = (1_000L shl failures.coerceIn(0, 5)).coerceAtMost(30_000L)
```

Read the loop as three decisions:

1. `serveOneConnection()` returns when the connection is over, whichever way it ended, and says whether the socket ever opened. That one boolean is the reset rule: a connection that opened sets `failures` back to 0, so the wait after it drops is 1 second. A connection that never opened (refused, no network) counts up: 1, 2, 4, 8, 16, 30, 30, ...
2. The wait is a `delay` in `viewModelScope`, one second at a time, with the status updated before each second. A test moves the clock with `advanceTimeBy` and reads the countdown; the app shows "Reconnecting in 4 s", "3 s", "2 s", "1 s".
3. `reconnectNow()` is `start()`: cancel the loop, start a new one. Cancelling the loop cancels whatever it was doing, the `delay` of a wait or the collection of a live connection (which closes the socket, see fix 2), and the new loop begins at `failures = 0`.

Why a `while (true)` loop is acceptable here when assignment 06 told you to avoid one: this loop has no way to end on its own by design (a feed should reconnect for as long as the screen is open), and it lives in `viewModelScope`, so clearing the ViewModel ends it. What 06 warned about is the test side: `advanceUntilIdle()` on a scheduler that always has a timer never returns. The tests in this folder therefore never call it; see "The tests" under fix 3.

### The tests

- `after a failure the app reconnects, and the waits grow 1, 2, 4 seconds`: `socket.fail()` three times. After each, `runCurrent()` shows `Reconnecting(1)`, then `(2)`, then `(4)`; the countdown passes through `Reconnecting(1)` before each reconnect; `connectCount` goes 2, 3, 4 at `currentTime` 1000, 3000 and 7000. With a fixed 1 second wait in place of `backoffMs`, it fails at the second failure: `expected:<Reconnecting(inSeconds=2)> but was:<Reconnecting(inSeconds=1)>`.
- `a connection that opened resets the backoff`: two failures, then `open()`, then `close(1012, "service restart")`. The next wait is `Reconnecting(1)`, not `(4)`. Without `if (opened) failures = 0` it fails with `expected:<Reconnecting(inSeconds=1)> but was:<Reconnecting(inSeconds=4)>`.
- `reconnect now drops the wait and connects at once`: during a 2 second wait, `reconnectNow()`; the third `connect()` happens at once and the cancelled wait never connects later (`advance(5_000)` leaves `connectCount` at 3).
- `clearing the ViewModel closes the socket and stops the loop`: `store.clear()`, then `currentEnded` is true and 60 seconds of virtual time bring no new connection. This is also the proof that no timer is left behind after a clear, which every other test relies on.
- In `FeedRulesTest`: the doubling (`1000, 2000, 4000, 8000, 16000` for 0 to 4), the cap (`30000` for 5, 6 and 100; `1000` for a negative value), and the status text.

Without the loop at all (serve once, then `Lost`, as the exercise does), six tests fail: the four backoff and watchdog tests see `Lost` where they expect `Reconnecting(1)` or `(2)`, `events after a reconnect continue the same list` sees one connection instead of two, and the reset test sees `connectCount == 1` instead of 3.

## Fix 2: the listener only forwards; the collector owns the state

### The problem

```kotlin
private val events = mutableListOf<DispatchEvent>()

override fun onMessage(webSocket: WebSocket, text: String) {
    val event = parseEvent(text) ?: return
    events.add(0, event)
    _state.update { it.copy(events = events, lastEventAt = event.at) }
}
```

`onMessage` runs on OkHttp's reader thread for that connection. `events` is one `ArrayList` for the life of the ViewModel. `UiState.events` is the same instance, so every state ever emitted shares it, and Compose iterates it on the main thread while the reader thread inserts at index 0. With two sockets open (the double tap) two reader threads insert into it. The visible symptom is a mixed order; the rare one is `ConcurrentModificationException` in a `LazyColumn`. Underneath is a rule broken twice: UI state is written from one thread, and a value that was emitted is never changed afterwards.

### The fix

The boundary is an interface and a flow:

```kotlin
sealed interface SocketEvent {
    data object Open : SocketEvent
    data class Message(val text: String) : SocketEvent
    data class Closed(val code: Int, val reason: String) : SocketEvent
    data class Failed(val error: Throwable) : SocketEvent
}

interface DispatchSocket {
    fun connect(): Flow<SocketEvent>
    fun send(text: String): Boolean
}
```

One connection is one flow: `Open`, then messages, then exactly one `Closed` or `Failed`, then the flow completes. Cancelling the collection closes the socket. The OkHttp implementation:

```kotlin
override fun connect(): Flow<SocketEvent> = callbackFlow {
    val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            current = webSocket
            trySend(SocketEvent.Open)
        }
        override fun onMessage(webSocket: WebSocket, text: String) {
            trySend(SocketEvent.Message(text))
        }
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            forget(webSocket)
            trySend(SocketEvent.Closed(code, reason))
            close()
        }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            forget(webSocket)
            trySend(SocketEvent.Failed(t))
            close()
        }
    }
    val webSocket = client.newWebSocket(Request.Builder().url(url).build(), listener)
    awaitClose {
        forget(webSocket)
        webSocket.cancel()
    }
}.buffer(Channel.UNLIMITED)
```

Every callback does one thing: `trySend`. That call is the thread boundary of the whole app. `close()` on the channel in `onClosed` and `onFailure` is what makes the flow complete, so the collector's `collect` returns and `serveOneConnection()` can report the end. Four details that matter:

1. `onClosing` answers the server's close frame with `webSocket.close(1000, null)`. Without it OkHttp never completes the handshake, `onClosed` is not called, and the connection ends later as an `onFailure` with an `EOFException`. With it, `onClosed` arrives with the server's code and reason (`1012`, "service restart"), which is what the second socket test checks.
2. `awaitClose { webSocket.cancel() }` runs when the collector stops: the watchdog dropped the connection, `reconnectNow()` was tapped, or the ViewModel was cleared. `cancel()` releases the socket at once. `close(1000, ...)` would start a handshake and, against a dead peer, wait for OkHttp's 60 second close timeout.
3. `.buffer(Channel.UNLIMITED)`: `callbackFlow` has a buffer of 64 by default and `trySend` fails silently when it is full. A feed must not lose messages because the main thread was busy for a moment.
4. `current` (for `send`) is only cleared by `forget(webSocket)`, which checks it is still the same socket. After `reconnectNow()` the old connection's `awaitClose` can run after the new connection's `onOpen`; a plain `current = null` would then make the next `pong` fail.

In the ViewModel the collector is the single writer:

```kotlin
socket.connect().collect { event ->
    heartbeat.send(Unit)
    when (event) {
        SocketEvent.Open -> {
            opened = true
            _state.update { it.copy(status = ConnectionStatus.Connected) }
        }
        is SocketEvent.Message -> onText(event.text)
        is SocketEvent.Closed -> Unit
        is SocketEvent.Failed -> Unit
    }
}

private fun onText(text: String) {
    if (text == PING) {
        socket.send(PONG)
        return
    }
    val event = parseEvent(text) ?: return
    _state.update { it.copy(events = (listOf(event) + it.events).take(MAX_EVENTS), lastEventAt = event.at) }
}
```

`listOf(event) + it.events` is a new list every time; the previous state keeps its own. `take(MAX_EVENTS)` keeps the screen at 50 events, so a feed that runs for a day does not grow a list of 43 000 items. Copying 50 references per event is nothing; if the list were thousands long and events came many times per second, a persistent list would be the next step, not a `MutableList`.

### The tests

- `events appear newest first, in the order they arrived`: three messages, `eventIds == [3, 2, 1]`, `lastEventAt` is the third event's time.
- `events after a reconnect continue the same list`: two events, `close(1012)`, the reconnect, a third event on the second connection, `[3, 2, 1]`.
- `an earlier state is not changed by a later event`: keep `state.value` after the first event; after the second, that old value still has one event. With a shared `MutableList` put back in place of the new list, it fails with `expected:<[1]> but was:<[2, 1]>`, and `the screen keeps the newest 50 events` fails with `expected:<50> but was:<60>`.
- `the screen keeps the newest 50 events`: 60 messages, 50 kept, ids 59 down to 10.
- In `OkHttpDispatchSocketTest`, against a MockWebServer that answers `withWebSocketUpgrade`: `open and then a message arrive, in that order` (`take(2).toList()` is `[Open, Message(json)]`), `a close from the server ends the flow with its code and reason` (`toList()` is `[Open, Closed(1012, "service restart")]`), and `send reaches the server on the open connection` (the server echoes, `first { it is Message }` is `Message("echo:pong")`). These run in `runBlocking` with a real `withTimeout(5_000)`. Inside `runTest` the timeout would count virtual time, the scheduler would jump to it at once because nothing else is scheduled, and the test would fail before the socket answered.

## Fix 3: answer the heartbeat, and notice silence

### The problem

The server sends the text `ping` and closes with `1011` if no `pong` arrives in 3 seconds. The exercise's `onMessage` runs `parseEvent("ping")`, gets null, and returns. Every connection dies at about 18 seconds. The second half of the problem has no code to show: when the server stops sending, nothing in the exercise ever runs again. OkHttp's `onFailure` fires when the TCP connection is reset; it does not fire when the other side simply goes quiet, and on mobile networks a connection can be dead for minutes before the OS notices. The status said "Connected" for the whole 20 second stall.

### The fix

The `pong` is two lines in `onText` (shown under fix 2). The watchdog is the rest of `serveOneConnection()`:

```kotlin
private suspend fun serveOneConnection(): Boolean = coroutineScope {
    var opened = false
    val heartbeat = Channel<Unit>(Channel.CONFLATED)
    val collector = launch {
        try {
            socket.connect().collect { event ->
                heartbeat.send(Unit)
                // ... handle the event (fix 2)
            }
        } finally {
            heartbeat.close()
        }
    }
    while (true) {
        val beat = withTimeoutOrNull(SILENCE_LIMIT_MS) { heartbeat.receiveCatching() }
        if (beat == null) {
            _state.update { it.copy(status = ConnectionStatus.Lost) }
            collector.cancel()
            break
        }
        if (beat.isClosed) break
    }
    opened
}
```

Two children of one `coroutineScope`. The collector turns every event, of any kind, into one beat on a conflated channel (conflated because the watchdog only needs to know that something arrived, not how many things). The scope body is the watchdog: it waits for the next beat for at most 10 seconds. Three ways out:

1. A beat arrives: loop, and the 10 seconds start again. This is the "restarted on each message" part; `withTimeoutOrNull` is a fresh timer every iteration.
2. `null`: nothing for 10 seconds. Set `Lost`, cancel the collector (which cancels the flow, which runs `awaitClose`, which cancels the OkHttp socket), leave the loop. `coroutineScope` waits for the collector to finish and returns `opened`, and the reconnect loop takes over with a 1 second wait.
3. A closed result: the collector ended on its own (the server closed or failed) and ran its `finally`. Leave the loop; the reconnect loop takes over.

Why the server's `ping` counts as a beat: the watchdog asks "is the connection alive", not "is the feed busy". A quiet feed with a working heartbeat is healthy; a feed with no heartbeat and no events for 10 seconds is dead, whatever the socket object says. The server pings every 15 seconds, which is longer than the 10 second limit, so a connection with no events would be dropped by the watchdog before the ping; with the fake sending an event every 2 seconds that never happens, and a production client would set the limit from the server's heartbeat interval (for a 15 second ping, something like 35 seconds).

Why `Lost` is visible only for an instant: the watchdog sets it, cancels the connection, and the loop sets `Reconnecting(1)` in the same virtual instant. On a device it shows for one frame. It is still in the state because it is the honest description of what happened (the connection did not close, it died), and because the test can see it in a collected list of states.

### The tests

- `a ping is answered with pong and is not shown as an event`: `socket.sent == ["pong"]`, no events, still `Connected`. Without `socket.send(PONG)` it fails with `expected:<[pong]> but was:<[]>`.
- `ten seconds without any message shows connection lost, drops the socket and reconnects`: an event at 0; `advanceTimeBy(10_000)` (which runs tasks before 10 000, not at it) still shows `Connected` and an open connection; `runCurrent()` runs the timer: the collected states contain `Lost`, `currentEnded` is true, the status is `Reconnecting(1)`, the event list is kept; one second later the second `connect()` happens at `currentTime == 11_000L`.
- `any message within ten seconds restarts the watchdog`: `Open` at 0, `ping` at 9 seconds, still `Connected` at 18 seconds, dropped at 19.
- With `SILENCE_LIMIT_MS` set so large the watchdog never fires, both silence tests fail (`assertTrue(socket.currentEnded)`); nothing else changes, which shows the watchdog is separate from the rest of the loop.

How time is driven in this file, and why it differs from 06 and 08: the ViewModel always has a timer armed (a watchdog while connected, a `delay` while waiting). `advanceUntilIdle()` would run the watchdog, then the wait, then the next watchdog, for ever. So the tests say exactly how far to move the clock (`advance(ms)` is `advanceTimeBy(ms)` then `runCurrent()`), and read `currentTime` to prove when things happened. And because `runTest` waits for the scheduler to go quiet at the end, every test clears the ViewModel through a `ViewModelStore` in a `finally` (the `feedTest` helper). That is also the one true test of `viewModelScope`: cleared means stopped.

## Common mistakes the review would have marked

1. Reconnecting from `onClosed` and `onFailure` by calling `connect()` again. It works for the first drop. There is no wait, so a restarting server gets a request per client per second, and a failure that is immediate (no network) becomes a tight loop on an OkHttp thread.
2. A fixed wait, or a backoff that never resets. The first hits the server; the second makes a healthy connection that drops once wait 30 seconds the next time, for no reason.
3. `Thread.sleep`, `Handler.postDelayed` or a `Timer` for the wait or the watchdog. None of them run in virtual time, so none of them can be tested without waiting, and the first one blocks a thread.
4. Keeping the `WebSocketListener` in the ViewModel and "fixing" the threading with `synchronized` or a `CopyOnWriteArrayList`. The list no longer crashes, and UI state is still written from an OkHttp thread, and a state that was emitted is still changed later.
5. `withContext(Dispatchers.Main)` inside `onMessage`. The listener now launches coroutines of its own, outside any scope, from a thread the ViewModel does not own. The boundary should be one `trySend`.
6. `callbackFlow` without `awaitClose`. It throws at runtime (`IllegalStateException: 'awaitClose { yourCallbackOrListener.cancel() }' should be used`). And `awaitClose` without cancelling the socket: the collector stops, the socket lives on, and the next connection makes two.
7. Not answering the server's close in `onClosing`. The connection ends as `Failed(EOFException)` instead of `Closed(1012, ...)`, the second socket test fails, and the reason the server gave is lost.
8. A watchdog that only shows "Connection lost" and leaves the dead socket in place. The user reads the status and waits; nothing reconnects until the server happens to close the TCP connection, which may be never.
9. A watchdog that only counts events, so a quiet feed with a working heartbeat is dropped every 10 seconds. Any message is a beat.
10. `advanceUntilIdle()` anywhere in `FeedViewModelTest`. The test hangs. The same happens to a test that does not clear the ViewModel at the end: `runTest` waits for a scheduler that is never quiet.
11. `runTest` with `withTimeout` around a real socket. The timeout is virtual and fires at once. Real time needs `runBlocking`.
12. A fake socket built on one `MutableSharedFlow` for all connections. The test cannot tell the second connection from the first, cannot see that the first was cancelled, and an `emit` before the ViewModel subscribes is lost. One channel per `connect()`.
13. Not breaking each fix once. The rubric asks for it, and the failures above (`Reconnecting(1)` for `(2)`, `[2, 1]` for `[1]`, `[]` for `[pong]`) are what you should see.

## What the rubric would say

| Dimension | Score | Why |
|---|---|---|
| Correctness | 5 | Every line of the behaviour contract has a test that fails without it; the feed survives the restart, the ping and the stall against the fake. |
| Architecture and boundaries | 5 | The ViewModel talks to `DispatchSocket` and never sees OkHttp; the listener only forwards; one loop job in `viewModelScope` owns the connection; every event is handled on the main thread; `backoffMs`, `parseEvent` and `statusText` are pure. |
| Code quality and idiom | 5 | `callbackFlow` with `awaitClose` and an unlimited buffer; one `Job`, cancelled on `reconnectNow()` and with the ViewModel; `delay` and `withTimeoutOrNull` for time; a new list per state. |
| Tests | 5 | A fake socket with one channel per connection that records `sent`; `currentTime` for the backoff; a collected state list for `Lost`; `ViewModelStore.clear()` at the end of every test; real sockets only in `OkHttpDispatchSocketTest`; each test was broken once and the failures are written down. |
| Communication | 5 | `NOTES.md` points at the `trySend` line as the boundary, gives the backoff numbers, the cap and the reset, and says what a reconnect loses and how a server replays from the last id. |

Total 25 of 25.
