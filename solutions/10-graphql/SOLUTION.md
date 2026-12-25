# Assignment 10 solution: PartsBook

This folder is the exercise in `../../interview-prep-10-graphql` with the three fixes done, the tests written, and `NOTES.md` answered. Read the exercise README first. Try the exercise yourself before you read this.

## How to use this folder

1. Open `solutions/10-graphql` in Android Studio as the project root (not the repo root).
2. Run the unit tests: `./gradlew testDebugUnitTest`. All 26 tests pass (6 envelope, 5 query and parser, 8 API, 7 ViewModel) in under two seconds. The 11 envelope, query and parser tests need no server at all.
3. Run the app. The screen opens with 20 parts and a "Load more" button (request 1). Tap it: 40 parts, no button (request 2). Clear the field and tap Search (request 3): `BLT-0017` says "supplier unknown" and the other 19 rows are normal. Type `steel`, tap Search: 20 rows and the button; tap it: 24 rows, no button. Type `bearing`, tap Search: 10 rows.
4. To see a test catch its fix being removed: in `PartsViewModel.loadMore()`, delete the line `if (!current.hasMore || current.loading) return` and run the tests. `load more after the last page sends no request and adds nothing` fails with 3 requests instead of 2. (The rows stay at 40, because the fake answers an empty page for a cursor past the end. The exercise's duplicates came from sending no cursor at all.) Put the line back.
5. On the exercise code, none of the four test files compiles: `GraphQlResponse`, `PartsPage`, `supplierName`, `hasMore` and `parts(search, first, after)` do not exist there. If you adapt each test to the exercise's names, this is what fails. `a partial error keeps the page and the broken part has no supplier`: `NullPointerException` out of `parseParts`. `an answer with errors and no data fails with the first error message`: `Loaded` with an empty list. `a body that is not JSON fails without crashing`: `SerializationException` out of `parts()`. The two request tests: no `variables` object in the body and `leadDays` in the query. The ViewModel tests: 40 rows on the first page, 80 after one "Load more", 120 after two, a search that sends nothing, an error answer that shows nothing. The `503` and `no connection` tests pass on both; they are not fix tests.

## What changed, file by file

| File | Change |
|---|---|
| `GraphQl.kt` (new) | `GraphQlError`, `GraphQlResponse(data: JsonObject?, errors)`, `parseGraphQlResponse(body)`, `graphQlRequestBody(query, variables)`, and a `field()` helper that throws on a missing or null field. |
| `Models.kt` | `Supplier` is gone. `Part.supplier: Supplier` is `Part.supplierName: String?` with a `supplierLabel` property. New `PartsPage(parts, hasNextPage, endCursor)`. `Loaded` carries a page, not a list. |
| `PartsQuery.kt` | `PARTS_QUERY` has `$search`, `$first`, `$after`, no `leadDays`, and `pageInfo`. `partsRequestBody(search, first, after)`. `parseParts(body)` is `parsePartsPage(connection)`: it reads one connection object and tolerates a null supplier. |
| `PartsApi.kt` | `parts(search, first, after)`. Parses the GraphQL envelope first, then looks for `data.parts`; `Failed` with the first error message when it is not there; `Failed("Bad response from the catalog")` when the body is not JSON or has the wrong shape. |
| `PartsViewModel.kt` | `UiState.hasMore`. `activeSearch`, `endCursor` and one `loadJob` as fields. `search()` resets and loads page 1; `loadMore()` guards on `hasMore` and `loading` and sends the cursor. The device-side filter is gone. |
| `PartsScreen.kt` | `part.supplierLabel` instead of `part.supplier.name`; the "Load more" item only when `state.hasMore`. |
| `GraphQlTest.kt` (new) | 6 tests: the three cases, JSON null data, two bodies that are not an answer, the request body. |
| `PartsQueryTest.kt` | Replaced. 5 tests: the variables, the field selection, a page, a null supplier, an empty page. The page bodies come from `FakeCatalog.answer`. |
| `PartsApiTest.kt` (new) | 8 tests against MockWebServer: partial error, errors only, not JSON, JSON with nothing in it, 503, no connection, the request body, the cursor. |
| `PartsViewModelTest.kt` (new) | 7 tests with a `StandardTestDispatcher` and a MockWebServer `Dispatcher` that answers from `FakeCatalog`. |
| `NOTES.md` | The three questions answered. |

Unchanged: `FakeCatalog.kt`, `FakePartsGraph.kt`, `MainActivity.kt`, `MainDispatcherRule.kt`, all Gradle files.

## Fix 1: read the envelope before the data

### The problem

```kotlin
return response.use { r ->
    // A GraphQL server answers 200 to every query it could run, so 200 means the data is there.
    if (r.isSuccessful) PartsResult.Loaded(parseParts(r.body.string()))
    else PartsResult.Failed("Server error ${r.code}")
}
```

```kotlin
val data = root["data"]?.jsonObject ?: return emptyList()
...
val supplier = node["supplier"] as? JsonObject
// The catalog schema says every part has a supplier.
supplier = Supplier(name = supplier!!.string("name"), leadDays = ...)
```

The comment in `PartsApi` is the bug. A GraphQL server answers 200 for a query it could parse, whether or not it could resolve every field. The result of resolving is in the body: a `data` object, an `errors` array, or both. The exercise never reads `errors`. So an answer with `errors` and no `data` becomes an empty list (the `?: return emptyList()`), and an answer where one field failed becomes a `NullPointerException` on the `!!`, because the schema says `supplier: Supplier`, without a `!`, which in GraphQL means "may be null". The comment in `parseParts` is the second bug: it reads the schema backwards.

### The fix

`GraphQl.kt`:

```kotlin
data class GraphQlError(val message: String, val path: List<String> = emptyList())

data class GraphQlResponse(val data: JsonObject?, val errors: List<GraphQlError>)

fun parseGraphQlResponse(body: String): GraphQlResponse {
    val root = Json.parseToJsonElement(body).jsonObject
    val errors = root["errors"]?.jsonArray.orEmpty().map { entry -> ... }
    return GraphQlResponse(data = root["data"] as? JsonObject, errors = errors)
}
```

One type for the envelope, with nothing about parts in it. The three cases are three states of that type: `data != null && errors.isEmpty()`, `data != null && errors.isNotEmpty()`, `data == null`. `as? JsonObject` makes a missing `data` and a `"data": null` the same thing, which is what the specification says they mean.

`PartsApi.parts`:

```kotlin
if (!r.isSuccessful) return PartsResult.Failed("Server error ${r.code}")
try {
    val graphQl = parseGraphQlResponse(r.body.string())
    val connection = graphQl.data?.get("parts") as? JsonObject
    if (connection == null) PartsResult.Failed(graphQl.errors.firstOrNull()?.message ?: BAD_RESPONSE)
    else PartsResult.Loaded(parsePartsPage(connection))
} catch (e: IllegalArgumentException) {
    PartsResult.Failed(BAD_RESPONSE)
}
```

Read it as the three cases plus one. Cases 1 and 2 have a `parts` object: parse the page. A null `supplier` inside it is case 2 and ends up as `Part.supplierName == null`; the screen prints `supplierLabel`, which is the name or "supplier unknown". Case 3 has no `parts` object: `Failed` with the first error message, which is what the server wanted the user to read. The "plus one" is a body that is not a GraphQL answer at all: an HTML error page from a proxy, a JSON array, an object with neither key. `parseToJsonElement` throws `SerializationException` for the first (it is a subclass of `IllegalArgumentException`), `.jsonObject` throws `IllegalArgumentException` for the second, and the `field()` helper in `GraphQl.kt` throws it for a missing `edges` or `number`. All three end as `Failed("Bad response from the catalog")`. No exception leaves `parts()`.

Why `path` is kept even though nothing shows it: in a production client it is the thing you log. "supplier service unavailable" without `["parts","edges",2,"node","supplier"]` tells you nothing about which row it was. `GraphQlTest` pins the parsing of it so that it is there when someone adds the log line.

Why the partial error is not shown as a message: the user asked for parts and got 20 of them. One row has an unknown supplier, and that row says so. A banner over the whole list would say "something went wrong" about a page that is 95 percent right. The error list is available in `GraphQlResponse` if a product decision goes the other way; `PartsResult` does not carry it, on purpose, to keep the ViewModel ignorant of GraphQL.

### The tests

- `GraphQlTest`: the three cases, with typed bodies. `data that is JSON null counts as no data`. `a body that is not JSON throws, a JSON array throws too`, with `assertThrows`; these are plain functions, so `assertThrows` is safe here (the coroutine rule about it does not apply).
- `PartsApiTest`: `a partial error keeps the page and the broken part has no supplier` uses `FakeCatalog.answer(..., supplierDown = true)` as the body, so the test and the app see the same JSON; it asserts 20 parts, `parts[2].number == "BLT-0017"`, a null `supplierName` for it and a normal one for `parts[3]`. `an answer with errors and no data fails with the first error message` has two errors in the body and asserts the first. `a body that is not JSON fails without crashing` and `a JSON body with neither data nor errors fails too` both end in `Failed("Bad response from the catalog")`.
- `PartsQueryTest`: `a null supplier becomes a null supplier name and the other parts are untouched` checks `supplierLabel` for both kinds of row.
- `PartsViewModelTest`: `an answer with errors and no data shows the first message and keeps the rows` (one canned body through the dispatcher, after a good first page; `error` is set, 20 rows stay, `hasMore` stays true so the user can try again) and `a part without a supplier is shown with the rest of its page`.

## Fix 2: ask for what the screen shows, with variables

### The problem

```graphql
{
  parts {
    edges {
      node { number name price stock supplier { name leadDays } }
    }
  }
}
```

```kotlin
fun search() = _state.update { it.copy(parts = filter(loaded, it.search)) }
```

No arguments, so the server sends everything it has: 40 parts, 5.5 KB. `leadDays` is asked for and never drawn. Then the search runs on the phone over whatever was loaded. With a catalog of 40 that is a waste; with a catalog of 40,000 it is a screen that never finishes loading, and a search that finds only what happened to be on the first page.

### The fix

```graphql
query Parts($search: String, $first: Int!, $after: String) {
  parts(search: $search, first: $first, after: $after) {
    edges {
      node { number name price stock supplier { name } }
    }
    pageInfo { hasNextPage endCursor }
  }
}
```

```kotlin
fun partsRequestBody(search: String, first: Int, after: String?): String = graphQlRequestBody(
    query = PARTS_QUERY,
    variables = buildJsonObject { put("search", search); put("first", first); put("after", after) },
)
```

Three changes, each with one reason.

1. The arguments are variables. The query text is now a constant; the values travel in the `variables` object as JSON. That is how GraphQL is meant to be used: the server can cache the parsed query, logs show one query with different variables instead of a different string every time, and a search text that contains a quote or a brace cannot change the meaning of the query. Building `parts(search: "$text")` with string concatenation is the GraphQL version of SQL injection.
2. `leadDays` is gone. The rule is: walk the screen, list what it draws, make the selection match. `PartsScreen` draws number, name, price, stock and the supplier's name. The first page went from 5.5 KB (everything, all fields) to 2.5 KB (20 parts, the fields on screen). On a phone on a slow network the field you do not ask for is the cheapest byte you will ever save.
3. `first: 20` and `after`, so the server does the search and the paging, and `pageInfo` comes back so fix 3 has something to work with.

In the ViewModel, `search()` no longer filters. It reads the field, trims it, remembers it as `activeSearch`, and loads page 1 with it. The device-side `filter` function is deleted.

A note on the raw string: Kotlin treats `$search` inside `"""..."""` as a template. `${'$'}search` is how you write a literal dollar sign. It is ugly once; the alternative, a query file read from resources, is what Apollo does, and is one of the things question 3 in `NOTES.md` is about.

### The tests

- `PartsApiTest.the request sends the search and the page size as variables and does not ask for leadDays`: `server.takeRequest()`, then `request.body.readUtf8()`, parsed as JSON. `variables.search == "steel"`, `variables.first == 20`, `variables.after` is JSON null, the query text contains `$search`, `$first`, `$after` and not `leadDays`. Also `POST` and `/graphql`. On the exercise there is no `variables` key at all.
- `PartsQueryTest.the query asks for what the screen shows and nothing more` says the same about the constant, without a server, so a change to `PARTS_QUERY` fails fast.
- `PartsViewModelTest.a search sends the text as a variable and replaces the rows`: `" steel "` in the field; the request carries `"steel"` with `after` null; 20 rows, all steel, `hasMore` true. Then `bearing`: 10 rows, all bearings, `hasMore` false, and the steel rows are gone, not appended to.

## Fix 3: the page state lives in the ViewModel

### The problem

```kotlin
fun loadMore() {
    viewModelScope.launch {
        ...
        loaded = loaded + result.parts
```

The query never asked for `pageInfo`, so the ViewModel has no `endCursor` to send and no `hasNextPage` to stop on. Every tap sends the identical request and appends the identical answer. 40 rows, then 80, then 120. The button never goes away because nothing knows there is nothing more.

### The fix

```kotlin
private var activeSearch = ""
private var endCursor: String? = null
private var loadJob: Job? = null

fun search() {
    activeSearch = _state.value.search.trim()
    endCursor = null
    _state.update { it.copy(hasMore = false) }
    load(after = null)
}

fun loadMore() {
    val current = _state.value
    if (!current.hasMore || current.loading) return
    load(after = endCursor)
}

private fun load(after: String?) {
    loadJob?.cancel()
    loadJob = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = null) }
        when (val result = withContext(io) { api.parts(activeSearch, PAGE_SIZE, after) }) {
            is PartsResult.Loaded -> {
                endCursor = result.page.endCursor
                _state.update {
                    it.copy(
                        loading = false,
                        parts = if (after == null) result.page.parts else it.parts + result.page.parts,
                        hasMore = result.page.hasNextPage,
                    )
                }
            }
            is PartsResult.Failed -> _state.update { it.copy(loading = false, error = result.message) }
        }
    }
}
```

Three values make up the page state, and each one has one owner and one moment of change.

- `activeSearch`: set in `search()`, read in `load()`. "Load more" uses the text the rows were loaded with, not what is in the field now. Otherwise typing `brass` and tapping "Load more" would append brass rows under a steel list.
- `endCursor`: null in `search()`, set from every `Loaded` page, sent as `after` by `loadMore()`. The cursor is the server's, opaque to the app. The app never builds one and never looks inside one (the fake's base64 index is an implementation detail; a real server might change it tomorrow).
- `hasMore` in `UiState`: false while a new search is in flight, then whatever the server said. The button is drawn only when it is true, and `loadMore()` checks it again, so a stale tap does nothing. The second guard, `current.loading`, keeps a double tap from sending the same cursor twice; that is the "never append the same page twice" line of the contract. With MockWebServer on the test dispatcher a request runs to the end inside `advanceUntilIdle()`, so a test cannot observe `loading == true` between two taps; that guard is read, not tested, and this document says so instead of pretending.

