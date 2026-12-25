# Assignment 08: what you will learn

**Overall level: Intermediate to Advanced.** This is the level expected of a Senior Android engineer who can look at a ViewModel and say which coroutines it owns, when each one ends, and what happens to the others when one fails. A Staff engineer is expected to explain, in plain words, why an expected failure should be a value and not an exception, and to know when the default rules of structured concurrency help and when they get in the way.

Scale used in this program:

| Level | Meaning |
|---|---|
| Beginner | You know the language and the framework. You can follow instructions and make a change in a small codebase. |
| Intermediate | You can build a feature end to end (UI, state, data) and write basic tests for it. Mid-level engineer. |
| Advanced | You can take a feature that works on a good day and make it safe on a bad day: failures, timeouts, cancellation, untrusted input. You test each failure path. Senior engineer. |
| Expert | You design the boundary before the code, name the trade-offs, and your design note would still be right when the libraries change. Staff engineer. |

## What you will learn

Each item says what the skill is, which fix in the README teaches it, and its level.

1. **Seeing sequential code that should be parallel.** Three independent calls written one under the other run one after the other. You learn to read a `suspend` function and ask, for each call, whether the next one needs its answer. Fix 1. Intermediate.
2. **Parallel decomposition inside one scope.** `coroutineScope` with one child per call: the children start together, the scope returns when the last one is done, and the load takes as long as the slowest call instead of the sum. `async`/`await` when you need the values together, `launch` when each result has its own place to go. Fix 1. Intermediate to Advanced.
3. **Structured concurrency, the rules.** A coroutine has a parent. Cancelling the parent cancels the children. A child that throws cancels its parent and its siblings. You learn these three rules by seeing each one happen: the second rule is what fix 3 uses on purpose, the third is what fix 2 has to avoid. Fixes 2 and 3. Advanced.
4. **An expected failure is a value.** A 503 from the weather service is not a bug; it is one of the things the service says. A sealed result (`Ok`, `ServerError`, `NoConnection`) carries it from the API to the screen without a `throw`, a `catch` or a `supervisorScope`. You learn when `supervisorScope` is the right tool (children that can really throw) and when it only hides a design that throws for normal cases. Fix 2. Advanced.
5. **A state per section.** UI state that can be partly ready and partly failed. `Loading`, `Ready(value)` and `Failed(message)` per section, and a composable that draws one section without knowing about the others. Fix 2. Intermediate.
6. **One job per piece of work, and an owner for every coroutine.** Why `GlobalScope` is wrong even when it seems to work (nobody cancels it, it outlives the screen), why a `var` flag shared between threads is not a lock, and how `loadJob?.cancel()` before `launch` turns "ignore the second tap" into "replace the load" with no flag at all. Fix 3. Advanced.
7. **Testing concurrency without waiting.** A fake API whose functions `delay` in virtual time and record which calls started and which finished. `currentTime` as the proof that calls ran in parallel. A collected list of states as the proof that a cancelled load never landed. `ViewModelStore.clear()` as the way to test `viewModelScope` without reaching into it. Fixes 1 to 3. Advanced to Expert.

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
| 08 | Concurrency | Intermediate to Advanced (this one) |
| 09 to 10 | WebSocket, GraphQL | Intermediate to Advanced |
| 11 | Code review | Advanced |
| 12 | Take-home simulation | Advanced to Expert |

Assignment 06 taught you to inject a dispatcher and control coroutine time in a test. Assignment 07 used cancellation once, through `collectLatest`. This one is about the coroutines themselves: who starts them, who owns them, how they end, and what one does to the others.

## How to know you have learned it

You can draw the coroutine tree of `BoardViewModel` on paper: one scope, one job per load, three children, and say what cancels what. You can say in one sentence why the weather 503 is a `Section.Failed` and not a `catch`. You have seen `currentTime` say 1800 before your fix and 600 after it, and you have broken each of your tests once and watched it fail.
