# Assignment 10: what you will learn

**Overall level: Intermediate to Advanced.** This is the level expected of a Senior Android engineer who talks to a GraphQL service without a generated client: the client reads the whole answer before it trusts it, asks for what the screen needs and nothing more, and turns pages with the cursor the server gave. A Staff engineer is expected to explain, in plain words, the three shapes a GraphQL answer can have, what a generated client would add, and what it would cost.

Scale used in this program:

| Level | Meaning |
|---|---|
| Beginner | You know the language and the framework. You can follow instructions and make a change in a small codebase. |
| Intermediate | You can build a feature end to end (UI, state, data) and write basic tests for it. Mid-level engineer. |
| Advanced | You can take a feature that works on a good day and make it safe on a bad day: failures, timeouts, cancellation, untrusted input. You test each failure path. Senior engineer. |
| Expert | You design the boundary before the code, name the trade-offs, and your design note would still be right when the libraries change. Staff engineer. |

## What you will learn

Each item says what the skill is, which fix in the README teaches it, and its level.

1. **One endpoint, one envelope.** A GraphQL request is a `POST` with a query text and a `variables` object; the answer is `{"data": ..., "errors": [...]}`. You learn to read that envelope before you read the data in it. Fix 1. Intermediate.
2. **HTTP 200 is not success.** A GraphQL server reports a bad variable, a failed field and a full success all with status 200. You learn to represent the three cases (data only, data with errors, errors only) as one type and to decide, per case, what the screen does. Fix 1. Advanced.
3. **A partial answer is still an answer.** When one field fails, the server sends null for that field and an `errors` entry with a `path`. You learn to keep the page and show "supplier unknown" instead of crashing on the null or dropping the whole page. Fix 1. Advanced.
4. **A failure is a value, from the parser to the screen.** A body that is not JSON, a 503, a missing `data`: each one becomes a `Failed(message)`, and the ViewModel puts the message on screen and keeps what it had. Fix 1. Intermediate.
5. **Ask for what you show.** A query is a field selection. You learn to read a screen, list what it draws, and make the query match: dropping `leadDays`, keeping `supplier { name }`. The answer shrinks from 5.5 KB for everything to 2.5 KB for one page. Fix 2. Intermediate.
6. **Variables, not string building.** The search text and the page size travel in `variables`, and the query text never changes. You learn why that matters for caching, for logging, and for not writing a GraphQL injection. Fix 2. Intermediate to Advanced.
7. **Cursor pagination as state.** `first` and `after` in the request, `hasNextPage` and `endCursor` in the answer. You learn which of those the ViewModel must keep, when it resets them (a new search), when it reads them (load more), and when it must do nothing (no next page, or a request already running). Fix 3. Advanced.
8. **Testing a client at two levels.** The envelope parser with plain JUnit and typed bodies; the client against MockWebServer, asserting the request body as well as the answer; the ViewModel against the same fake catalog the app uses, through a MockWebServer `Dispatcher`, so "two pages give 40 distinct parts" is true of the real fake and not of a test fixture. Fixes 1 to 3. Advanced.
9. **Knowing what a generated client buys.** Apollo Kotlin generates the types from the schema, validates the query at build time, and keeps a normalized cache. You learn to say what each of those would have caught in this assignment, and what the plugin, the schema file and the cache cost in build time, binary size and things to understand. `NOTES.md` question 3. Expert.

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
| 08 | Concurrency | Intermediate to Advanced |
| 09 | Real-time (WebSocket) | Intermediate to Advanced |
| 10 | GraphQL | Intermediate to Advanced (this one) |
| 11 | Code review | Advanced |
| 12 | Take-home simulation | Advanced to Expert |

Assignment 06 taught you to put a client in front of MockWebServer and a ViewModel on a test dispatcher. Assignment 08 taught you that a failure is a value and that one `Job` is enough. This one uses both on a protocol where the status code tells you almost nothing and the answer tells you everything.

## How to know you have learned it

You can write the three shapes of a GraphQL answer from memory and say what your client does with each. You can look at a screen and a query and say which fields the query asks for that the screen does not draw. You can say which three values a cursor-paginated list keeps in its ViewModel and when each one changes. You have broken each of your tests once and seen it fail.
