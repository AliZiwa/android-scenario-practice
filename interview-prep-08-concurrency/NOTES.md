# Notes: assignment 08

Answer each question in two to five lines, in your own words. Replace the text under each heading. Write this after the code, when you know what you did.

## 1. What does structured concurrency mean in this ViewModel, in two sentences, and where did the exercise break it?

Say who the parent of each coroutine is, what happens to the children when the parent is cancelled, and what happens to the siblings when one child fails. Then point at the lines in the exercise code that broke those rules, and say what each one cost (a leaked load, a dropped tap, a lost section).

## 2. Why is a sealed result better than an exception for an expected failure like a 503?

Say what the exercise did with the 503 and what it cost. Say what `ApiResult` and `Section` do instead. Say when you would still want `supervisorScope`, and why you did not need it here. Name the test you broke on purpose to see it fail.

## 3. What would you do if the three endpoints had to be loaded in a fixed order instead?

Imagine the jobs endpoint needs the van from the profile, and the weather needs the first job's address. Say how `load()` would look, what the test for the timing would say, what each section shows while it waits, and what a failed profile means for the other two.

## Not finished

If you ran out of time, list here what is missing and what you would do next.
