# Assignment 07: what you will learn

**Overall level: Intermediate to Advanced.** This is the level expected of a Senior Android engineer who is handed a screen that "feels slow" and can say, within an hour and with numbers, what is slow, why, and what the fix costs. A Staff engineer is expected to explain the difference between work that is too slow and work that is done too often, and to pick the tool for each.

Scale used in this program:

| Level | Meaning |
|---|---|
| Beginner | You know the language and the framework. You can follow instructions and make a change in a small codebase. |
| Intermediate | You can build a feature end to end (UI, state, data) and write basic tests for it. Mid-level engineer. |
| Advanced | You can take a feature that works on a good day and make it safe on a bad day: failures, timeouts, cancellation, untrusted input. You test each failure path. Senior engineer. |
| Expert | You design the boundary before the code, name the trade-offs, and your design note would still be right when the libraries change. Staff engineer. |

## What you will learn

Each item says what the skill is, which fix in the README teaches it, and its level.

1. **Seeing work inside composition.** A composable body runs on every recomposition. Anything in it that is not building UI (a query, a sort, a sum over 3,000 items) runs again every time any state it reads changes. You learn to read a composable and point at the line that should not be there. Fix 1. Intermediate.
2. **Main-safety.** A function that blocks (a database query, a file read, `Thread.sleep`) must be called on a background dispatcher, and the caller must know that. You learn where the `withContext(io)` goes and why the dispatcher is a constructor parameter. Fix 1. Intermediate.
3. **The ViewModel owns derived state.** `items` and `footer` are computed once, when the inputs change, and the screen only reads them. The composable becomes a function of `UiState` and nothing else. Fix 1. Intermediate.
4. **Debounce and cancellation are two different tools.** Debounce reduces how often work starts: wait until the input stops changing. Cancellation stops work that has already started and is no longer wanted. Typing fast needs the first; a slow query needs the second; a search field needs both. Fix 2. Advanced.
5. **Testing a flow pipeline in virtual time.** `advanceTimeBy`, `runCurrent` and `currentTime` let you assert "no query before 300 ms, one query at 300 ms" without waiting. A fake with `delay` lets you hold a query open and prove that its result is dropped when a newer one arrives. Fix 2. Advanced.
6. **Stability and skipping in Compose.** Why a `class` with `var` fields is unstable, what `key` and `contentType` do for a `LazyColumn`, and what changes when the model becomes an immutable `data class`. Fix 3. Advanced.
7. **Measuring instead of guessing.** Taking a recomposition count before and after a change with the Layout Inspector, or reading a Compose compiler report, and writing down the number. The habit of not calling something "faster" without a measurement. Fix 3 and deliverable 3. Advanced to Expert.

## Where this sits in the program

| Assignment | Area | Level |
|---|---|---|
| 01 | Debugging | Intermediate |
| 02 | Enhancement | Intermediate |
| 03 | Code smells | Intermediate to Advanced |
| 04 | Architecture | Advanced |
| 05 | AI integration | Intermediate to Advanced |
| 06 | Testing | Intermediate to Advanced |
| 07 | Performance | Intermediate to Advanced (this one) |
| 08 to 10 | Concurrency, WebSocket, GraphQL | Intermediate to Advanced |
| 11 | Code review | Advanced |
| 12 | Take-home simulation | Advanced to Expert |

Assignment 06 taught you to inject a dispatcher and control coroutine time in a test. This one uses both from the first fix: the query runs on the injected dispatcher, and the debounce is tested with virtual time.

## How to know you have learned it

You can look at a composable and say which lines do work that does not belong in composition, and where that work should go. You can explain debounce and cancellation in one sentence each and say which one fixes which symptom. You have one recomposition count from before your change and one from after, and you can say which tool gave you each number.
