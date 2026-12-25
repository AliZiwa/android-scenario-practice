# Notes: assignment 08 (model answers)

These are the answers the review expected. Each one is short on purpose.

## 1. What does structured concurrency mean in this ViewModel, in two sentences, and where did the exercise break it?

Every coroutine in `BoardViewModel` has a parent: the three section children belong to the `coroutineScope` inside `load()`, that call belongs to the job launched in `refresh()`, and that job belongs to `viewModelScope`. Cancelling a parent cancels its children, a parent is not done until its children are done, and a child that throws cancels its parent and its siblings; the code relies on the first two rules and avoids the third by never throwing.

The exercise broke it in three places. `GlobalScope.launch` gave the load no parent, so clearing the ViewModel did not stop it (`clearing the ViewModel cancels the load` fails on the exercise code: all three calls finish). The `inFlight` flag tried to do by hand what a `Job` does, and did it wrong: a tap during a load was dropped, and two taps close together could both pass. And `orThrow()` turned a normal 503 into a thrown exception, which after fix 1 would have cancelled the profile and jobs children too.

## 2. Why is a sealed result better than an exception for an expected failure like a 503?

The exercise turned `ServerError(503)` into a `BoardException`, caught it one level up, and in the catch it had already lost which call failed and what the other two had answered. So it cleared everything. An exception also travels: inside `coroutineScope` it cancels the sibling calls, and inside `GlobalScope` with no catch it crashes the app.

A sealed result stays where it is produced. `HttpBoardApi` answers `Ok`, `ServerError` or `NoConnection`; `toSection()` maps that to `Ready` or `Failed`; each child writes its own section. Nothing throws, so nothing needs catching and nothing cancels anything. `supervisorScope` would be the tool if the children could really throw (a parser that throws, a library call you do not control): it keeps a failing child from cancelling its siblings, but each child still needs its own `try` to turn the throw into state. Here it would add a concept and solve nothing.

Test I broke on purpose: in `load()`, replaced the three `launch` blocks with `async` and `await`, made a bad answer throw, and caught the throw around the `coroutineScope`. `a call that fails fast does not cancel the two still running` failed: at 100 ms the profile section was already `Failed("No connection")`, although its call had not failed, because the weather child's throw cancelled the scope and the catch marked all three. Also deleted `loadJob?.cancel()`: `a refresh during a load cancels the load` failed with six finished calls instead of three.

## 3. What would you do if the three endpoints had to be loaded in a fixed order instead?

Then the sequential shape of the exercise is the right one, minus its other problems. `load()` becomes three `suspend` calls one under the other in the same coroutine: `val profile = withContext(io) { api.profile() }`, write the profile section, then jobs with the van from the profile, write it, then weather with the first job's address, write it. Still one `Job` in `viewModelScope`, still cancelled on refresh, still no exception.

Each section lands as soon as its call returns, so the technician shows at 600 ms, the jobs at 1200, the weather at 1800. The timing test would assert `currentTime == 1800L` and that is correct, not a bug. If the profile fails, the jobs and weather calls cannot be made: their sections become `Failed("Needs the profile")`, or a fourth state `Skipped`, so the screen says why they are empty instead of showing "Loading..." for ever.

## Not finished

Nothing missing. Two things left out on purpose: no retry on a failed section (the Refresh button is the retry, and a per-section retry would be a new feature), and no `@Immutable` on `UiState` (the screen is small and recomposes on every state change anyway; see assignment 07 for when that matters).
