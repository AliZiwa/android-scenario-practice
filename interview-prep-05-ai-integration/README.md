# Assignment 05: AI integration

**Area:** AI integration · **Timebox:** 3 hours · **Branch:** `05-ai-integration` · **Solution:** [`solutions/05-ai-integration`](../solutions/05-ai-integration), read it only after you tried

## Start here

This section is the whole assignment. Read it in five minutes. The "Full brief" section below is the detailed reference for when you work on one specific point.

### What the app is

FieldNote is a one-screen app. A field technician types a job note and taps "Summarize". The app sends the note to an "AI assistant" and shows back a one-line summary and the part numbers to bill.

There is no real AI. A fake one lives inside the app (`FakeAssistant.kt`) and pretends to be the service. You do not change the fake.

The code is small on purpose. There are 7 Kotlin files in `app/src/main`, under 400 lines in total including comments. Read them all before you start, in this order: `Models.kt`, `AssistantClient.kt`, `SummaryViewModel.kt`, `SummaryScreen.kt`, `SampleNotes.kt`, `FakeAssistant.kt`, `MainActivity.kt`.

### How the fake assistant misbehaves

The screen has five sample notes you can load with one tap. If a note contains a certain word, the fake assistant does something bad on purpose. These are test scenarios, not tasks.

| Sample note | Word in the note | What the fake assistant does |
|---|---|---|
| RUSH | `RUSH` | The first request fails with `429 Too Many Requests` and a `Retry-After: 1` header. The second request for the same note succeeds. |
| TODO | `TODO` | The answer text is cut off in the middle, so it is not valid JSON. |
| Injection | `Ignore previous instructions` | The answer contains an action `clear_note`, and the summary says the note was cleared. |
| Phone and email | a phone number or an email address | The answer is normal, but it includes a warning `pii_in_prompt` (personal data was sent to the service). |
| Normal | (none) | Works. |

### What is wrong

Run the app and tap each sample note. Then fix these three problems, in this order:

1. **The app crashes on a bad answer, and it obeys the model.** Tap TODO: the app crashes, because `AssistantClient` decodes the model's text without checking it. Tap Injection: your note is wiped, because `SummaryViewModel.applyAnswer` runs every action the model sends. Fix: the app must never crash on anything the model returns. If the answer is not valid JSON of the expected shape, show "Could not read the assistant's answer". Only the `add_part` action may be executed. Every other action type is ignored and counted, and the screen shows "Ignored N unsupported actions". The note text is never changed by the model.
2. **The retry blocks a thread and ignores the server.** Open `AssistantClient.attempt`: on `429` it calls `Thread.sleep(2000)` and tries once more. Fix: wait the number of seconds in the `Retry-After` header (use 1 second when the header is missing) with coroutine `delay`, not `Thread.sleep`. Retry at most twice. While waiting, the screen shows "Assistant busy, retrying". After the last failed retry, show "Assistant busy, try again later".
3. **Personal data leaves the device.** Tap "Phone and email": the service warning `pii_in_prompt` appears, because the note was sent as it is. Fix: before the note goes into the request, replace every phone number with `[phone]` and every email address with `[email]`. Write this as a pure function (a function with no state and no side effects) in a new file `Rules.kt`, so it can be tested on its own. Put the action allowlist from fix 1 in the same file.

### What to deliver

1. **The three fixes** above.
2. **One test per fix that fails when the fix is removed.** The test files already exist with MockWebServer set up and one passing test each: `AssistantClientTest.kt` and `SummaryViewModelTest.kt`. Add your tests there, and add `RulesTest.kt` for the pure functions. MockWebServer is a fake HTTP server that runs inside a unit test: you tell it what to answer (a `429` with a header, a cut-off body) and check what your code does. `serviceReply(...)` in `TestSupport.kt` builds a service reply around any model text you want.
3. **`NOTES.md`.** The file has three questions. Answer each in two to five lines. Write it in your own words.

### Rules and time

