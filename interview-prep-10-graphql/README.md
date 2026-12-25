# Assignment 10: GraphQL

**Area:** GraphQL · **Timebox:** 3 hours · **Branch:** `10-graphql` · **Solution:** [`solutions/10-graphql`](../solutions/10-graphql), read it only after you tried

## Start here

This section is the whole assignment. Read it in five minutes. The "Full brief" section below is the detailed reference for when you work on one specific point.

### What the app is

PartsBook is a one-screen app. It shows a parts catalog: a search field with a "Search" button, a list of parts (number, name, price, stock, supplier), and a "Load more" button at the bottom of the list.

The catalog is a GraphQL service. GraphQL is a way to ask a server for data: there is one endpoint, `POST /graphql`, and the request body carries a text called the query, which lists exactly the fields you want. The answer is JSON in the same shape as the query. Values that change between requests (a search text, a page size) are sent next to the query in an object called `variables`.

There is no real server. A fake one lives inside the app: `FakePartsGraph.kt` is an OkHttp interceptor that answers every request in process, and `FakeCatalog.kt` holds the 40 parts and the rules for answering. You do not change either.

The code is small on purpose. There are 8 Kotlin files in `app/src/main`, under 400 lines in total including comments. Read them all before you start, in this order: `Models.kt`, `PartsQuery.kt`, `PartsApi.kt`, `PartsViewModel.kt`, `PartsScreen.kt`, `FakeCatalog.kt`, `FakePartsGraph.kt`, `MainActivity.kt`. Then read the one test file, `PartsQueryTest.kt`.

### Why no Apollo here

The production choice for GraphQL on Android is Apollo Kotlin: it generates Kotlin classes from the server's schema and your query files, and it has a normalized cache (one copy of each object, shared between queries). This assignment uses a hand-written client over OkHttp and kotlinx.serialization `JsonObject` instead, so that the GraphQL concepts are visible without a Gradle plugin: one endpoint, operations with variables, errors inside a 200 response, over-fetching, and cursor pagination. When you can explain each of those in this small client, Apollo's documentation (see References) is the next step, and question 3 in `NOTES.md` asks what it would give you.

### How the fake catalog behaves

Run the app and do these in order. These are test scenarios, not tasks. The fake counts requests from 1.

| What you do | What you see |
|---|---|
| Open the app (request 1) | 40 parts, every one with a supplier. One answer of about 5.5 KB. |
| Type `bearing`, tap Search | 10 bearings. No request was sent: the filter runs on the phone, over the 40 parts already there. |
| Clear the field, tap Search, tap Load more (request 2) | 80 rows: the same 40 parts twice. |
| Tap Load more again (request 3) | The app crashes with a `NullPointerException` in `parseParts`. From the third request on, the fake's supplier service is down for part `BLT-0017`. The answer is still HTTP 200, `BLT-0017` comes back with `"supplier": null`, and the answer has an `errors` array that says so. Nothing reads it. |

The rules of the fake, for when you change the query: it reads `search`, `first` and `after` from the `variables` object only. `first` defaults to 50 and above 100 the answer has `errors` and no `data`. A cursor is the base64 of the index of the last item in the page (`"19"` is `MTk=`). `search` matches the part number or the name, any case. A field is in the answer when its name appears anywhere in the query text; the fake does not parse GraphQL. Every answer takes 300 ms.

### What is wrong

The app shows the catalog on a good day. Fix these three problems, in this order:

