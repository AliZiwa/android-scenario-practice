# Notes: assignment 07 (model answers)

These are the answers the review expected. Each one is short on purpose.

## 1. What work did you move out of composition, and where did it go?

Three things ran in the body of `StockScreen` on every recomposition:

- `store.query(state.query, state.sort)`: a 40 ms blocking call on the main thread. It now runs in `StockViewModel.search`, inside `withContext(io)`, where `io` is a constructor parameter with `Dispatchers.IO` as the default. The result lands in `UiState.items`.
- The footer sum over every shown item. It is now `footerText(found)`, a pure function called once per query in the ViewModel. The screen reads `UiState.footer`.
- Nothing else. The row highlight (`selectedId`) stays a plain state change; it only recomposes the two rows whose `selected` flag flips.

The screen is now a function of `UiState`. Every state change still recomposes, but a recomposition no longer does anything except build UI.

## 2. How do debounce and cancellation differ, and why do you need both here?

`debounce(300)` delays the start of work: a value is passed on only when no newer value arrived for 300 ms. It reduces how many queries start. `collectLatest` cancels work that already started: when a new value arrives, the running `search` is cancelled before the new one starts. It makes sure the result on screen is for the newest input.

Only debounce fixes "four keystrokes, four queries". Only cancellation fixes "the query for 'bo' took longer than the query for 'bolt' and overwrote it". A search field needs both: a fast typist beats the debounce window sometimes, and a slow query can outlive the window. `distinctUntilChanged` after the debounce removes one more query: typing "bo", "bol" and back to "bo" within the window settles on a text that was already queried, so nothing runs.

## 3. How did you measure that the list stopped recomposing, and what number changed?

The method: Android Studio, Layout Inspector, "Show Recomposition Counts", an emulator, the list scrolled to the top so the same rows stay visible. Two actions, each repeated five times: type one character in the search field; tap one row. Read the count next to `StockRow`. This solution folder was written without an emulator, so the numbers below are what the code predicts, not a screenshot. Measure them yourself and write your own.

Expected before: every visible `StockRow` gains one recomposition per keystroke and one per tap, because the query returns new objects, `StockItem` is unstable and the rows have no keys. Expected after: a tap recomposes two rows (the one that lost the highlight and the one that got it); a keystroke recomposes only the rows whose item changed, zero when the same items stay in the same places. The compiler report (`composeCompiler { reportsDestination = ... }` in `app/build.gradle.kts`) explains why without a device: `classes.txt` lists `StockItem` as `unstable` before and `stable` after, and `composables.txt` lists `StockRow` as `restartable skippable` only after.

Test I broke on purpose: replaced `collectLatest` with `collect`; `a slow query that is cancelled never reaches the state` failed because a state with the "bo" result appeared in the list. Also deleted `distinctUntilChanged()`; `the same text again after a detour is not queried twice` failed with three queries instead of two.

## Not finished

Nothing missing. Two things left out on purpose: no test for `FakeStockStore` (it is `Thread.sleep` plus a call to `filterAndSort`, which has its own tests), and no `@Immutable` annotation on `UiState`. `UiState` holds a `List`, which Compose treats as unstable, but `StockScreen` is the root of the screen and recomposes on every state change anyway; the skipping that matters happens at `StockRow`, and that is covered by the `data class`, the `key` and the `contentType`.
