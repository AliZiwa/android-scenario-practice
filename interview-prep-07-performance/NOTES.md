# Notes: assignment 07

Answer each question in two to five lines, in your own words. Replace the text under each heading. Write this after the code, when you know what you did.

## 1. What work did you move out of composition, and where did it go?

Name each thing the composable body used to do that was not building UI (the query, the sum, anything else you found). Say where each one lives now, on which dispatcher it runs, and how the result reaches the screen.

## 2. How do debounce and cancellation differ, and why do you need both here?

Say in one sentence each what `debounce` does and what `collectLatest` (or `mapLatest`) does. Then name one symptom in this app that only debounce fixes and one that only cancellation fixes. Say what `distinctUntilChanged` adds.

## 3. How did you measure that the list stopped recomposing, and what number changed?

Name the tool (Layout Inspector recomposition counts, or a Compose compiler report), the action you measured (one keystroke, one tap on a row, one sort change), the number before and the number after. Say which test you broke on purpose to see it fail.

## Not finished

If you ran out of time, list here what is missing and what you would do next.
