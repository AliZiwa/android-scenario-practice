# Toolbelt: a model that reasons inside an Android app

Toolbelt is a one-screen Android app. You ask a question about field service work, for example "What parts did job J-44 use and what do they cost in total?". A language model answers it in steps: it looks up the job, prices each part, adds them up with a calculator, and then writes the answer. You watch every step on screen.

The same app runs with three different models behind it, and the code that reasons does not change:

| Backend | What it is | When it is used |
|---|---|---|
| Frontier | Claude, over the network, through the Messages API with native tool use | An API key is set and the phone is online |
| On-device | A Gemma `.litertlm` file running on the phone with LiteRT-LM, Google's on-device LLM runtime | No key or no network, and a model file is present |
| Demo | A fixed script that pretends to be a model | Neither of the above. The app always runs. |

The screen always says which one answered and why.

## Start here

1. Open `ai-in-the-app/01-hybrid-reasoning` in Android Studio as the project root.
2. Run the unit tests: `./gradlew testDebugUnitTest`. 37 tests, no network, no device.
3. Run the app on a phone or emulator. It starts in Demo mode. Tap the first sample question and "Ask". Watch the four steps and the answer.
4. To use Claude: tap "Settings", paste an Anthropic API key. The card changes to "Frontier model". Ask again. The key stays in memory only and is gone when the app closes.
5. To run on the phone: download a Gemma `.litertlm` file from the `litert-community` organisation on Hugging Face (a 1B or 2B "it" model, int4), then push it with `adb push <file> /data/local/tmp/llm/model.litertlm`. Turn off Wi-Fi and mobile data, or clear the key. Tap "Check again". The card changes to "On-device model". The first question takes several seconds while the model loads.

## How it works, in one picture

```
Question
   |
   v
ReasoningAgent.run()  -- loop, at most 8 steps --------------------------+
   |  1. send the conversation and the tool list to the model             |
   |  2. model asks for tools?  -> run them, add results, go to 1          |
   |     model answers?         -> done                                    |
   v                                                                      |
LanguageModel (interface)                                                 |
   |-- AnthropicModel    HTTP, tool_use and tool_result blocks            |
   |-- OnDeviceModel     LiteRT-LM, tools through a text protocol         |
   |-- ScriptedModel     fixed script, for the demo and for tests         |
                                                                          |
Tools: search_jobs, part_price, calculator, today  <----------------------+
```

The agent, the tools and the screen know only the `LanguageModel` interface. Each backend turns the app's types (`ModelRequest`, `ModelReply`, `ToolCall`, `ToolResult`) into its own format and back.

## The files

`app/src/main/java/dev/aliziwa/toolbelt`:

| File | What it does |
|---|---|
| `model/LanguageModel.kt` | The boundary: the interface and the data types every backend speaks. Read this first. |
| `model/anthropic/AnthropicModel.kt` | The frontier backend. Builds the JSON for `POST /v1/messages`, reads `text` and `tool_use` blocks, sends `tool_result` blocks back. |
| `model/ondevice/PromptToolProtocol.kt` | Tool calling for a model that has none: the tools are described in the prompt, the model answers with one JSON object, the app reads it. Pure functions. |
| `model/ondevice/OnDeviceModel.kt` | The on-device backend. Uses the protocol above and a `TextCompleter`. |
| `model/ondevice/LiteRtLmCompleter.kt` | The only file that imports LiteRT-LM. Loads the model once, one conversation per question. |
| `model/ScriptedModel.kt` | The demo backend. A fixed script: find the job, price the parts, add, answer. |
| `model/ModelSelector.kt` | `chooseBackend(hasApiKey, online, modelFileExists)`: a pure decision with a reason for the screen. |
| `agent/ReasoningAgent.kt` | The loop. Emits `AgentEvent`s: thought, tool called, tool returned, answered, failed. |
| `agent/Tool.kt` | The `Tool` interface and the input readers that turn bad model input into a readable error. |
| `agent/tools/Calculator.kt` | A hand-written arithmetic parser. The model's expression can only ever be arithmetic. |
| `agent/tools/WorkTools.kt` | `search_jobs`, `part_price`, `today`, and the sample data. |
| `Assembly.kt` | The composition root: the only place that builds OkHttp, LiteRT-LM and the connectivity check. |
| `ui/AgentViewModel.kt`, `ui/AgentScreen.kt` | The screen. Shows the backend card, settings, the steps and the answer. |