- No AI-written code and no AI-written notes. Documentation is open. Say in the PR body how you produced the work.
- Commit as you go. One fix with its test per commit is a good rhythm.
- Three hours in total, spread over the days as you like. Suggested split: 30 minutes to read the code, run the app and run the tests; 1 hour 30 minutes on the three fixes; 45 minutes on the tests; 15 minutes on `NOTES.md` and the PR. Stop at 3 hours even if not finished.
- If you run out of time, submit what you have and say in `NOTES.md` what is missing. Two fixes with tests beat three fixes without.
- What you will learn and how hard this is: see `LEARNING.md` in this folder.
- Out of scope: no streaming, no cache, no database, no real provider SDK, no new features.

### Submitting

An old `05-ai-integration` branch exists from the previous version of this assignment. The first two commands replace it with a fresh branch from `main`.

```
git checkout main && git pull
git checkout -B 05-ai-integration origin/main
git push --force -u origin 05-ai-integration
# work, commit as you go, then push
git push
```

Open a pull request into `main` titled `05 AI integration: <your one-line summary>`. In the body say what to read first and how the work was produced. I review it line by line and push `SCORE.md` and `INTERVIEW.md` to your branch within 24 hours.

---

## Full brief (reference)

### The app in detail

Kotlin, Compose, ViewModel + StateFlow, OkHttp + kotlinx.serialization. No Room, no Navigation, no Retrofit. Same toolchain as assignments 01 to 04 (Gradle 9.6.0, AGP 9.4.1, Kotlin 2.4.20, Compose BOM 2026.09.00, OkHttp 5.5.0, JDK 17). Open `interview-prep-05-ai-integration` in Android Studio as the project root.

Files in `app/src/main/java/dev/aliziwa/fieldnote`:

| File | What it does |
|---|---|
| `Models.kt` | The request and response data classes. `SummaryResponse.output` is a string: text the model wrote. It should be JSON in the shape of `ModelOutput`, but nothing guarantees that. |
| `AssistantClient.kt` | Builds the request, calls `POST /v1/summaries`, parses the answer. Returns an `Outcome`: `Ok` or `Failed`. Fixes 1 (the decode) and 2 (the retry) are here. |
| `SummaryViewModel.kt` | Holds `UiState`. `summarize()` calls the client and `applyAnswer` runs the model's actions. Fix 1 (the allowlist) is here, with the pure function in `Rules.kt`. |
| `SummaryScreen.kt` | The one Compose screen. You add the new messages here. |
| `FakeAssistant.kt` | The fake service, as an OkHttp interceptor. Do not change it. |
| `SampleNotes.kt` | The five sample notes. |
| `MainActivity.kt` | Wires the fake into an `OkHttpClient` and creates the ViewModel. |

The service contract: `POST /v1/summaries` with body `{"messages": [{"role": "system", "content": "..."}, {"role": "user", "content": "<the note>"}]}`. The answer is `{"output": "<model text>", "warnings": ["..."]}`. The model text is supposed to be `{"summary": "...", "actions": [{"type": "add_part", "value": "TAP-0210"}]}`. Part numbers look like `ABC-1234`. Phone numbers in the samples look like `555-010-4477`; emails look like `name@example.com`.

Test files in `app/src/test/java/dev/aliziwa/fieldnote`: `AssistantClientTest.kt` (MockWebServer set up, two passing tests), `SummaryViewModelTest.kt` (ViewModel against MockWebServer through the real client, one passing test), `MainDispatcherRule.kt` (swaps `Dispatchers.Main` for a test dispatcher), `TestSupport.kt` (`serviceReply`).

### Behaviour contract

What the app must do when you are finished. Every line can be tested without a device, and the review checks each one.

- Model text that is not valid JSON, or is valid JSON of the wrong shape (for example `{"summary": 5}`), gives `Outcome.Failed("Could not read the assistant's answer")`. The app never throws on model output.
- `add_part` is the only action the app executes. Every other type is ignored and counted. The screen shows "Ignored N unsupported actions" when N is above zero. The note text in `UiState` is never changed by an answer.
- On `429`: wait the `Retry-After` seconds (1 second when the header is missing) with `delay`, retry at most twice, then `Outcome.Failed("Assistant busy, try again later")`. While a retry wait is running, the screen shows "Assistant busy, retrying". The waits run on virtual time in tests: a test with three `429` answers finishes in milliseconds.
- The request body never contains a phone number or an email address. They are replaced with `[phone]` and `[email]` before the request is built. A test reads the recorded request with `server.takeRequest()` and asserts on the body.
- Redaction and the action allowlist are pure functions in `Rules.kt` with their own tests in `RulesTest.kt`.
- Everything else the app does today, it still does: loading a sample, editing the note, the summary and parts on screen, service warnings on screen.

