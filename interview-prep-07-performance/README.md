# Assignment 07: Performance

**Area:** Performance · **Timebox:** 3 hours · **Branch:** `07-performance` · **Solution:** [`solutions/07-performance`](../solutions/07-performance), read it only after you tried

## Start here

This section is the whole assignment. Read it in five minutes. The "Full brief" section below is the detailed reference for when you work on one specific point.

### What the app is

StockRoom is a one-screen app. It shows a stockroom's inventory: 3,000 items, each with an id, a name, a bin, a quantity and a unit price. You type in the search field to filter the list by name or bin. Two chips sort the list by name or by quantity. Tapping a row highlights it. A footer says "N items, total value X".

There is no network in this one. The data lives in memory. A fake store (`FakeStockStore.kt`) holds the list and answers queries. Each query sleeps 40 ms to stand in for a real database. You do not fix the sleep.

The code is small on purpose. There are 7 Kotlin files in `app/src/main`, under 300 lines in total including comments. Read them all before you start, in this order: `Models.kt`, `StockRules.kt`, `SampleStock.kt`, `FakeStockStore.kt`, `StockViewModel.kt`, `StockScreen.kt`, `MainActivity.kt`. There are no tests yet. The test folder has only `MainDispatcherRule.kt`.

### How the fake store behaves

Run the app and try these. These are test scenarios, not tasks.

| What you do | What you see |
|---|---|
| Nothing, the app just opened | 3,000 items sorted by name. Footer: "3000 items, total value 38,405,658.32". |
| Type `bolt` | 299 items. Type it fast on an emulator and watch the field lag behind your fingers. |
| Type `A-12` | 15 items, the bin match. |
| Type `zzz` | 0 items. Footer: "0 items, total value 0.00". |
| Tap "By quantity" | The same items, lowest stock first. Items with 0 pcs are at the top. |
| Scroll down, then tap "By quantity" | The list shows different rows at the same scroll position. |
| Tap a row | The row is highlighted. Notice the short freeze on each tap. |

Every query takes 40 ms. The data is the same on every run (`SampleStock` uses a fixed random seed), so numbers you measure today can be compared with numbers you measure after your fix.

### What is wrong

The app works and shows the right numbers. It is slow in ways that matter to a user, and nothing is tested. Fix these three problems, in this order:

1. **The query runs inside the composable, on the main thread, on every recomposition.** Look at `StockScreen`: `viewModel.store.query(state.query, state.sort)` is called in the body of the composable. Every recomposition runs a 40 ms blocking query on the main thread. A keystroke is a recomposition. A tap on a row is a recomposition, because `selectedId` changes, even though the list does not change. The footer total is also summed in the body. Fix: move the query into the ViewModel, run it on an injected `CoroutineDispatcher` (default `Dispatchers.IO`), and put the result in `UiState` (`items`, `footer`). The composable only reads `UiState`. Put the store behind a small interface `StockStore` so a test can pass a fake. Test: with a counting fake store, prove that a sort change makes exactly one query and that selecting a row makes none.
2. **Every keystroke is a query, and no query is ever cancelled.** Type "bolt": four keystrokes, four queries. Today those are four 40 ms freezes. Once you move the query to a background dispatcher in fix 1, a new fault appears: without cancellation, an older, slower query can finish after a newer one and overwrite it. Type "bolt" fast and the list can end up showing the results for "bol". Fix: keep the typed text in a `MutableStateFlow<String>`, `debounce(300)` it, `distinctUntilChanged()` it, combine it with the sort, and collect with `collectLatest` so the previous query is cancelled when a new value arrives. Tests, all in virtual time: typing three characters within 300 ms makes exactly one query, for the last text; the query waits 300 ms after the last keystroke; the same text again after a detour makes no second query; a slow query for "bo" that is cancelled never reaches the state when "bolt" is typed (model the slow query with `delay` in a fake store, never with `Thread.sleep`).
3. **Every row recomposes on every change, and the list loses its place when it reorders.** `LazyColumn` has no `key` and no `contentType`. `StockItem` is a `class` with `var` fields, which Compose treats as unstable, so a row cannot be skipped by comparing its contents. The store returns new objects on every query, like a real database, so after every query every visible row recomposes. Fix: `key = { it.id }` and `contentType` on `items(...)`, `StockItem` becomes a `data class` with `val` fields, and the footer text is computed once per query in the ViewModel (a pure `footerText` function in `StockRules.kt`) instead of in the footer composable. This fix cannot be unit tested. Instead: measure before and after with the Layout Inspector's recomposition counts (or a Compose compiler report), write the numbers in `NOTES.md`, and write `StockRulesTest.kt` for the pure functions `filterAndSort` (empty query, case-insensitive match, both sort orders) and `footerText`.

### What to deliver

