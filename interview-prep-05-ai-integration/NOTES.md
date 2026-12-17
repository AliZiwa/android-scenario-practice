# Notes: assignment 05

Answer each question in two to five lines, in your own words. Replace the text under each heading. Write this after the code, when you know what you did.

## 1. What in the assistant's answer do you trust, and what do you not?

Say which parts of the answer (the summary text, the actions, the warnings, the HTTP status) the app treats as data it checks, and which parts it acts on directly. Say where in the code each check lives.

## 2. Where does redaction run, and why there?

Say whether `redact` runs in the ViewModel or in `AssistantClient`, and what would go wrong if it ran in the other place (for example when a second screen starts calling the client).

## 3. What would you log in production for this feature, and what would you never log?

Name two or three things you would log to know the feature is healthy (for example counts of retries and bad answers), and two things that must never reach a log.

## Not finished

If you ran out of time, list here what is missing and what you would do next.