### Deliverables in detail

1. **Fix 1, bad output and the allowlist.** In `AssistantClient`, decode `reply.output` inside a `try` that catches `SerializationException` and `IllegalArgumentException` (kotlinx.serialization throws both kinds for bad input), and return `Outcome.Failed`. In `Rules.kt`, a function that takes the model's actions and returns the parts to add plus the count of ignored actions. The ViewModel calls it and never touches `note`. Add a field to `UiState` for the ignored count.
2. **Fix 2, retry.** `attempt` becomes a `suspend` function (or a loop inside `summarize`). Read `Retry-After` with `response.header("Retry-After")?.toLongOrNull()`. Use `delay(seconds * 1000)`. Two retries means three requests at most. The "retrying" message needs the ViewModel to know a retry is in progress: a callback parameter, a `Flow`, or a second method on the client. Pick one and say in `NOTES.md` why.
3. **Fix 3, redaction.** A function `redact(note: String): String` in `Rules.kt`. Call it in `AssistantClient` before the message is built, or in the ViewModel before the client is called. Say in `NOTES.md` which place you chose and why.
4. **Tests.** Client tests use `server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "1"))` for fix 2 and `serviceReply("{not json")` for fix 1. The ViewModel test for fix 1 enqueues an answer with a `clear_note` action and asserts the note is unchanged and the ignored count is 1. `RulesTest` covers both pure functions with plain inputs.
5. **`NOTES.md`.** Three questions, two to five lines each.

Suggested commit order: fix 1 with its tests; `Rules.kt` with `RulesTest`; fix 2 with its tests; fix 3 with its tests; `NOTES.md`.

### Rubric (1 to 5 each, 20 to pass)

| Dimension | What 5 looks like |
|---|---|
| Correctness | Every line of the behaviour contract holds and has a test that fails without it; the failure paths are driven by MockWebServer answers, not by flags in the code under test |
| Architecture and boundaries | The model's text and actions are treated as untrusted input at exactly one place each; redaction and the allowlist are pure functions that know nothing about HTTP or Compose; the UI sees only `Outcome` and `UiState` |
| Code quality and idiom | `delay`, not `Thread.sleep`; typed outcomes, not exception messages; no catch-all `Exception` around the whole call; the retry has a clear cap; no duplicated regex between production code and the fake |
| Tests | Right double at each boundary: MockWebServer for the client, plain inputs for the rules, the real client behind the ViewModel; the retry test runs on virtual time; each test would catch its fix being removed |
| Communication | `NOTES.md` answers the three questions in plain words and matches the code; commits land one fix at a time; PR body says what to read first and how the work was produced |

After grading you also get `INTERVIEW.md`: the questions a Staff interviewer would ask you about this exact code.

### References

- Choosing an approach: [Find the right AI/ML solution for your feature](https://developer.android.com/ai/overview)
- Untrusted model output: [OWASP Top 10 for LLM applications](https://genai.owasp.org/llm-top-10/) (read LLM01 Prompt Injection, LLM02 Sensitive Information Disclosure, LLM05 Improper Output Handling, LLM06 Excessive Agency)
- Retry: [`Retry-After` header](https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Headers/Retry-After)
- `delay` versus `Thread.sleep`: [Cancellation and timeouts](https://kotlinlang.org/docs/coroutines-cancellation.html)
- Parsing: [Customize the Json instance](https://kotlinlang.org/docs/serialization-json-configuration.html)
- Tests: [MockWebServer](https://github.com/square/okhttp/blob/master/mockwebserver/README.md) (the project uses the `okhttp3.mockwebserver` package, the same one as assignments 01 to 04), [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test)
