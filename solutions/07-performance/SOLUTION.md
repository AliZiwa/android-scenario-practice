# Assignment 07 solution: StockRoom

This folder is the exercise in `../../interview-prep-07-performance` with the three fixes done, the tests written, and `NOTES.md` answered. Read the exercise README first. Try the exercise yourself before you read this.

## How to use this folder

1. Open `solutions/07-performance` in Android Studio as the project root (not the repo root).
2. Run the unit tests: `./gradlew testDebugUnitTest`. All 14 tests pass (8 ViewModel, 6 rules) in under a second. Nothing in them waits for real time.
3. Run the app. Type `bolt` fast: the field keeps up with your fingers and the list changes once, 300 ms after you stop. Tap "By quantity" while scrolled down: the list keeps the item you were looking at in view. Tap a row: no freeze.
4. To see a test catch its fix being removed: in `StockViewModel.init`, change `collectLatest` to `collect` and run the tests. `a slow query that is cancelled never reaches the state` fails. Put it back.
5. On the exercise code, none of the ViewModel tests compile: the exercise `StockViewModel` has no constructor parameters and there is no `StockStore` interface. That is how fixes 1 and 2 "fail" on the exercise. Of the rules tests, the four `filterAndSort` tests would pass on the exercise (that function was already correct and untested); the two footer tests do not compile there because `footerText` and `totalValueCents` are new. Fix 3 itself has no unit test; see "How to measure it" below.

## What changed, file by file

| File | Change |
|---|---|
| `Models.kt` | `StockItem` is a `data class` with `val` fields. New `interface StockStore` with `suspend fun query(text, sort)`. |
| `FakeStockStore.kt` | Implements `StockStore`. `query` is now `override suspend fun`. The 40 ms sleep and the new-objects-per-query behaviour are unchanged. |
| `StockRules.kt` | New `totalValueCents(items)` and `footerText(items)`. `filterAndSort` and `formatMoney` unchanged. |
| `StockViewModel.kt` | Constructor takes `store` and `io`. `UiState` gains `items` and `footer`. One pipeline in `init`: `debounce`, `distinctUntilChanged`, `combine`, `collectLatest`. `search` runs the query on `io`. A `factory` for `MainActivity`. |
| `StockScreen.kt` | No call to the store. `items(state.items, key = { it.id }, contentType = { "stock" })`. The footer shows `state.footer`. |
| `MainActivity.kt` | Builds `FakeStockStore(SampleStock.items())` and passes it in through the factory. The only place that knows the store class. |
| `StockViewModelTest.kt` (new) | 8 tests with a `StandardTestDispatcher`, a `CountingStore` and a `SlowStore`. No sleeps. |
| `StockRulesTest.kt` (new) | 6 tests over a four-item list, expected values typed by hand. |
| `NOTES.md` | The three questions answered. |

Unchanged: `SampleStock.kt`, `MainDispatcherRule.kt`, all Gradle files.

## Fix 1: the query leaves the composable

### The problem

```kotlin
@Composable
fun StockScreen(viewModel: StockViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val items = viewModel.store.query(state.query, state.sort)   // 40 ms, main thread, every recomposition
    ...
            val total = items.sumOf { it.quantity.toLong() * it.unitPriceCents }   // 3,000 multiplications, every recomposition
```

A composable body is a function Compose calls whenever a state it reads changes. `state` changes on every keystroke, every sort tap and every row tap. Each of those calls `store.query`, which sleeps 40 ms on the main thread. A frame has 16 ms. The row tap is the clearest case: `selectedId` changes, the list is the same, and the app still pays for a full query.

### The fix

The store goes behind an interface and the work moves into the ViewModel, on a dispatcher the ViewModel is given:

```kotlin
interface StockStore {
    suspend fun query(text: String, sort: Sort): List<StockItem>
}

class StockViewModel(
    private val store: StockStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    ...
    private suspend fun search(text: String, sort: Sort) {
        val found = withContext(io) { store.query(text, sort) }
        _state.update { it.copy(items = found, footer = footerText(found)) }
    }
```

`UiState` gains `items` and `footer`. The screen reads them and does nothing else. `MainActivity` builds the real `FakeStockStore` and passes it in through `StockViewModel.factory(store)`.

Why `suspend` on the interface when `FakeStockStore` blocks: so a test fake can `delay`. A blocking fake cannot be held open in virtual time, and fix 2 needs exactly that. The ViewModel wraps the call in `withContext(io)`, so a blocking implementation is still safe. In a real app a Room DAO would be main-safe on its own and the `withContext` could go.

Why the dispatcher is a constructor parameter: in the test, `io` is the same `StandardTestDispatcher` that is `Dispatchers.Main`, so the query runs on the test thread, in order, when the test says. With `Dispatchers.IO` hard-coded, the test would be back to sleeping and hoping.

### The tests

- `the first load queries once and puts the list and the footer into the state`: one query, `("", NAME)`, at virtual time 0, and `items` and `footer` filled.
- `selecting a row changes the selection and nothing else, and does not query`: two taps on the same row, `selectedId` set then cleared, still one query.
- `changing the sort queries once, right away, with the new order`: a sort change is not debounced; the same sort again does not query.