1. **The three fixes** above.
2. **A test suite that proves fixes 1 and 2**, with no `Thread.sleep`, no `Dispatchers.IO` and no real waiting. File name `StockViewModelTest.kt`. Add `StockRulesTest.kt` for the pure functions. For every test, do this check once: break the behaviour it tests, run it, see it fail, restore the behaviour. Say in `NOTES.md` which test you did this with.
3. **A measurement for fix 3.** One number before, one number after, and how you got them. Two to five lines in `NOTES.md`.
4. **`NOTES.md`.** The file has three questions. Answer each in two to five lines. Write it in your own words.

### Rules and time

- No AI-written code and no AI-written notes. Documentation is open.
- Commit as you go. One fix with its tests per commit is a good rhythm.
- Three hours in total. Suggested split: 30 minutes to read the code, run the app on an emulator, and take the "before" recomposition counts; 1 hour 30 minutes on the three fixes with their tests; 45 minutes on the "after" measurement and the "break it and see it fail" check; 15 minutes on `NOTES.md`. Stop at 3 hours even if not finished.
- If you run out of time, write in `NOTES.md` what is missing. Two fixes with honest tests beat three fixes with tests that cannot fail.
- What you will learn and how hard this is: see `LEARNING.md` in this folder.
- Out of scope: no Hilt or other DI framework, no Paging, no Room, no new libraries beyond what is in `libs.versions.toml`, no UI tests, no new features. Do not change the 40 ms in `FakeStockStore`; you may change the store's signature so it fits your `StockStore` interface.

### When you are done

Work on a branch named `07-performance`. When you stop, open [`solutions/07-performance/SOLUTION.md`](../solutions/07-performance/SOLUTION.md) and compare it with your branch, fix by fix. The "Common mistakes" section at the end is the review you would have received.

---

## Full brief (reference)

### The app in detail

Kotlin, Compose, ViewModel + StateFlow. No network, no Room, no Navigation. Same toolchain as assignments 01 to 06 (Gradle 9.6.0, AGP 9.4.1, Kotlin 2.4.20, Compose BOM 2026.09.00, JDK 17, minSdk 26). Open `interview-prep-07-performance` in Android Studio as the project root. OkHttp and MockWebServer are in the version catalog but this assignment does not use them.

Files in `app/src/main/java/dev/aliziwa/stockroom`:

| File | What it does |
|---|---|
| `Models.kt` | `StockItem` (a `class` with `var` fields, part of problem 3) and `Sort` (`NAME`, `QUANTITY`). |
| `StockRules.kt` | `filterAndSort(items, text, sort)`, a pure function, and `formatMoney(cents)`. Correct, untested. Fix 3 adds `footerText` here. |
| `SampleStock.kt` | Builds the 3,000 items with a fixed random seed. Not part of the exercise. |
| `FakeStockStore.kt` | Holds the list. `query(text, sort)` sleeps 40 ms, then calls `filterAndSort` and returns new objects. The sleep is not part of the exercise. |
| `StockViewModel.kt` | Holds `UiState` (`query`, `sort`, `selectedId`) and exposes the store. Problems 1 and 2 are fixed here. |
| `StockScreen.kt` | The one Compose screen. Calls the store in the body (problem 1), has a `LazyColumn` without keys and sums the total in the footer (problem 3). |
| `MainActivity.kt` | Creates the ViewModel. After fix 1 this is where the real store is built and passed in. |

Test files in `app/src/test/java/dev/aliziwa/stockroom`: `MainDispatcherRule.kt` only (swaps `Dispatchers.Main` for a test dispatcher). The team has no tests for this screen.

### Behaviour contract

What the app must do when you are finished. Every line except the last two can be tested without a device and without waiting, and the review checks each one.

- At start the ViewModel queries once with an empty text and `Sort.NAME`. `UiState.items` holds the result and `UiState.footer` holds "3000 items, total value 38,405,658.32" (with the sample data).
- `onQueryChanged(text)` updates `UiState.query` at once and does not query at once. One query runs 300 ms after the last change, with the last text. An empty text is queried without waiting, so clearing the field is instant.
- The same text twice in a row (as seen after the debounce) is not queried twice. Typing "bo", then "bol", then deleting back to "bo" within 300 ms makes one query, for "bo".
- `onSortChanged(sort)` queries at once with the new order. Setting the same sort again does not query.
- A query that is still running when a newer query starts is cancelled, and its result never reaches `UiState`.
- `onItemSelected(id)` changes `selectedId` and nothing else, and causes no query. Selecting the same id again clears it.
- `filterAndSort`: an empty or blank text keeps every item; the match ignores case and looks at `name` and `bin`; `Sort.NAME` is alphabetical ignoring case; `Sort.QUANTITY` puts the lowest quantity first and orders equal quantities by name.
- `footerText(items)` is "N items, total value X" where X has two decimals and thousands grouped with a comma. The empty list gives "0 items, total value 0.00".
- No composable calls the store. No test uses `Thread.sleep`, `Dispatchers.IO` or a real clock. The suite runs in under two seconds.
- `StockItem` is immutable. `LazyColumn` uses `key = { it.id }` and a `contentType`. (Checked by reading, not by a test.)
- Scrolling the list while typing does not stutter on an emulator, and a tap on a row no longer freezes. (Checked by hand.)

### Deliverables in detail

