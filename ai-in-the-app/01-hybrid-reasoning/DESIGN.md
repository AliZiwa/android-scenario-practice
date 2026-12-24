# Design note: Toolbelt

Short answers to the questions a reviewer or an interviewer would ask about this app. Written in the style of an architecture decision record (ADR): the decision, the options, and what we gave up.

## 1. Why a hybrid, and not one model?

A frontier model gives the best answers and needs a key, a network and a budget. An on-device model works on a plane, costs nothing per question, and keeps the data on the phone, but it is weaker and needs a 500 MB to 2 GB file. A field technician has both situations in one day.

Decision: one interface, `LanguageModel`, and a selector that picks a backend per question from three facts: key present, network present, model file present. The user sees which one ran.

Given up: the two models answer differently. The same question can get a better answer online than offline. The screen says which model answered, so the user can judge.

## 2. Why does the agent loop live in the app and not in the model?

The model only sees text and tool schemas. Something has to run the tools and feed the results back, and that something has to be in the app, because the tools read the app's data. Putting the loop in `ReasoningAgent`, above the model boundary, means it is written once for all three backends and tested once, with a scripted model.

Option rejected: let each backend run its own loop (Claude has server-side tools; LiteRT-LM has `automaticToolCalling`). Three loops, three sets of tests, and the on-screen steps would look different per backend.

## 3. How does tool calling work when the model has no tool support?

`PromptToolProtocol` describes the tools in the system prompt and asks the model to reply with exactly one JSON object: either `{"tool": ..., "input": ...}` or `{"answer": ...}`. The parser is forgiving on purpose: it takes the first JSON object it finds, ignores code fences and chatter, and treats plain prose as the final answer. A small model drifts; a strict parser would turn every drift into a failure.

Given up: the on-device model can only call one tool per turn, where Claude can ask for several at once. The loop handles both: `ModelReply.toolCalls` is a list.

## 4. Where is the trust boundary?

Everything that comes back from a model is untrusted input. Four checks:

1. `AnthropicModel.parseReply` and `PromptToolProtocol.parse` turn bad JSON into a `ModelException` or a plain answer, never an uncaught exception.
2. `ReasoningAgent.execute` matches the tool name against the list we built. An unknown name becomes an error result that the model reads.
3. Each tool reads its own input with `requireString`, which throws a `ToolException` with a message the model can act on.
4. `Calculator` is a hand-written parser for `+ - * / ( )` and numbers. The model cannot make it do anything else.

Errors flow back to the model as `ToolResult(isError = true)`. That is how a model corrects itself: it reads "Missing input field 'part_number'" and tries again with the right field.

## 5. What stops a runaway?

`maxSteps = 8` in `ReasoningAgent`. A model that keeps asking for tools ends with `AgentEvent.Failed("Stopped after 8 steps without an answer.")`. Eight is enough for the demo's four-step flow with room for one or two corrections. For a frontier model this cap is also a cost cap: eight requests at most per question.

## 6. How is the model file handled?

It is not downloaded by the app. The sample expects `adb push` to `/data/local/tmp/llm/model.litertlm`, the same path the Google guides have used. A production app would download the file on Wi-Fi into its own files directory, show progress, and check a hash. That is a feature of its own and out of scope here.

The engine is loaded once per path and reused (`Assembly.completerFor`). Loading takes seconds; running takes a second or two per turn on a recent phone.

## 7. What is tested, and with what?

| Layer | Double | Test |
|---|---|---|
| Agent loop | `ScriptedModel`, `QueueModel` | `ReasoningAgentTest` |
| Frontier backend | MockWebServer | `AnthropicModelTest` |
| On-device backend | fake `TextCompleter` and strings | `OnDeviceModelTest` |
| Tools | plain inputs | `CalculatorTest`, and through the agent tests |
| Selector | booleans | `ModelSelectorTest` |
| Screen state | demo agent | `AgentViewModelTest` |

Nothing is tested through a real model. A real model is not deterministic, so a test against it cannot fail for a reason you can fix.

## 8. What would change for production?

- The API key moves to a server the app talks to. The phone never holds a provider key.
- Model output that reaches the UI is treated as text, never as markup or links to follow.
- Logging: counts of steps, tool errors and `Failed` ends per backend; never the question text or the model's text.
- A real job database behind `JobsTool`, with the same `Tool` interface.
- Streaming of the final answer, which both backends support, once the step view is not enough.