Tests in `app/src/test/java/dev/aliziwa/toolbelt`:

| File | What it checks |
|---|---|
| `agent/ReasoningAgentTest.kt` | The loop with the scripted model and with a queue of canned replies: tool results reach the model, unknown tools and bad input become error results, `maxSteps` stops a model that never answers, a model failure ends the run. |
| `agent/CalculatorTest.kt` | Precedence, parentheses, division by zero, and that anything that is not arithmetic is refused. |
| `model/AnthropicModelTest.kt` | Against MockWebServer: the exact request shape (headers, system, messages, tool schemas, `tool_use` and `tool_result` blocks, `is_error`), and the reply parsing and error messages. |
| `model/OnDeviceModelTest.kt` | The text protocol: JSON inside code fences, braces inside strings, plain text, broken JSON. The system prompt and the transcript format. |
| `model/ModelSelectorTest.kt` | All eight combinations of key, network and model file. |
| `AgentViewModelTest.kt` | Backend chosen at start and on key change, steps streamed to the state, a second question clears the first. |

## Five things worth understanding

1. **One interface, three models.** `LanguageModel.respond(ModelRequest): ModelReply` is the whole contract. The agent loop in `ReasoningAgent` is written once. Tests for the loop use `ScriptedModel`; tests for each backend use a fake on the other side (MockWebServer, a fake `TextCompleter`). Nothing is tested through a real model.
2. **Tool use is the same idea with two mechanics.** Claude has tool use built in: `tools` in the request, `tool_use` blocks in the reply, `tool_result` blocks back. A small on-device model has nothing, so `PromptToolProtocol` describes the tools in text and asks for one JSON object per turn. Both end up as the same `ToolCall` and `ToolResult` types, so the agent does not care.
3. **The model's output is untrusted input.** Three checks: the tool name is matched against the tools we have (an unknown name becomes an error result, not a crash); each tool reads its own fields and refuses bad ones; the calculator is a hand-written parser, so an expression can never run code. Errors go back to the model as text with `is_error`, so it can correct itself.
4. **The loop has a cap.** `maxSteps = 8`. A model that keeps asking for tools ends in `AgentEvent.Failed`, not in a bill.
5. **The selector is a pure function with a reason.** `chooseBackend` takes three booleans and returns a backend and a sentence. The sentence is on screen, so the user always knows whether a real model or the demo script answered.

## Known limits

- The API key lives in memory and is typed in by hand. A real app would use a backend of its own to hold the key, never the phone.
- The on-device protocol depends on a small model following instructions. Gemma 1B and 2B instruction-tuned models do most of the time. When the model writes prose instead of JSON, the protocol takes the prose as the final answer, so the loop ends instead of spinning. LiteRT-LM also has its own tool-calling support in `ConversationConfig`; this sample uses the text protocol so the same code works on any text model.
- The LiteRT-LM dependency is `latest.release`. Pin it in `gradle/libs.versions.toml` once the app builds on your machine. The runtime needs Kotlin 2.3 or newer; AGP 9.4.1 bundles 2.4.20.
- `LiteRtLmCompleter` was written from the LiteRT-LM Kotlin guide and could not be compiled in the environment that produced this sample. If the `Message` or `Conversation` API differs in your version, that one file is where to adjust.
- No streaming of the final answer. The steps already give the user something to watch.

## References

- Anthropic Messages API: [Create a message](https://platform.claude.com/docs/en/api/messages/create), [Tool use overview](https://platform.claude.com/docs/en/agents-and-tools/tool-use/overview)
- LiteRT-LM on Android: [Android guide](https://developers.google.com/edge/litert-lm/android), [Kotlin getting started](https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md)
- Untrusted model output: [OWASP Top 10 for LLM applications](https://genai.owasp.org/llm-top-10/) (LLM05 Improper Output Handling, LLM06 Excessive Agency)
- Testing: [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test), [MockWebServer](https://github.com/square/okhttp/blob/master/mockwebserver/README.md)