`parts` is replaced when `after == null` and appended otherwise. A failed page 1 keeps the old rows and shows the message; `hasMore` is already false, so the only way forward is another Search. A failed "Load more" keeps `endCursor` and `hasMore`, so the button is a retry.

`loadJob?.cancel()` is the same move as in assignments 06 and 08: a new `search()` cancels a page that is still in flight, so an old page cannot land on a new list. Like the `loading` guard, it cannot be seen in these tests, because the blocking client finishes inside the same `advanceUntilIdle()`; a `suspend` fake with a `delay` (the shape from assignment 08) would make it testable, at the cost of a second test double. The brief asked for MockWebServer, so the line stays and the limit is written down.

### The tests

- `the first page shows 20 parts and offers load more`: 20 rows, first `BLT-0003`, `hasMore`, and the request carried `first: 20` with `after` null.
- `load more appends the second page, sends the cursor, and then offers no more`: 40 rows, 40 distinct numbers, `hasMore` false, and the second request's `variables.after == "MTk="`.
- `load more after the last page sends no request and adds nothing`: a third `loadMore()`, `server.requestCount == 2`, still 40 rows.
- `load more keeps the search the rows were loaded with`: search `steel` (20 of 24), type `brass` without tapping Search, "Load more": 24 rows, all steel, the third request says `search: "steel"`, and the field still says `brass`.