1. **The client treats any HTTP 200 as success and never reads the `errors` array.** In GraphQL a request error and a field error both arrive with HTTP 200. Look at `PartsApi.parts()` and `parseParts()`: `isSuccessful` is the only check, `data` missing means "no parts", and a `supplier` that is null is an exception. For `BLT-0017` the screen crashes with a `NullPointerException`; for an answer with `errors` and no `data` (for example `first` above 100) the screen shows an empty list and no message. Fix: a `GraphQlResponse` type with `data: JsonObject?` and `errors: List<GraphQlError>` in a new file `GraphQl.kt`, parsed before anyone looks for parts. Three cases: data without errors, data with errors (a partial answer: keep the data; the part with a null supplier shows "supplier unknown"), and errors without data (show the first error message in `UiState.error`). A body that is not JSON, or JSON of another shape, is a failure with a message, not a crash. Tests against MockWebServer, a fake HTTP server that runs inside a unit test: a partial error, an answer with errors and no data, a body that is not JSON.
2. **The query over-fetches, and the search runs on the phone.** `PARTS_QUERY` has no arguments and no variables. It asks for every part and every field, including `supplier { leadDays }`, which the screen never shows. `search()` filters the loaded list on the device, so a search can only find what is already loaded. Fix: the search text becomes a `$search` variable, the field selection drops `leadDays`, and the query asks for `first: 20` parts with an `after` cursor so "Load more" fetches the next 20. "Search" sends a request for page 1. Test: `server.takeRequest()` shows a body with a `variables` object that has `search` and `first`, and a query text that does not contain `leadDays`.
3. **"Load more" has no idea where it is.** The query never asks for `pageInfo`, so the ViewModel does not know whether there is a next page or where it starts. Every tap sends the same request and appends the same parts again. Fix: ask for `pageInfo { hasNextPage endCursor }`, keep `endCursor` and `hasNextPage` in the ViewModel, send `after` on "Load more", hide the button when `hasNextPage` is false, and never append the same page twice. Tests: two pages give 40 distinct parts, the second request carries `after`, and a third tap sends no request.

### What to deliver

1. **The three fixes** above.
2. **A test suite that proves each fix**, with no real network, no `Thread.sleep` and no `Dispatchers.IO`. Add `GraphQlTest.kt` for `parseGraphQlResponse` (plain JUnit, no server), `PartsApiTest.kt` for the client against MockWebServer, and `PartsViewModelTest.kt` for the pages and the search with a test dispatcher. Keep `PartsQueryTest.kt` and update it for the new query and parser. For every test, do this check once: break the behaviour it tests, run it, see it fail, restore the behaviour. Say in `NOTES.md` which test you did this with.
3. **`NOTES.md`.** The file has three questions. Answer each in two to five lines. Write it in your own words.

### Rules and time

- No AI-written code and no AI-written notes. Documentation is open.
- Commit as you go. One fix with its tests per commit is a good rhythm.
- Three hours in total. Suggested split: 30 minutes to read the code, run the app and run the four scenarios; 1 hour 30 minutes on the three fixes with their tests; 45 minutes on the "break it and see it fail" check and cleanup; 15 minutes on `NOTES.md`. Stop at 3 hours even if not finished.
- If you run out of time, write in `NOTES.md` what is missing. Two fixes with honest tests beat three fixes with tests that cannot fail.
- What you will learn and how hard this is: see `LEARNING.md` in this folder.
- Out of scope: no Apollo, no Hilt or other DI framework, no Turbine or other library beyond what is in `libs.versions.toml`, no UI tests, no new features. Do not change `FakeCatalog.kt` or `FakePartsGraph.kt`. No search-as-you-type and no debounce; the "Search" button stays.

### When you are done

Work on a branch named `10-graphql`. When you stop, open [`solutions/10-graphql/SOLUTION.md`](../solutions/10-graphql/SOLUTION.md) and compare it with your branch, fix by fix. The "Common mistakes" section at the end is the review you would have received.

---

## Full brief (reference)

### The app in detail

Kotlin, Compose, ViewModel + StateFlow, OkHttp + kotlinx.serialization. No Room, no Navigation, no Retrofit, no Apollo. Same toolchain as assignments 01 to 09 (Gradle 9.6.0, AGP 9.4.1, Kotlin 2.4.20, Compose BOM 2026.09.00, OkHttp 5.5.0, kotlinx.serialization 1.11.0, JDK 17, minSdk 26). Open `interview-prep-10-graphql` in Android Studio as the project root.

Files in `app/src/main/java/dev/aliziwa/partsbook`:

