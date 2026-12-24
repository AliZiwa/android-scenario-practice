# Assignment 06: what you will learn

**Overall level: Intermediate to Advanced.** This is the level expected of a Senior Android engineer who owns a feature and its tests: the tests run fast, they fail when the feature breaks, and nothing in them depends on the machine they run on. A Staff engineer is expected to explain, in plain words, which dependency each test controls and why.

Scale used in this program:

| Level | Meaning |
|---|---|
| Beginner | You know the language and the framework. You can follow instructions and make a change in a small codebase. |
| Intermediate | You can build a feature end to end (UI, state, data) and write basic tests for it. Mid-level engineer. |
| Advanced | You can take a feature that works on a good day and make it safe on a bad day: failures, timeouts, cancellation, untrusted input. You test each failure path. Senior engineer. |
| Expert | You design the boundary before the code, name the trade-offs, and your design note would still be right when the libraries change. Staff engineer. |

## What you will learn

Each item says what the skill is, which fix in the README teaches it, and its level.

1. **Seeing a hidden dependency.** A class that builds its own network client or picks its own thread cannot be tested without the real thing. You learn to spot `OkHttpClient(...)`, `Dispatchers.IO` and `System.currentTimeMillis()` inside a class as the reason a test needs `Thread.sleep`. Fix 1. Intermediate.
2. **Constructor injection by hand.** Passing dependencies in through the constructor with defaults, and wiring the real ones in one place (`MainActivity`). No framework. Fix 1. Intermediate.
3. **Two kinds of time, two tools.** Coroutine time (`delay`) is controlled by a test dispatcher and its scheduler. Wall-clock time ("3 minutes ago") is controlled by an injected `java.time.Clock`. `Thread.sleep` controls neither. Fixes 2 and 3. Advanced.
4. **A pure function for text rules.** Moving `ageText` into a function of two `Instant` values, and testing it at every boundary with one assert per case. Fix 2. Intermediate.
5. **Controlling a periodic loop from a test.** Why `while (true) { delay(...) }` inside `viewModelScope` makes `advanceUntilIdle()` never return, and how an injected `Flow<Unit>` ticker lets the test say exactly when a refresh happens. Fix 3. Advanced.
6. **One job for one loop.** Keeping a `Job`, cancelling it before starting the next, and testing that the old loop is dead by counting requests. Fix 3. Advanced.
7. **Knowing a test is real.** Breaking the behaviour on purpose and watching the test fail before you trust it. Spotting a tautology (a test that asserts the default state) and a copied formula (a test that recomputes the expected value with the same bug). Deliverable 2. Advanced to Expert.

## Where this sits in the program

| Assignment | Area | Level |
|---|---|---|
| 01 | Debugging | Intermediate |
| 02 | Enhancement | Intermediate |
| 03 | Code smells | Intermediate to Advanced |
| 04 | Architecture | Advanced |
| 05 | AI integration | Intermediate to Advanced |
| 06 | Testing | Intermediate to Advanced (this one) |
| 07 to 10 | Performance, concurrency, WebSocket, GraphQL | Intermediate to Advanced |
| 11 | Code review | Advanced |
| 12 | Take-home simulation | Advanced to Expert |

Assignment 05 taught you to test a client against MockWebServer. This one turns the question around: the client is fine, and the ViewModel is the thing that cannot be tested until you change it.

## How to know you have learned it

You can look at any class and say, without running it, which of its dependencies a test would need to replace and how you would pass the replacement in. You can say in one sentence each what a test dispatcher controls and what a `Clock` controls. You have broken each of your own tests once and seen it fail.
