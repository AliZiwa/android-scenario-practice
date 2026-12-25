# Notes: assignment 09 (model answers)

These are the answers the review expected. Each one is short on purpose.

## 1. Why must the WebSocket listener never touch UI state directly, and what carries events across the thread boundary in your code?

OkHttp calls `onMessage` on the thread that reads the socket, one thread per connection. The exercise did `events.add(0, event)` there, on the same `MutableList` that `UiState.events` pointed at and that Compose iterated on the main thread. Two sockets after a double tap meant two threads adding to one `ArrayList`, which gives a mixed order on a good day and `ConcurrentModificationException` on a bad one. Compose also assumes a state value never changes after it was emitted.

In my code the boundary is one line: `trySend(...)` in each callback of the listener inside `OkHttpDispatchSocket.connect()`. The `callbackFlow` channel carries the `SocketEvent` to the collector in `FeedViewModel.serveOneConnection()`, which runs in `viewModelScope` on the main thread and is the only writer of `_state`. Each state gets a new list (`listOf(event) + it.events`). If the collector were slower than the server, the channel would hold the backlog: I set `buffer(Channel.UNLIMITED)` so nothing is dropped; the default buffer of 64 would make `trySend` fail silently on the 65th message.

## 2. Describe your backoff: the numbers, the cap, when it resets, and why not a fixed 1 second retry.

Waits of 1, 2, 4, 8, 16 seconds, then 30 seconds for every attempt after that (`backoffMs(failures)` is `1000 shl failures`, capped). A failure is a connection that ended without ever opening. When a connection opens, the count goes back to 0, so the wait after a connection that worked and then dropped is 1 second. The status line counts the wait down one second at a time, and "Reconnect now" skips it.

A fixed 1 second retry hits a restarting server with one request per second per client; with ten thousand clients that is the restart that never finishes. On a phone with no network it keeps the radio awake for nothing. Doubling spreads the clients out and lets the phone sleep; the cap keeps the worst case at 30 seconds, which is still a fast recovery for a feed.

Test I broke on purpose: replaced `backoffMs(failures)` with `1_000L` and `after a failure the app reconnects, and the waits grow 1, 2, 4 seconds` failed with `Reconnecting(1)` where it expected `Reconnecting(2)`. Deleted `if (opened) failures = 0` and `a connection that opened resets the backoff` failed with `Reconnecting(4)` instead of `Reconnecting(1)`.

## 3. What happens to events sent by the server while the app was reconnecting, and how would a production system close that gap?

They are gone. A WebSocket has no memory: the server writes to the connection it has, and while the app is in "Reconnecting in 4 s" there is none. In this app the user sees the list continue after the reconnect and nothing says that events are missing; with the fake the ids happen to be continuous because it only counts what it sends, but a real server would show a jump from `#12` to `#17`.

To close the gap the client has to say where it was and the server has to keep a short history. The client sends the id of the last event it saw when it connects, for example as a query parameter `?after=12` or as a first message; the server replays everything after it from a ring buffer or a log and then switches to live. If the gap is longer than what the server keeps, the server says so and the client does a normal HTTP fetch of the current state before going live again. The UI should show "Reconnecting" while the gap is open and "Catching up" during the replay, so the user does not act on a feed that is behind.

## Not finished

Nothing missing. Two things left out on purpose: no jitter on the backoff (a production client adds a random part so clients that lost the same server do not all come back in the same second), and no `pingInterval` on the `OkHttpClient` (OkHttp can send protocol-level pings itself; the exercise's server speaks an application-level `ping`, which is also what most feed services do, so the app answers that one).
