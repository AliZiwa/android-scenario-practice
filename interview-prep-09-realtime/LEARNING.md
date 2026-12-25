# Assignment 09: what you will learn

**Overall level: Intermediate to Advanced.** This is the level expected of a Senior Android engineer who can keep a long-lived connection alive on a phone: it reconnects on its own, it notices when the other side has gone quiet, and nothing it receives on a background thread ever touches the UI directly. A Staff engineer is expected to explain, in plain words, where the thread boundary is in the code, why the backoff has the shape it has, and what a reconnect loses.

Scale used in this program:

| Level | Meaning |
|---|---|
| Beginner | You know the language and the framework. You can follow instructions and make a change in a small codebase. |
| Intermediate | You can build a feature end to end (UI, state, data) and write basic tests for it. Mid-level engineer. |
| Advanced | You can take a feature that works on a good day and make it safe on a bad day: failures, timeouts, cancellation, untrusted input. You test each failure path. Senior engineer. |
| Expert | You design the boundary before the code, name the trade-offs, and your design note would still be right when the libraries change. Staff engineer. |

## What you will learn

Each item says what the skill is, which fix in the README teaches it, and its level.

1. **A WebSocket is a callback API on someone else's thread.** OkHttp calls `onOpen`, `onMessage`, `onClosed` and `onFailure` on its own threads, in an order the app does not control. You learn to read a `WebSocketListener` and ask, for each callback, which thread runs it and what it is allowed to touch. Fix 2. Intermediate.
2. **`callbackFlow` as the thread boundary.** Every callback becomes one `trySend` into a channel; the collector, on the main thread, is the only place that acts on the events; `awaitClose` is where the socket is released. One flow per connection, with a clear end (`Closed` or `Failed`, then completion). Fix 2. Intermediate to Advanced.
3. **An interface at the network edge.** `DispatchSocket` with `connect(): Flow<SocketEvent>` and `send(text)`. The ViewModel never sees OkHttp, and a test fake is a channel the test pushes into. Fix 2. Intermediate.
4. **Immutable state across threads.** Why a `MutableList` shared between a listener thread and Compose is a crash waiting for a busy moment, and why a new list per state costs nothing at this size. Fix 2. Intermediate.
5. **Exponential backoff, and a loop that owns itself.** Connect, serve, wait, repeat, in one `Job`. Waits that double (1, 2, 4, 8, 16, 30 seconds), reset when a connection opens, shown on screen as a countdown. Why a fixed 1 second retry is wrong for the server and for the battery. Fix 1. Advanced.
6. **A heartbeat and a watchdog.** Why a TCP connection can be dead for minutes without any callback, why servers send `ping`, and how a `delay`-based watchdog that restarts on every event turns silence into a status and a reconnect. `withTimeoutOrNull` around "the next event" as the simplest shape. Fix 3. Advanced.
7. **Testing a connection that never rests.** A ViewModel with a watchdog is never idle, so `advanceUntilIdle()` never returns. You learn to drive time with `advanceTimeBy` and `runCurrent`, to read `currentTime` as the proof of a wait, to collect states to catch a status that is replaced in the same instant, and to clear the ViewModel at the end of every test so no timer is left behind. Fixes 1 to 3. Advanced to Expert.
8. **Knowing what a reconnect loses.** Events sent while the app was waiting are gone. You learn to say so, and to name what a production system does about it (sequence numbers and a resume request, or a catch-up fetch on reconnect). `NOTES.md` question 3. Expert.

## Where this sits in the program

| Assignment | Area | Level |
|---|---|---|
| 01 | Debugging | Intermediate |
| 02 | Enhancement | Intermediate |
| 03 | Code smells | Intermediate to Advanced |
| 04 | Architecture | Advanced |
| 05 | AI integration | Intermediate to Advanced |
| 06 | Testing | Intermediate to Advanced |
| 07 | Performance | Intermediate to Advanced |
| 08 | Concurrency | Intermediate to Advanced |
| 09 | Real-time (WebSocket) | Intermediate to Advanced (this one) |
| 10 | GraphQL | Intermediate to Advanced |
| 11 | Code review | Advanced |
| 12 | Take-home simulation | Advanced to Expert |

Assignment 06 taught you to inject a dispatcher and a ticker so a test controls time. Assignment 08 taught you who owns a coroutine and what cancels what. This one puts both to work on a connection that must live for hours: the coroutine tree is one loop with one connection inside it, and every timer in it is driven by virtual time in the tests.

## How to know you have learned it

You can point at the one line in your code where events cross from an OkHttp thread to the main thread. You can say the backoff numbers, the cap and the reset rule from memory, and why each one is there. You can explain why a dead connection needs a watchdog and not just `onFailure`. You have seen `currentTime` say 1000, 3000 and 7000 at the three reconnects, and you have broken each of your tests once and watched it fail.
