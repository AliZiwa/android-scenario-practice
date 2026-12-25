# Assignment 12: what you will learn

**Overall level: Advanced to Expert.** This is the level expected of a Senior Android engineer who is handed a spec and three hours and comes back with something a team could ship the first slice of: a working list, a tested state machine for the one hard interaction, and notes that say what is missing. A Staff engineer is expected to make the order of work visible (the list before the swap, the rules before the ViewModel), to keep the optimistic update out of the coroutine code, and to write the notes a reviewer wanted to read.

Scale used in this program:

| Level | Meaning |
|---|---|
| Beginner | You know the language and the framework. You can follow instructions and make a change in a small codebase. |
| Intermediate | You can build a feature end to end (UI, state, data) and write basic tests for it. Mid-level engineer. |
| Advanced | You can take a feature that works on a good day and make it safe on a bad day: failures, timeouts, cancellation, untrusted input. You test each failure path. Senior engineer. |
| Expert | You design the boundary before the code, name the trade-offs, and your design note would still be right when the libraries change. Staff engineer. |

## What you will learn

Each item says what the skill is, which step of the build order in the README teaches it, and its level.

1. **Reading a spec and a fake before writing code.** The fake service is the contract: 800 ms, `S-5` answers `409`, the offline header fails at once, a reload forgets swaps. Twenty minutes of reading saves an hour of surprises. Step 1. Intermediate.
2. **Choosing what to build first under a timebox.** The list with loading, error and Retry is a complete, testable slice on its own. The swap is the risky part and comes second, after the slice that proves the wiring works. Steps 2 and 3. Advanced.
3. **One `UiState` with a sealed list state and a row state.** Loading, failed and ready cannot overlap when they are one sealed type. A row that is not swappable, available, editing or requested cannot be two of those at once. Step 2. Intermediate to Advanced.
4. **The optimistic update as a pure state transition.** `markRequested(rows, id)` and `rollback(rows, id, message)` are functions from a list to a list. They have no coroutine, no dispatcher and no API in them, so they are tested with plain values, and the ViewModel becomes a thin layer that calls them before and after one API call. Step 3. Advanced.
5. **The state is the guard.** A second Send while a swap is in flight finds the row in the requested state and does nothing. No `isSending` flag, no lock. The same lesson as assignment 08's one `Job`, applied to a per-row interaction. Step 3. Advanced.
6. **A rollback that checks before it writes.** The answer to a swap can arrive after the list was reloaded. `rollback` changes the row only if it is still in the requested state. You learn to ask, for every late write into state, "is the state still the one I think it is?". Step 3. Advanced to Expert.
7. **Testing an optimistic update in virtual time.** With a `StandardTestDispatcher` nothing runs until the test says so, so `state.value` right after `send(id)` is the optimistic state, and `state.value` after `advanceUntilIdle()` is the confirmed or rolled-back state. The fake records calls, so "no duplicate" is a count. Step 4. Advanced.
8. **Writing the notes a reviewer reads first.** What you built first and why; where the one risky piece of logic lives; what is missing and what would be next. Honest and short. A note that says "no test for the switch" is worth more than a hidden gap. Step 5. Expert.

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
| 09 | WebSocket | Intermediate to Advanced |
| 10 | GraphQL | Intermediate to Advanced |
| 11 | Code review | Advanced |
| 12 | Take-home simulation | Advanced to Expert (this one) |

Everything before this was a repair under instruction. This one is the whole job in miniature: read, decide, build, test, write it down, stop on time. The skills from 06 (injected dispatcher, virtual time), 08 (one `Job`, failure as a value, a state per section) and 04 (where state lives) are all used, and none of them is named in the spec.

## How to know you have learned it

You can take a one-page spec and say, before writing code, which slice you build first and which test proves it. You can write the optimistic update and its rollback as two functions with no coroutine in them, and test them with five lines each. You can read `state.value` before and after `advanceUntilIdle()` and say what each one means. You stopped at three hours and your notes say what is missing.
