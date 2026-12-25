# Pull request #41: Add expense submission and claim history

**Branch:** `feature/expense-submission` into `main` · **Author:** a mid-level engineer on your team · **Commits:** 1 · **Reviewers:** you

## Description

This PR adds the expense claim screen. You enter an amount, pick a category (Travel, Meals, Equipment) and add a receipt note, then tap Submit. The claim is posted to the claims service and appears in the history list under the form, with its id and status. A running total is shown above the list.

Also in this PR:

- `ClaimsApi` with the API key wired in. We can move it to `BuildConfig` later.
- Renamed `Claim.note` to `Claim.receiptNote`. Cosmetic, no behaviour change to existing screens.
- `ClaimsViewModelTest` with two tests, both green.
- A Toast after a successful submit so the user gets feedback.

Tested manually on a Pixel emulator: submitted several claims in each category, the list and the total update correctly. Ready for review.

## Files changed

| File | Change |
|---|---|
| `app/src/main/java/dev/aliziwa/expenses/Models.kt` | `Category` enum added. `Claim.note` renamed to `receiptNote`. |
| `app/src/main/java/dev/aliziwa/expenses/ClaimsApi.kt` | New. `POST /v1/claims` with the API key. |
| `app/src/main/java/dev/aliziwa/expenses/ClaimsViewModel.kt` | New. Form state, submit, history. |
| `app/src/main/java/dev/aliziwa/expenses/ClaimsScreen.kt` | New. The Compose screen. |
| `app/src/test/java/dev/aliziwa/expenses/ClaimsViewModelTest.kt` | New. Two tests. |

Not touched: `FakeClaimsService.kt`, `MainActivity.kt`, Gradle files.

## Commits

| Hash | Message |
|---|---|
| `a1f3c9e` | wip |
