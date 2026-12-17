# Assignment 05: what you will learn

**Overall level: Intermediate to Advanced.** This is the level expected of a Senior Android engineer who owns a feature that calls an AI service: the feature works on a good day, and this assignment makes it safe on a bad day. A Staff engineer is expected to do the same and explain the trust boundary in plain words, which is what `NOTES.md` asks for.

Scale used in this program:

| Level | Meaning |
|---|---|
| Beginner | You know the language and the framework. You can follow instructions and make a change in a small codebase. |
| Intermediate | You can build a feature end to end (UI, state, data) and write basic tests for it. Mid-level engineer. |
| Advanced | You can take a feature that works on a good day and make it safe on a bad day: failures, timeouts, cancellation, untrusted input. You test each failure path. Senior engineer. |
| Expert | You design the boundary before the code, name the trade-offs, and your design note would still be right when the libraries change. Staff engineer. |

## What you will learn

Each item says what the skill is, which fix in the README teaches it, and its level.

1. **Treating model output as untrusted input.** Decoding the model's text with a typed decode inside a `try`, returning a typed failure instead of crashing, and testing it with a cut-off body and a wrong-shape body. Fix 1. Advanced.
2. **Limiting what the model can make the app do (an action allowlist).** Only `add_part` is executed; everything else is counted and ignored. This is "Excessive Agency" and "Improper Output Handling" from the OWASP Top 10 for LLM applications. The Injection sample shows why: the model obeyed an instruction it found inside the note. Fix 1. Advanced.
3. **Retry with `delay`, not `Thread.sleep`.** Reading the `Retry-After` header, waiting with coroutine `delay` so the wait can be cancelled and runs on virtual time in tests, and capping the number of retries. Fix 2. Intermediate to Advanced.
4. **Redacting personal data before it leaves the device.** A pure function that replaces phone numbers and emails, and a test that reads the recorded request from MockWebServer to prove the data never left. Fix 3. Intermediate.
5. **Pure functions for rules.** Putting redaction and the allowlist in `Rules.kt` with no HTTP and no Compose in them, so each has a five-line test. Fixes 1 and 3. Intermediate.
6. **Testing an HTTP client with MockWebServer.** Enqueuing a `429` with a header, a cut-off body, and a normal body, and asserting on `takeRequest()`. Deliverable 2. Intermediate to Advanced.
7. **Explaining a trust boundary in plain words.** Saying what is trusted, what is not, where each check lives, and what you would log. `NOTES.md`. Advanced to Expert.

## Where this sits in the program

| Assignment | Area | Level |
|---|---|---|
| 01 | Debugging | Intermediate |
| 02 | Enhancement | Intermediate |
| 03 | Code smells | Intermediate to Advanced |
| 04 | Architecture | Advanced |
| 05 | AI integration | Intermediate to Advanced (this one) |
| 06 to 10 | Testing, performance, concurrency, WebSocket, GraphQL | Intermediate to Advanced |
| 11 | Code review | Advanced |
| 12 | Take-home simulation | Advanced to Expert |

From this assignment on, every assignment is small: one screen, about 300 lines, three fixes, three hours. The depth is in doing three things well and being able to explain them.

## How to know you have learned it

You can explain, without notes, why each of the three fixes was needed and what test would catch its return. You can say in one sentence each what prompt injection, improper output handling and excessive agency mean, using this app as the example. That is what `INTERVIEW.md` checks after grading.
