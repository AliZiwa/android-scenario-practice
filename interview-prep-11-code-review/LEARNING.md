# Assignment 11: what you will learn

**Overall level: Advanced.** This is the level expected of a Senior Android engineer who is the last person to read a change before it ships: they find the problems that would hurt users, they rank them, and they say them in a way the author acts on the same day. A Staff engineer is expected to do that for code in a style they would not have written themselves, without turning the review into a rewrite.

Scale used in this program:

| Level | Meaning |
|---|---|
| Beginner | You know the language and the framework. You can follow instructions and make a change in a small codebase. |
| Intermediate | You can build a feature end to end (UI, state, data) and write basic tests for it. Mid-level engineer. |
| Advanced | You can take a feature that works on a good day and make it safe on a bad day: failures, timeouts, cancellation, untrusted input. You test each failure path. Senior engineer. |
| Expert | You design the boundary before the code, name the trade-offs, and your design note would still be right when the libraries change. Staff engineer. |

## What you will learn

Each item says what the skill is, which part of the deliverable teaches it, and its level.

1. **Reading a diff for intent versus effect.** The description says what the author meant. The diff says what the code does. You learn to read `PR.md` first, write down what it claims, then check each claim against the files. A claim that does not match the diff is a finding on its own. Summary and findings table. Intermediate.
2. **Severity triage.** Not every problem is "Major". You learn to ask, for each finding, what a user or the next engineer sees, and to put it on a four-step scale (Blocking, Major, Minor, Nit) with a reason. A review where everything has the same weight tells the author nothing about what to do first. Findings table. Advanced.
3. **Money and locale basics.** Why a floating-point number cannot hold an amount of money, what a user in Germany types into an amount field, and what the app must do with text that is not a number. Findings table. Intermediate to Advanced.
4. **Spotting untestable code by reading it.** A class that holds an Android object it does not need, picks its own thread, or shows UI from the wrong layer cannot be tested without a device. You learn to see that from the field list and the imports, before any test is written. Findings table and the tests section. Advanced.
5. **Knowing when a test is not a test.** A test that asserts the default state passes with the feature deleted. A test that sleeps passes by luck and documents nothing. You learn to say what each test proves and what to replace it with. Tests section. Advanced.
6. **Writing comments that get acted on.** Location, fact, consequence, proposed fix, in that order, addressed to a person. No "why did you", no "obviously", no comment that needs a reply before the author can start. The three comments. Advanced.
7. **Making a merge decision and standing behind it.** The decision follows from the table, not from how you feel about the author. You learn the difference between "request changes" (the code must change) and "block" (the approach must change), and to name the one condition that matters most. Summary and decision. Advanced to Expert.
8. **Deciding what not to say.** A review with thirty comments buries the three that matter. You learn to leave out taste, to move pre-existing problems to a follow-up, and to say in `NOTES.md` why you left them out. `NOTES.md` question 3. Expert.

## Where this sits in the program

| Assignment | Area | Level |
|---|---|---|
| 01 | Debugging | Intermediate |
| 02 | Enhancement | Intermediate |
| 03 | Code smells | Intermediate to Advanced |
| 04 | Architecture | Advanced |
| 05 | AI integration | Intermediate to Advanced |
| 06 | Testing | Intermediate to Advanced |
| 07 | Performance | Intermediate to Advanced |
| 08 | Concurrency | Intermediate to Advanced |
| 09 | Real-time (WebSocket) | Intermediate to Advanced |
| 10 | GraphQL | Intermediate to Advanced |
| 11 | Code review | Advanced (this one) |
| 12 | Take-home simulation | Advanced to Expert |

Assignments 03 to 08 taught you to find a problem in code and fix it. This one takes the fix away. You find the problem, you say how bad it is, and you hand it to someone else in words they can use. The last step is the one most engineers never practise.

## How to know you have learned it

You can open a pull request you did not write, say in three lines what it does and whether it can ship, and point at the two or three lines that decide the answer. You can give each finding a severity and defend it with what a user would see. You can read your own comments as the author would and find nothing that needs a reply before they can start.