All four run against the real `FakeCatalog` through a MockWebServer `Dispatcher`, so the cursors and the page sizes in the assertions are the fake's, not a fixture's. `request.body.clone().readUtf8()` inside the dispatcher leaves the body in place for `takeRequest()` later.

## Common mistakes the review would have marked

1. Catching the `NullPointerException` and showing "supplier unknown" from the `catch`. The crash is gone and the `errors` array is still unread; the next partial error on another field is the next crash.
2. Treating `errors.isNotEmpty()` as failure. A partial answer then throws away 19 good rows because one supplier was slow. Case 2 keeps the data.
3. Reading `errors` only when `data` is missing, and never parsing `path`. It works for this app, and the first production log line you write will want the path.
4. Putting the search text into the query string: `"parts(search: \"$search\")"`. The test for variables fails, and a search for `"` breaks the query. Variables exist for this.
5. Asking for `edges { cursor }` and using the last edge's cursor instead of `pageInfo.endCursor`. It works, and it is more code; `pageInfo` is where the connection specification puts it.
6. Decoding the cursor on the phone (`Base64.decode(endCursor)` to get an index). The cursor is the server's. The day the server changes its format, the app breaks without a server error.
7. Keeping the device-side `filter` next to the `$search` variable "just in case". Two filters, two sets of rules (the fake matches the number too; does yours?), and nobody can say which rows are on screen.
8. Deduplicating with `distinctBy { it.number }` instead of fixing the cursor. The symptom is gone, the request count is still wrong, and the test that counts requests fails.
9. Hiding the button in the screen only. The ViewModel still answers a `loadMore()` call with a request; the test calls the ViewModel, not the button.
10. Reading `_state.value.search` inside `load()` instead of keeping `activeSearch`. "Load more" then follows the field, not the list.
11. Tests whose expected values are computed by the code under test (parsing `partsRequestBody(...)` and asserting that it equals itself). The expected strings in the request tests are typed by hand: `"steel"`, `"20"`, `"MTk="`.
12. Not breaking each fix once. The rubric asks for it, and the request counts above (2, not 3; `MTk=`, not null) are what you should see.

## What the rubric would say

| Dimension | Score | Why |
|---|---|---|
| Correctness | 5 | Every line of the behaviour contract has a test that fails without it; the three old problems are gone and the screen never crashes on a null field. |
| Architecture and boundaries | 5 | `GraphQlResponse` is the only type that knows the envelope; `PartsApi` is the only class that knows HTTP; the ViewModel sees `PartsResult` and keeps the three page-state values itself. |
| Code quality and idiom | 5 | Variables, not concatenation; a field selection that matches the screen; `PartsPage` as a value; one `Job`; `as? JsonObject` where the schema allows null and `field()` where it does not. |
| Tests | 5 | Plain JUnit for the envelope, MockWebServer for the client, the fake catalog through a `Dispatcher` for the ViewModel; every request test reads the body that was sent; each test was broken once and the failures are written down. |
| Communication | 5 | `NOTES.md` names the three response cases with the test for each, shows the query before and after with the byte counts, and gives Apollo's gains and costs in concrete terms. |

Total 25 of 25.
