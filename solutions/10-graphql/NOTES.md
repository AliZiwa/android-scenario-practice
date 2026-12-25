# Notes: assignment 10 (model answers)

These are the answers the review expected. Each one is short on purpose.

## 1. In GraphQL an error can arrive with HTTP 200 and with partial data. How does your client represent the three cases?

Every body is parsed into `GraphQlResponse(data: JsonObject?, errors: List<GraphQlError>)` before anyone looks for parts. The three cases are three states of that one type:

- Data only: `data` present, `errors` empty. `PartsApi` parses the page and returns `Loaded`. Test: `data only - data is present and errors is empty`, and every page test.
- Data with errors: both present. The failed field is null inside `data` and the error's `path` says which one. The page is kept; `Part.supplierName` is null for that row and the screen prints "supplier unknown". Tests: `data with errors - both are kept and the path is read`, `a partial error keeps the page and the broken part has no supplier`, `a part without a supplier is shown with the rest of its page`.
- Errors only: `data` absent or JSON null. `PartsApi` returns `Failed` with the first error's message, the ViewModel puts it in `error` and keeps the rows it had. Tests: `errors only - data is null and the message is there`, `an answer with errors and no data fails with the first error message`, `an answer with errors and no data shows the first message and keeps the rows`.

A body that is none of these (an HTML page, a JSON array, an object with neither key) is `Failed("Bad response from the catalog")`; `a body that is not JSON fails without crashing` covers it.

## 2. What did the query look like before and after, and which fields did you drop and why?

Before, no arguments and no variables; 40 parts, 5.5 KB on the first request:

```graphql
{ parts { edges { node { number name price stock supplier { name leadDays } } } } }
```

After, three variables and a page; 20 parts, 2.5 KB:

```graphql
query Parts($search: String, $first: Int!, $after: String) {
  parts(search: $search, first: $first, after: $after) {
    edges { node { number name price stock supplier { name } } }
    pageInfo { hasNextPage endCursor }
  }
}
```

Dropped: `leadDays`, because no line of `PartsScreen` draws it. Kept: `supplier { name }`, because the row shows it. Added: `pageInfo { hasNextPage endCursor }`, because `loadMore()` needs both, and the three arguments, so the server does the search and the paging instead of the phone.

## 3. What would Apollo Kotlin give you that this client does not, and what would it cost?

It gives: generated Kotlin types from the schema, so `supplier` would have been `Supplier?` from the start and the `!!` would have been a compile error, not a crash; validation of the query against the schema at build time, so a typo in a field name fails the build instead of the first request; a normalized cache, so a part shown on two screens is one object updated once; and a `Response` type with `data` and `errors` already separated, which is fix 1 for free.

It costs: a Gradle plugin and a schema file that must be kept in step with the server (a download step in the build, or a stale schema and a confusing error); generated code that adds build time and binary size; the cache, which is a second source of truth with its own rules (cache keys, when to refetch, what "stale" means) that every new team member has to learn; and one more framework between the bug and the person reading the stack trace. For one screen and one query, this hand-written client is smaller to read. For a product with twenty queries, the plugin pays for itself on the first schema change.

## Not finished

Nothing missing. Two things left out on purpose, both written in `SOLUTION.md`: the `loading` guard in `loadMore()` and `loadJob?.cancel()` in `load()` are not tested, because with MockWebServer on the test dispatcher a request runs to the end inside one `advanceUntilIdle()`, so a test cannot stand "between" two taps. A `suspend` fake with a `delay` would make both testable.
