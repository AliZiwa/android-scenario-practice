# Assignment 05 solution: FieldNote

This folder is the exercise in `../../interview-prep-05-ai-integration` with the three fixes done, the tests written, and `NOTES.md` answered. Read the exercise README first. Try the exercise yourself before you read this.

## How to use this folder

1. Open `solutions/05-ai-integration` in Android Studio as the project root (not the repo root).
2. Run the unit tests: `./gradlew testDebugUnitTest`. All 21 tests pass (10 client, 5 ViewModel, 6 rules).
3. Run the app and tap the five sample notes. None of them crashes the app or changes the note.
4. To see a test catch its fix being removed: open `AssistantClient.kt`, change `MAX_RETRIES` to `1`, run the tests. `fix 2 - three 429s ...` fails. Change it back.

## What changed, file by file

| File | Change |
|---|---|
| `Rules.kt` (new) | Two pure functions: `allowActions` (the action allowlist) and `redact` (phone and email removal). No HTTP, no Compose. |
| `AssistantClient.kt` | Retry loop with `delay` and `Retry-After`. Two decodes inside `try`. Redaction before the request is built. Public constants for the messages so tests do not copy strings. |
| `SummaryViewModel.kt` | `UiState` gets `retrying` and `ignoredActions`. `applyAnswer` calls `allowActions` and no longer touches `note`. |
| `SummaryScreen.kt` | Shows "Assistant busy, retrying" and "Ignored N unsupported actions". |
| `AssistantClientTest.kt` | 8 new tests: 3 for fix 1, 4 for fix 2, 1 for fix 3. |
| `SummaryViewModelTest.kt` | 4 new tests: 2 for fix 1, 2 for fix 2. |
| `RulesTest.kt` (new) | 6 tests for the two pure functions. |
| `NOTES.md` | The three questions answered. |

Unchanged: `FakeAssistant.kt`, `Models.kt`, `SampleNotes.kt`, `MainActivity.kt`, all Gradle files.

## Fix 1: never crash on bad model output, only run `add_part`

### The problem

Two lines in the exercise trust the model.

1. `AssistantClient.attempt` decoded `reply.output` with no `try`. The TODO sample cuts the text in half, the decode throws `SerializationException`, the coroutine dies, the app crashes.
2. `SummaryViewModel.applyAnswer` had a `"clear_note" -> note = ""` branch. The Injection sample makes the model send `clear_note`, and the app did what the model said.

### The fix

In `AssistantClient.decode`:

```kotlin
val output = try {
    json.decodeFromString(ModelOutput.serializer(), reply.output)
} catch (e: SerializationException) {
    return Outcome.Failed(BAD_ANSWER_MESSAGE)
} catch (e: IllegalArgumentException) {
    return Outcome.Failed(BAD_ANSWER_MESSAGE)
}
```

Two exception types are caught because kotlinx.serialization throws `SerializationException` for text that is not JSON and `IllegalArgumentException` for JSON that does not fit the class (for example `{"summary": 5}`). Only the decode is inside the `try`. There is no catch-all `Exception` around the whole call, because that would also swallow cancellation and real bugs.

The service's own JSON gets the same treatment with a different message, `BAD_REPLY_MESSAGE`. The brief did not ask for it. It costs five lines and removes the last place the client could throw on a body.

In `Rules.kt`:

```kotlin
fun allowActions(actions: List<ModelAction>): AllowedActions {
    val parts = mutableListOf<String>()
    var ignored = 0
    for (action in actions) {
        when {
            action.type == ADD_PART && PART_NUMBER.matches(action.value) -> parts += action.value
            else -> ignored++
        }
    }
    return AllowedActions(parts = parts, ignored = ignored)
}
```

This is an allowlist: it names what is permitted and refuses everything else. The exercise code was a denylist in disguise: it named `clear_note` and reacted to it. A new bad action type would have passed through a denylist unnoticed. Here it falls into `else` and is counted.

The extra check, `PART_NUMBER.matches(action.value)`, is beyond the brief. Without it the model could put any text into the "Parts to bill" line, which a billing system downstream would read. With it, `add_part` with the value `rm -rf /` is ignored and counted like any other bad action.

In `SummaryViewModel.applyAnswer`, the `var note` and the loop are gone:

```kotlin
val allowed = allowActions(answer.output.actions)
_state.update {
    it.copy(loading = false, retrying = false, summary = answer.output.summary,
        parts = allowed.parts, ignoredActions = allowed.ignored, warnings = answer.warnings)
}
```

`note` is not in the `copy`. That is the whole protection: there is no line of code that moves data from the answer into the note.

### The tests

- `AssistantClientTest`: `fix 1 - cut-off model text gives a failure, not a crash` enqueues `serviceReply("""{"summary":"Serviced the roo""")`. `fix 1 - model text that is JSON of the wrong shape` enqueues `{"summary":5}`. On the exercise code both throw.
- `SummaryViewModelTest`: `fix 1 - clear_note is ignored and counted, the note is unchanged` enqueues an answer with `add_part` and `clear_note`, then asserts the note is unchanged, `parts == ["DCL-0007"]`, `ignoredActions == 1`. On the exercise code the note becomes empty.
- `RulesTest`: three tests with plain lists in and `AllowedActions` out.

## Fix 2: retry with `delay` and `Retry-After`

### The problem

`attempt` called `Thread.sleep(2_000)` on a `429`, then called itself once. Three things were wrong.

1. `Thread.sleep` blocks the thread. On `Dispatchers.IO` that is one of a limited pool of threads doing nothing for two seconds. It cannot be cancelled when the user leaves the screen, and it makes every test of this path take two real seconds.
2. The server said how long to wait in the `Retry-After` header. The code ignored it.
3. One retry was hard-coded by the recursion. There was no clear cap to read or change.

