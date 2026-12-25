# Notes: assignment 11 (model answers)

These are the answers the review expected. Each one is short on purpose.

## 1. Which finding did you rank highest, and why?

The API key (row 1, Blocking). It is the only finding that gets worse while the PR waits: the key is in a branch anyone on the team can fetch, so it has to be rotated whatever happens to the PR. The crash on `12,50` (row 2) was close. A crash is loud, every European tester would hit it on day one, and it would be found and fixed within a week. A leaked key is silent: nobody notices until the bill arrives or the service team asks. Loud problems get found; silent ones need a reviewer.

## 2. Which of your comments would you write differently for a junior author and for a senior one?

Comment 3, the money type. For a senior author: "Blocking: `amount: Double`. Cents in a `Long`, or `BigDecimal` scale 2? Total shows `0.30000000000000004` for 0.10 + 0.20." One line; they know why, and giving the explanation reads as a lecture. For a junior author: the version in `REVIEW.md`, with the reproduction first, one sentence on binary floating point, both fixes with a preference, and the display function, because the next question would be "how do I show it then?". What stays the same in both: the word Blocking, the fact, and the proposed fix. Severity never changes with seniority; only the amount of "why" does.

## 3. What did you decide NOT to comment on, and why?

- `Category.label` holds UI text inside a model class. Taste. It is the author's call, and next to three Blocking rows it would be noise.
- "EUR" is a hardcoded string in the screen. That is a product question (do we support other currencies?) for the team, not for this PR. Asked in chat, not in the review.
- The ViewModel builds its own `OkHttpClient` with the fake inside. Every ViewModel in this app does that today, so it is not this author's problem. It is mentioned once, inside row 9's fix, because the rewritten tests need the injection anyway, and it has a follow-up ticket.
- `Dispatchers.Main` being redundant in `launch`. True, but it is the same line as row 4 and would be deleted by row 4's fix; a separate comment would be a second comment on one line.

## Not finished

Nothing missing. One thing left out on purpose: I did not write any of the fixes. The temptation in a review is to open the file and change line 56 yourself. The author learns nothing from that, and the next PR has the same line.
