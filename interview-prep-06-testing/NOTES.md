# Notes: assignment 06

Answer each question in two to five lines, in your own words. Replace the text under each heading. Write this after the code, when you know what you did.

## 1. Which dependencies did you inject into the ViewModel, and why those?

Name each constructor parameter you added and say what it lets a test control that it could not control before. Say which one you would not inject in a bigger app, if any.

## 2. There are two kinds of time in this app. How did you control each one in tests?

One is coroutine time (`delay`). The other is wall-clock time (what "3 minutes ago" is measured against). Say what you used for each and why `Thread.sleep` is the wrong tool for both.

## 3. How do you know a test is worth having?

Describe the check you did: remove or break the fix, run the test, confirm it fails, put the fix back. Name one test from the old suite that would pass with the behaviour broken, and say what you replaced it with.

## Not finished

If you ran out of time, list here what is missing and what you would do next.