### The fix

`summarize` is now the loop and `send` is one request:

```kotlin
suspend fun summarize(note: String, onBusy: (waitSeconds: Long) -> Unit = {}): Outcome {
    val request = buildRequest(redact(note))
    var retries = 0
    while (true) {
        when (val sent = withContext(io) { send(request) }) {
            is Sent.Done -> return sent.outcome
            is Sent.Busy -> {
                if (retries == MAX_RETRIES) return Outcome.Failed(BUSY_MESSAGE)
                retries++
                onBusy(sent.retryAfterSeconds)
                delay(sent.retryAfterSeconds * 1_000)
            }
        }
    }
}
```

Points to notice:

- `send` returns a private sealed interface `Sent`: `Busy(retryAfterSeconds)` or `Done(outcome)`. The loop decides what to do; `send` only reports. That keeps the HTTP code and the retry policy apart.
- `MAX_RETRIES = 2` is a named constant. Two retries means three requests at most.
- `Retry-After` is read with `header?.trim()?.toLongOrNull()?.coerceAtLeast(0) ?: 1L`. The header can also be an HTTP date; that gives `null` from `toLongOrNull` and falls back to one second. Good enough for this app, and the test `fix 2 - a missing or unreadable Retry-After header means one second` pins it down.
- `delay` runs on the caller's dispatcher, not inside `withContext(io)`. In tests the caller is `runTest`, so the wait is virtual time.
- The request is built once, before the loop. Redaction therefore runs once per call, not once per attempt.

How the UI learns about the wait: a callback parameter `onBusy`. The ViewModel passes a lambda that sets `retrying = true`. The alternatives were a `Flow` of progress events (more code, and the client would need a scope) or a second method on the client that the ViewModel polls (awkward). A callback is the smallest thing that works, and the test can collect the calls into a list.

### The tests

- `fix 2 - three 429s give the busy failure after exactly three requests, on virtual time`: enqueue three `429`s, assert `Failed(BUSY_MESSAGE)`, `server.requestCount == 3`, the callback was called twice with `1`, and `currentTime == 2_000`. `currentTime` is the test scheduler's virtual clock. The test finishes in milliseconds. On the exercise code it sleeps two real seconds, sends two requests and returns `Assistant error 429`.
- `fix 2 - a 429 then a good answer succeeds on the second request`.
- `fix 2 - the wait follows the Retry-After header`: `Retry-After: 3` gives `currentTime == 3_000`.
- `fix 2 - a missing or unreadable Retry-After header means one second`.
- In `SummaryViewModelTest`, `fix 2 - the screen says retrying while the client waits`: after `viewModel.summarize()` and before `advanceUntilIdle()`, `retrying` is `true`. This works because the main dispatcher in the test is `UnconfinedTestDispatcher`, which runs the coroutine until its first suspension, and the first suspension is the `delay`.

## Fix 3: redact personal data before it leaves the device

### The problem

The note went into the request as typed. The fake's `pii_in_prompt` warning stands in for a compliance proxy in front of a real service telling you that you leaked customer data.

### The fix

In `Rules.kt`:

```kotlin
fun redact(note: String): String =
    note.replace(EMAIL, "[email]").replace(PHONE, "[phone]")
```

Email first, so that digits inside an address can never be taken for a phone number. The phone pattern accepts dashes, dots or spaces between the groups and an optional `+1`. The patterns are written for this app, not copied from `FakeAssistant`: production code should not depend on the shape of a test double.

Where it is called: `AssistantClient.summarize`, first line. See `NOTES.md` question 2 for why there and not in the ViewModel.

### The tests

- `fix 3 - phone numbers and emails never leave the device`: `server.takeRequest()` returns the recorded request. The test decodes the body and asserts the user message is `Call the customer at [phone] or [email]. Replaced the valve VLV-0310.`, and that the raw phone and email strings are not anywhere in the body. This is the only kind of test that proves data did not leave: it looks at what was sent, not at what the code intended to send.
- `RulesTest`: three tests, including a note with no personal data that must come back unchanged, part numbers and dates included.

## Common mistakes the review would have marked

1. `catch (e: Exception)` around the whole call. It hides cancellation and bugs, and gives one message for every failure.
2. Keeping `Thread.sleep` and changing only the number. The rubric says `delay`, and the test with `currentTime` cannot pass with a real sleep.
3. Putting `delay` inside `withContext(io)` with `Dispatchers.IO` hard-coded. The test dispatcher could then not control the clock.
4. A denylist: `if (action.type != "clear_note")`. The next bad action type gets through.
5. Redacting in the ViewModel only. The client test for fix 3 does not pass, and a second caller leaks.
6. Counting actions but not showing the count. The brief asks for "Ignored N unsupported actions" on screen.
7. Tests that do not fail without the fix. Check each one by reverting its fix once.

## What the rubric would say

| Dimension | Score | Why |
|---|---|---|
| Correctness | 5 | Every line of the behaviour contract has a test that fails on the exercise code. |
| Architecture and boundaries | 5 | Untrusted input is checked at exactly one place per kind: status and bodies in the client, actions in `Rules.kt`. The UI sees only `Outcome` and `UiState`. |
| Code quality and idiom | 5 | `delay`, typed `Sent` and `Outcome`, named constants, no catch-all, no duplicated regex with the fake. |
| Tests | 5 | MockWebServer for the client, plain inputs for the rules, the real client behind the ViewModel, virtual time for the retry. |
| Communication | 5 | `NOTES.md` matches the code and says what to log and what never to log. |

Total 25 of 25. A real submission that scores 20 would typically have the same fixes with fewer tests and a thinner `NOTES.md`.