1. **Fix 1, the query leaves the composable.** An interface `StockStore` with `suspend fun query(text: String, sort: Sort): List<StockItem>`. `FakeStockStore` implements it; its 40 ms sleep stays. Constructor: `StockViewModel(store: StockStore, io: CoroutineDispatcher = Dispatchers.IO)`. The ViewModel calls `withContext(io) { store.query(text, sort) }` and writes `items` and `footer` into `UiState`. `MainActivity` builds `FakeStockStore(SampleStock.items())` and passes it in through a `viewModelFactory`. In tests, `io` is `mainDispatcher.dispatcher` and `store` is a fake you write in the test file: a `CountingStore` that records every `(text, sort)` it was asked for and answers from a small fixed list.
2. **Fix 2, debounce and cancellation.** A private `MutableStateFlow<String>` for the text and one for the sort. The pipeline, started once in `init`: the text flow, `debounce` (300 ms, 0 ms for an empty text), `distinctUntilChanged`, `combine` with the sort flow, `collectLatest { (text, sort) -> search(text, sort) }`. `debounce` is marked `@FlowPreview`; opt in. Tests use `advanceTimeBy`, `runCurrent`, `advanceUntilIdle` and `currentTime`. For the cancellation test write a `SlowStore` whose `query` does `delay(millisFor(text))` and records which queries started and which finished; collect every `UiState` into a list in `backgroundScope` and assert that no state ever held the "bo" result.
3. **Fix 3, the list.** `data class StockItem(val id: String, val name: String, val bin: String, val quantity: Int, val unitPriceCents: Long)`. In `StockScreen`: `items(state.items, key = { it.id }, contentType = { "stock" }) { ... }`. `footerText(items: List<StockItem>): String` in `StockRules.kt`, called in the ViewModel after each query, read from `state.footer` in the screen. Measure: Android Studio, Layout Inspector, enable "Show Recomposition Counts", type one character, read the count on `StockRow` before and after. Or add `composeCompiler { reportsDestination = layout.buildDirectory.dir("compose_compiler") }` to `app/build.gradle.kts`, build, and read `classes.txt` (is `StockItem` stable?) and `composables.txt` (is `StockRow` skippable?).
4. **Tests.** `StockViewModelTest.kt`: `MainDispatcherRule(StandardTestDispatcher())`, `advanceUntilIdle()` after each action, one small `viewModel(store)` helper. `StockRulesTest.kt`: plain JUnit, small hand-written lists, expected values typed by hand.
5. **`NOTES.md`.** Three questions, two to five lines each.

Suggested commit order: fix 1 with `StockStore`, the counting fake and its tests; fix 2 with the debounce tests; fix 2 cancellation with the slow fake; fix 3 (data class, keys, footer) with `StockRulesTest`; `NOTES.md` with the measurement.

### Rubric (1 to 5 each, 20 to pass)

| Dimension | What 5 looks like |
|---|---|
| Correctness | Every line of the behaviour contract holds and has a test that fails without it; typing, tapping and sorting no longer freeze the screen |
| Architecture and boundaries | The composable reads `UiState` and nothing else; the store is behind an interface; the dispatcher comes in through the constructor; `filterAndSort` and `footerText` are pure functions |
| Code quality and idiom | `debounce` + `distinctUntilChanged` + `collectLatest`, not a `launch` per keystroke and not a hand-kept `Job`; an immutable `data class`; `key` and `contentType`; no catch-all; names say what things are |
| Tests | Virtual time for the debounce; a counting fake for "how many queries"; a `delay`-based fake for cancellation; no sleeps; every test was seen to fail once |
| Communication | `NOTES.md` names what moved out of composition and where it went, explains debounce and cancellation as two different things, and gives the before and after numbers with the tool used |

### References

- Compose performance overview: [Jetpack Compose performance](https://developer.android.com/develop/ui/compose/performance) (avoid expensive calculations in composition, help lazy layouts with `key` and `contentType`)
- Keys and content types in lazy lists: [Lists and grids](https://developer.android.com/develop/ui/compose/lists) (sections "Item keys" and "Consider adding contentType")
- Why a `var` makes a class unstable, and strong skipping: [Stability in Compose](https://developer.android.com/develop/ui/compose/performance/stability)
- Recomposition counts and compiler reports: [Diagnose stability issues](https://developer.android.com/develop/ui/compose/performance/stability/diagnose)
- The operator: [`debounce`](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/debounce.html) (the overload with a timeout selector is what makes an empty text instant)
- Why a cancelled coroutine stops where it suspends: [Cancellation and timeouts](https://kotlinlang.org/docs/coroutines-cancellation.html)
- Virtual time in tests: [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test) (`StandardTestDispatcher`, `advanceTimeBy`, `runCurrent`, `advanceUntilIdle`)
- Collecting a `StateFlow` into a list in a test: [Testing Kotlin flows on Android](https://developer.android.com/kotlin/flow/test)
- Fakes, stubs and mocks: [Use test doubles in Android](https://developer.android.com/training/testing/fundamentals/test-doubles)