| File | What it does |
|---|---|
| `Models.kt` | `Supplier`, `Part` (with a non-null `supplier`) and `PartsResult` (`Loaded`, `Failed`). Problem 1 starts here. |
| `PartsQuery.kt` | `PARTS_QUERY`, the one query text; `partsRequestBody()`; `parseParts(body)`. Problems 1 and 2 are here. |
| `PartsApi.kt` | `POST /graphql`, blocking, returns a `PartsResult`. Problem 1 is here too: `isSuccessful` is the only check. |
| `PartsViewModel.kt` | Holds `UiState`. `loadMore()` fetches and appends; `search()` filters on the device. Problems 2 and 3. |
| `PartsScreen.kt` | The one Compose screen. You change two lines: the supplier text and when "Load more" shows. |
| `FakeCatalog.kt` | The 40 parts and the rules for answering one request. Pure; a test can call `FakeCatalog.answer(body, supplierDown)` directly. Do not change it. |
| `FakePartsGraph.kt` | The fake endpoint, as an OkHttp interceptor around `FakeCatalog`. Do not change it. |
| `MainActivity.kt` | Builds the real `PartsApi` with `FakePartsGraph` and passes it in. |

The service contract. The schema, in GraphQL's own notation (a `!` means the value is never null; everything else may be null):

```graphql
type Query {
  parts(search: String, first: Int, after: String): PartConnection!
}
type PartConnection { edges: [PartEdge!]!  pageInfo: PageInfo! }
type PartEdge { node: Part!  cursor: String! }
type Part { number: String!  name: String!  price: Float!  stock: Int!  supplier: Supplier }
type Supplier { name: String!  leadDays: Int! }
type PageInfo { hasNextPage: Boolean!  endCursor: String }
```

Three answers you will see, all with HTTP 200:

```json
{"data": {"parts": {"edges": [{"node": {"number": "BLT-0003", "name": "Hex bolt M3 steel", "price": 0.1, "stock": 0, "supplier": {"name": "Acme Fasteners"}}}], "pageInfo": {"hasNextPage": true, "endCursor": "MTk="}}}}
```

```json
{"data": {"parts": {"edges": [{"node": {"number": "BLT-0017", "supplier": null}}]}},
 "errors": [{"message": "supplier service unavailable", "path": ["parts", "edges", 2, "node", "supplier"]}]}
```

```json
{"errors": [{"message": "Variable \"$first\" must be at most 100"}]}
```

Test files in `app/src/test/java/dev/aliziwa/partsbook`: `PartsQueryTest.kt` (the two tests the team has today; both pass, neither has seen an `errors` array), `MainDispatcherRule.kt` (swaps `Dispatchers.Main` for a test dispatcher).

### Behaviour contract

What the app must do when you are finished. Every line can be tested without a device and without waiting, and the review checks each one.

