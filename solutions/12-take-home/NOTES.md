# Notes: assignment 12 (model answers)

These are the notes the review expected. Each one is short on purpose. A take-home reviewer reads this file and the tests before the code, so it says what was built, where the one risky piece of logic is, and what is missing.

## 1. What did you build first and why?

The list, end to end, before any swap code: `UiState` with a sealed `RosterList` (`Loading`, `Failed`, `Ready`), `load()` in the ViewModel, the screen with "Loading...", the message with Retry, and the rows without buttons, wired in `MainActivity`. With the two load tests. That slice proves the wiring (factory, dispatcher, fake, state flow) and is something a user could look at. The swap is the risky part, so it came second, on top of a slice that already worked.

Before the swap went into the ViewModel, its transitions went into `RosterRules.kt` with their own tests, because a list-to-list function is faster to get right than a coroutine. With two hours instead of three I would have cut the "Simulate offline" switch and the no-connection rollback, and said so here.

## 2. Where does the optimistic update live and how does rollback work?

In `RosterRules.kt`, as two functions over `List<ShiftRow>`: `markRequested(id)` moves a row whose field is open to `SwapState.Requested`, and `rollback(id, message)` moves a row that is `Requested` back to `Available` with the message. Neither knows about coroutines or the API. `send(id)` in the ViewModel calls `markRequested` before it launches the call, so the screen shows "Swap requested" before any time passes, and calls `rollback` after the call when `SwapResult.rollbackMessage()` is not null.

`rollback` checks that the row is still `Requested` before it writes. If the list was reloaded while the call was in flight, the row is `Available` again and the late answer changes nothing. A second Send during a swap is stopped by the state itself: `send` returns unless the row is `Editing`, and the first Send already moved it to `Requested`. There is no `isSending` flag.

## 3. What did you leave out because of the timebox, and what would be next?

Left out, most important first:

1. No way to close the inline field without sending. Once you tap "Request swap" the field stays open. A Cancel button is five lines; I would ask the product owner whether a tap outside the row should close it instead.
2. After a successful swap and a reload, the row is swappable again, because the service (and the fake) does not return a swap status. "Swap requested" lives only in this screen's state. The next step is a `status` field on `Shift` from the service; until then the optimistic state is lost on Retry and on process death.
3. No test for `HttpRosterApi`. It is the same shape as the tested clients in assignments 06 and 08 and was given as complete, so I spent the time on the ViewModel tests.
4. `THIS_WEEK` is a constant. Picking the week from a `Clock` is out of scope in the spec.

The one thing I would ask before doing anything else: what should happen to a "Swap requested" row when the colleague answers? That decides whether the status belongs in the shift or in a separate request object.

## Not finished

Nothing from the spec is missing. The ten ViewModel tests and the eleven rules tests pass in virtual time. Each test was broken once; the list of what breaks what is in `SOLUTION.md`.