`CountingStore` answers from a four-item list through `filterAndSort`, so the expected lists are easy to write by hand.

## Fix 2: debounce, distinct, cancel

### The problem

With fix 1 done the naive way, every `onQueryChanged` launches a query:

```kotlin
fun onQueryChanged(text: String) {
    _state.update { it.copy(query = text) }
    viewModelScope.launch { search(text, _state.value.sort) }   // one coroutine per keystroke, none cancelled
}
```

Two faults. "bolt" is four queries where one would do. And the four coroutines finish in whatever order the store answers; with a real database the query for "bol" can take longer than the one for "bolt", land later, and leave the screen showing "bol" results under a field that says "bolt". Nothing on screen tells the user.

### The fix

```kotlin
private val queryText = MutableStateFlow("")
private val sortOrder = MutableStateFlow(Sort.NAME)

init {
    viewModelScope.launch {
        searches().collectLatest { (text, sort) -> search(text, sort) }
    }
}

private fun searches(): Flow<Pair<String, Sort>> = combine(
    queryText
        .debounce { text -> if (text.isEmpty()) 0L else DEBOUNCE_MS }
        .distinctUntilChanged(),
    sortOrder,
) { text, sort -> text to sort }
```

Read it as four decisions:

1. `debounce`: a text is passed on only when no newer text arrived for 300 ms. The selector overload gives an empty text a 0 ms wait, so the first list and a cleared field are instant. (`debounce` is `@FlowPreview`; the class opts in.)
2. `distinctUntilChanged` after the debounce: "bo", "bol", back to "bo" within the window settles on "bo", which was already queried. Without this line it runs again. Note that the compiler rejects `distinctUntilChanged` applied directly to a `StateFlow` as deprecated ("has no effect", a `StateFlow` is distinct already); after `debounce` the flow is a plain `Flow`, and the operator is needed.
3. `combine` with the sort: a sort change re-queries at once with the last settled text. The sort is not debounced; a tap on a chip is one event, not a stream.
4. `collectLatest`: when a new pair arrives while `search` is still running, the running `search` is cancelled first. The cancellation lands at the first suspension point. In `SlowStore` that is the `delay`. In `FakeStockStore` the `Thread.sleep` cannot be interrupted, so the cancellation lands when `withContext` returns: it throws, and the `_state.update` after it never runs. Either way the stale result does not reach the screen.

`queryText` and `sortOrder` mirror `UiState.query` and `UiState.sort`. A `StateFlow` emits only when its value changes, so a selection change, which only touches `UiState`, never reaches the pipeline. Deriving the pipeline from `_state.map { it.query }` would work too, but it needs a second `distinctUntilChanged` before the debounce, or every row tap restarts the 300 ms timer.

Why not a hand-kept `Job` (`searchJob?.cancel(); searchJob = launch { ... }`): it does the cancellation but not the debounce or the distinct, and it is one more field to get wrong. The pipeline states the policy in one place.

### The tests

All in virtual time. `advanceTimeBy(n)` runs what is due strictly before now + n and then moves the clock; `runCurrent()` runs what is due now; `advanceUntilIdle()` runs everything; `currentTime` reads the clock.

- `typing three characters within 300 ms makes one query, for the last text`: "b" at 0, "bo" at 100, "bol" at 200, one query at 500 (200 + 300). `currentTime == 500L`.
- `the query waits 300 ms after the last keystroke, and the field does not`: `UiState.query` is "nut" at once; after `advanceTimeBy(300)` still one query; after `advanceUntilIdle()` two queries and `currentTime == 300L`.
- `clearing the field queries without waiting`: "" is queried at the time it was typed.
- `the same text again after a detour is not queried twice`: "bo" queried, then "bol" and "bo" within the window: still two queries in total.
- `a slow query that is cancelled never reaches the state`: `SlowStore` takes 500 ms for "bo" and 10 ms for "bolt". "bo" starts at 300. "bolt" is typed at 301 and settles at 601, which cancels "bo". `finished == ["", "bolt"]`, the final list is the "bolt" result, no collected state ever held the "bo" result, and `currentTime == 611L` (601 + 10; the cancelled 500 ms `delay` is removed from the scheduler, so the clock never reaches 800).

What each mutation of the pipeline breaks: delete `distinctUntilChanged()` and the detour test fails with three queries. Replace `collectLatest` with `collect` and the slow test fails, because the "bo" result lands at 800 and then "bolt" at 810: the screen was wrong for 10 ms and the collected states show it. Replace it with `collect { launch { search(...) } }` and the same test fails with the "bo" result last. Delete the `debounce` line and five tests fail. Make the empty text wait too and six fail, starting with the first load no longer being at time 0.

## Fix 3: the list

### The problem

```kotlin
class StockItem(var id: String, var name: String, var bin: String, var quantity: Int, var unitPriceCents: Long)

LazyColumn { items(items) { item -> StockRow(item, ...) } }
```

Three things, each small on its own:

1. No `key`. Compose identifies a row by its position. When the sort changes, position 7 gets a different item, so every row recomposes and any state inside a row (none here, but a swipe offset or an expanded flag in a real list) stays with the position, not the item. The list also keeps the index, not the item, in view.
2. No `contentType`. Every row here has the same shape, so the cost is small, but a lazy list reuses the composition of a row that scrolled off for a new row of the same type; with no type it has less to go on. One word to add.
3. A `class` with `var` fields. Compose cannot know when a `var` changes, so it marks the class unstable. With strong skipping (default since Kotlin 2.0.20) an unstable parameter is compared by instance, `===`. The store returns new objects on every query, like a database does, so after every query every visible `StockRow` sees a "new" item and recomposes, even when the contents are the same.

Plus the footer sum in composition, which fix 1 already moved.

### The fix

```kotlin
data class StockItem(val id: String, val name: String, val bin: String, val quantity: Int, val unitPriceCents: Long)

items(state.items, key = { it.id }, contentType = { "stock" }) { item -> StockRow(item, ...) }

Text(state.footer, ...)
```

A `data class` of `val` primitives and `String`s is stable without any annotation. Compose compares it with `equals`, so a new object with the same contents skips the row. With `key = { it.id }`, a reorder moves rows instead of rewriting them, and the list keeps the item the user was looking at in view. `footerText` runs once per query in the ViewModel.

`@Immutable` on `UiState` was considered and left out: `UiState` holds a `List`, which Compose treats as unstable, but `StockScreen` is the root and recomposes on every state change anyway. The skipping that matters is at `StockRow`.

### The tests

`StockRulesTest`: `an empty or blank text keeps every item`, `the match ignores case and looks at name and bin`, `sort by name is alphabetical and ignores case`, `sort by quantity puts the lowest stock first and breaks ties by name`, `the total value is quantity times unit price summed in cents`, `the footer groups thousands and always shows two decimals`. Four items, expected lists written as names, expected money written as strings.

### How to measure it

The fix has no unit test. Two ways to get a number, both in `NOTES.md`:

1. Layout Inspector: run the app, open Layout Inspector, turn on "Show Recomposition Counts", scroll to the top so the same rows stay visible, type one character five times and tap one row five times, read the count next to `StockRow`. Expected before: every visible row counts up on every keystroke and every tap. Expected after: a tap moves two rows; a keystroke moves only the rows whose item changed.
2. Compiler report: add `composeCompiler { reportsDestination = layout.buildDirectory.dir("compose_compiler") }` to `app/build.gradle.kts`, build, open `app/build/compose_compiler/`. `classes.txt`: `StockItem` is `unstable` before (every field `var`), `stable` after. `composables.txt`: `StockRow` is `restartable skippable` only after.

This solution was written without an emulator; the expected numbers above follow from the code, and the model `NOTES.md` says so. Take your own.

## Common mistakes the review would have marked

1. Wrapping the query in `remember(state.query, state.sort) { store.query(...) }`. It runs less often, but it still runs on the main thread, still 40 ms, still in composition.
2. Moving the query to the ViewModel with `Dispatchers.IO` hard-coded. The test cannot control it and has to sleep.
3. Fix 1 with a `launch` per keystroke and no cancellation. The stale-result race is in the code now, where it was not before.
4. `debounce` without `distinctUntilChanged`, or `distinctUntilChanged` before the `debounce` only. The detour case queries again.
5. Debouncing the sort too. A chip tap now takes 300 ms to show anything.
6. A hand-kept `Job` with `cancel()` in `onQueryChanged`, and the 300 ms as a `delay` at the top of each launched coroutine. It works, but the policy is spread over three places and the test for "exactly one query" is harder to write.
7. Modelling the slow query with `Thread.sleep` in the test fake. The test dispatcher cannot cancel it and the test takes real time.
8. Keys but a `var` model. Rows stop moving but still recompose on every query, because `===` on new objects is always false.
9. `key = { it.name }`. Names repeat in the sample data (1,179 distinct names for 3,000 items); `LazyColumn` throws on duplicate keys. Keys must be unique; the id is.
10. Calling something faster with no number. The rubric asks for the measurement and the tool.

## What the rubric would say

| Dimension | Score | Why |
|---|---|---|
| Correctness | 5 | Every line of the behaviour contract has a test that fails without it; typing, tapping and sorting no longer block the main thread. |
| Architecture and boundaries | 5 | The composable reads `UiState` only; `StockStore` is an interface; the dispatcher is injected; `filterAndSort`, `totalValueCents` and `footerText` are pure. |
| Code quality and idiom | 5 | One pipeline with `debounce`, `distinctUntilChanged`, `combine`, `collectLatest`; no `Job` bookkeeping; `data class` with `val`s; `key` and `contentType`. |
| Tests | 5 | Virtual time for the debounce, a counting fake for query counts, a `delay`-based fake for cancellation, a state list to prove a stale result never landed; each test broken once. |
| Communication | 5 | `NOTES.md` names what moved and where, separates debounce from cancellation with one symptom each, and gives the measurement method and the expected numbers honestly. |

Total 25 of 25.