- `parseGraphQlResponse` gives `data` and `errors` for the three cases: data only, data with errors (the error's `path` is kept), errors only (`data` is null, also when the body says `"data": null`). A body that is not JSON, or that is JSON but not an object, throws, and `PartsApi` turns that into `Failed("Bad response from the catalog")`.
- A partial answer is `Loaded`: the page has every part, and the part with a null `supplier` has a null supplier name. The screen shows "supplier unknown" for it and the normal name for the others.
- An answer with errors and no data is `Failed` with the first error's message. The ViewModel puts the message in `error` and keeps the rows it had.
- A non-200 answer is `Failed("Server error <code>")`; an `IOException` is `Failed("No connection")`.
- Every request is `POST /graphql` with a JSON body `{"query": ..., "variables": {"search": ..., "first": 20, "after": ...}}`. The query text has `$search`, `$first` and `$after`, asks for `pageInfo { hasNextPage endCursor }`, asks for `supplier { name }`, and does not contain `leadDays`.
- "Search" sends the trimmed field text as `search` with `after` null, and replaces the rows when the page lands. "Load more" sends the `endCursor` of the last page as `after` and appends. "Load more" keeps the search text the rows were loaded with, even if the field was edited since.
- After the last page, `hasMore` is false, the button is gone, and another `loadMore()` sends no request. Two pages of the full catalog give 40 distinct parts.
- Everything the app does today, it still does: the list loads when the screen opens, and `loading` is true while a request runs.

### Deliverables in detail

1. **Fix 1, the response type.** `GraphQl.kt` holds `GraphQlError(message: String, path: List<String>)`, `GraphQlResponse(data: JsonObject?, errors: List<GraphQlError>)`, `parseGraphQlResponse(body: String): GraphQlResponse` and `graphQlRequestBody(query: String, variables: JsonObject): String`. `PartsApi.parts` parses the GraphQL response first, then looks for `data.parts`; when it is not there, the result is `Failed` with the first error message. `Part.supplier: Supplier` becomes `Part.supplierName: String?`, and the screen shows `supplierName ?: "supplier unknown"`. Put that text in one place (a property on `Part` is enough) so a plain test can check it.
2. **Fix 2, the query.** `PARTS_QUERY` becomes `query Parts($search: String, $first: Int!, $after: String) { parts(search: $search, first: $first, after: $after) { edges { node { number name price stock supplier { name } } } pageInfo { hasNextPage endCursor } } }`. `partsRequestBody(search, first, after)` builds the variables with `buildJsonObject`. `PartsApi.parts(search: String, first: Int, after: String?)`. In a Kotlin raw string, write a dollar sign as `${'$'}`.
3. **Fix 3, the page state.** `PartsPage(parts, hasNextPage, endCursor)` replaces the bare list in `Loaded`. The ViewModel keeps `endCursor: String?`, the search text the rows were loaded with, and one `Job`. `search()` resets the cursor and loads page 1 for the field text; `loadMore()` returns at once when `hasMore` is false or a request is running, otherwise loads with `after = endCursor`. `UiState` gets `hasMore: Boolean`. Page size 20.
4. **Tests.** `GraphQlTest`: the three cases, JSON null data, a body that is not JSON. `PartsApiTest`: MockWebServer with `server.enqueue(MockResponse().setBody(...))`; use `FakeCatalog.answer(partsRequestBody(...), supplierDown = true)` as the body for the partial error, and type the other bodies by hand; `server.takeRequest().body.readUtf8()` for what was sent. `PartsViewModelTest`: `MainDispatcherRule(StandardTestDispatcher())`, the same dispatcher as the ViewModel's `io`, `advanceUntilIdle()` after each action; let MockWebServer answer through a `Dispatcher` that calls `FakeCatalog.answer`, so two pages really are the fake's two pages and `takeRequest()` still shows the cursor. Build the `OkHttpClient` with `retryOnConnectionFailure(false)`.
5. **`NOTES.md`.** Three questions, two to five lines each.

Suggested commit order: `GraphQl.kt` with `GraphQlTest`; fix 1 wired into `PartsApi` and the screen, with `PartsApiTest`; fix 2 with the request test; fix 3 with `PartsViewModelTest`; `NOTES.md`.

### Rubric (1 to 5 each, 20 to pass)

| Dimension | What 5 looks like |
|---|---|
| Correctness | Every line of the behaviour contract holds and has a test that fails without it; the three old problems are gone |
| Architecture and boundaries | `GraphQlResponse` is the only place that knows the envelope; `PartsApi` is the only place that knows HTTP; the ViewModel sees `PartsResult` and nothing else; the page state (cursor, has more, active search) lives in the ViewModel, not in the screen |
| Code quality and idiom | Variables, not string concatenation, for the arguments; a field selection that matches the screen; `PartsPage` as a value; one `Job`; no `!!` on a field the schema says may be null |
| Tests | Plain JUnit for the envelope, MockWebServer for the client, a test dispatcher and the fake catalog for the ViewModel; what was sent is asserted, not only what came back; every test was seen to fail once |
| Communication | `NOTES.md` names the three response cases, shows the query before and after with the dropped field and why, and says what Apollo would add and cost; commits land one fix at a time |

### References

- GraphQL queries, arguments and variables: [Queries](https://graphql.org/learn/queries/) on graphql.org
- Cursor pagination, `edges`, `pageInfo`, `hasNextPage`, `endCursor`: [Pagination](https://graphql.org/learn/pagination/) on graphql.org
- Why an error comes with HTTP 200, and what `message` and `path` mean: [GraphQL specification, Errors](https://spec.graphql.org/October2021/#sec-Errors)
- The production client, and the next step after this assignment: [Apollo Kotlin](https://www.apollographql.com/docs/kotlin)
- Fake HTTP server: [MockWebServer](https://github.com/square/okhttp/blob/master/mockwebserver/README.md)
- Coroutines in tests: [Testing Kotlin coroutines on Android](https://developer.android.com/kotlin/coroutines/test) (StandardTestDispatcher, `Dispatchers.setMain`, `advanceUntilIdle`)
- Fakes, stubs and mocks: [Use test doubles in Android](https://developer.android.com/training/testing/fundamentals/test-doubles)
