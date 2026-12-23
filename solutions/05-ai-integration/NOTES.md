# Notes: assignment 05 (model answers)

These are the answers the review expected. Each one is short on purpose. In an interview you would say these out loud in about a minute each.

## 1. What in the assistant's answer do you trust, and what do you not?

Nothing in the answer is trusted. Every part is checked before it is used.

- The HTTP status is checked in `AssistantClient.send`. `429` means wait and retry. Any other non-2xx status is a failure with the code in the message.
- The service's JSON (`{"output": ..., "warnings": [...]}`) is decoded inside a `try` in `AssistantClient.decode`. A bad body gives `Failed("Could not read the service's reply")`.
- The model's text inside `output` is decoded inside a second `try` in the same function. Text that is not JSON, or JSON of the wrong shape, gives `Failed("Could not read the assistant's answer")`.
- The model's actions go through `allowActions` in `Rules.kt`, called from `SummaryViewModel.applyAnswer`. Only `add_part` with a value that looks like a part number is executed. Everything else is counted and shown as "Ignored N unsupported actions".
- The summary text and the warnings are shown as text only. They are never parsed and never run.
- The note is never written by the model. `applyAnswer` does not pass `note` into `copy`, so there is no code path from the answer to the note.

## 2. Where does redaction run, and why there?

`redact` runs in `AssistantClient.summarize`, as the first thing, before the request is built.

The client is the only door to the network. If redaction ran in the ViewModel, a second screen that calls the client (for example a list screen that summarizes several notes) could forget to call it, and personal data would leave the device again. Putting it in the client means every caller gets it and the test for it (`fix 3 - phone numbers and emails never leave the device`) covers every caller.

The rule itself is a pure function in `Rules.kt`, so it does not need the client to be tested.

## 3. What would you log in production for this feature, and what would you never log?

Log, as counts and timings with no content:

- How many requests ended in each outcome: ok, bad answer, bad reply, busy after retries, other HTTP error, no connection. A rise in "bad answer" means the model or the prompt changed.
- How many retries happened and how long the waits were. A rise means the service is under pressure.
- How many actions were ignored by the allowlist, by action type. A new type showing up means the model is trying something new.

Never log:

- The note text, before or after redaction, or any part of the request body. Even the redacted note is customer data.
- The model's raw `output` text. It can contain whatever was in the note, and it can contain the injected instruction itself.

## Not finished

Nothing missing. The optional extra beyond the brief: `allowActions` also drops an `add_part` whose value is not a part number, so the model cannot put free text into the "Parts to bill" line.
