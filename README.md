# android-scenario-practice

Practice material for Senior and Staff Android roles: standalone Android projects, each with a planted problem or a feature to build, a brief, a rubric, and a worked solution. Built as a graded interview-prep program in late 2026; now kept as a self-study course that you can share with other engineers.

## How to use it

1. Pick an assignment from the table below. Open its folder (not the repo root) in Android Studio.
2. Read the folder's `README.md`. The "Start here" section says what the app is, what is wrong, what to deliver and how long to spend. `LEARNING.md` says what the assignment teaches and at what level.
3. Do the work on a branch. Commit as you go.
4. Only then open the matching folder under `solutions/`. `SOLUTION.md` walks through each fix and each test, and lists the mistakes a reviewer would mark. Compare it with your branch.

Assignments 01 to 04 were done and reviewed as pull requests in this repo; their `SCORE.md` and `INTERVIEW.md` files show what a Staff-level review looks like. Assignment 05 onwards has a solution folder instead.

## Rules for doing an assignment

- No AI-generated or AI-suggested code while you do the exercise. Documentation is open.
- Commit as you go; the history is part of the work.
- A clean partial beats a rushed complete.

## Rubric (1 to 5 each, 20 to pass)

| Dimension | What is scored |
|---|---|
| Correctness | Every line of the behaviour contract holds and has a test that fails without it |
| Architecture and boundaries | Untrusted input and side effects are handled at one clear place each |
| Code quality and idiom | Idiomatic Kotlin and coroutines, typed results, no catch-alls |
| Tests | The right test double at each boundary; each test would catch its fix being removed |
| Communication | Notes or ADR match the code; commits land one change at a time |

## Assignments

| # | Area | Exercise | Solution | Status |
|---|---|---|---|---|
| 01 | Debugging | [`interview-prep-01-debugging`](interview-prep-01-debugging) | reviewed PR in folder | Passed, 21/25 (4 rounds) |
| 02 | Enhancement | [`interview-prep-02-enhancement`](interview-prep-02-enhancement) | reviewed PR in folder | Passed, 21/25 (2 rounds) |
| 03 | Code smells | [`interview-prep-03-code-smells`](interview-prep-03-code-smells) | reviewed PR in folder | Passed, 20/25 (4 rounds) |
| 04 | Architecture | [`interview-prep-04-architecture`](interview-prep-04-architecture) | reviewed PR in folder | Passed, 20/25 (3 rounds) |
| 05 | AI integration | [`interview-prep-05-ai-integration`](interview-prep-05-ai-integration) | [`solutions/05-ai-integration`](solutions/05-ai-integration) | Solved example |
| 06 | Testing | [`interview-prep-06-testing`](interview-prep-06-testing) | [`solutions/06-testing`](solutions/06-testing) | Solved example |
| 07 | Performance | [`interview-prep-07-performance`](interview-prep-07-performance) | [`solutions/07-performance`](solutions/07-performance) | Solved example |
| 08 | Concurrency | [`interview-prep-08-concurrency`](interview-prep-08-concurrency) | [`solutions/08-concurrency`](solutions/08-concurrency) | Solved example |
| 09 | Real-time (WebSocket) | [`interview-prep-09-realtime`](interview-prep-09-realtime) | [`solutions/09-realtime`](solutions/09-realtime) | Solved example |
| 10 | GraphQL | [`interview-prep-10-graphql`](interview-prep-10-graphql) | [`solutions/10-graphql`](solutions/10-graphql) | Solved example |
| 11 | Code review | [`interview-prep-11-code-review`](interview-prep-11-code-review) | [`solutions/11-code-review`](solutions/11-code-review) | Solved example (the solution is a model review) |
| 12 | Take-home simulation | [`interview-prep-12-take-home`](interview-prep-12-take-home) | [`solutions/12-take-home`](solutions/12-take-home) | Solved example (build from a spec) |

Assignments 05 to 12 are in the small format: one screen, under 400 lines, three planted problems, three fixes with tests, a 3 hour timebox. Two have a different shape: 11 asks for a written review of a pull request, and 12 asks you to build a feature from a spec.

Suggested order for a newcomer: 01, 05, 06, 02, 03, 07, 08, 04, 09, 10, 11, 12.

The solutions were written and reviewed without an Android build machine. The pure Kotlin parts (rules, parsers, state transitions, the agent loop) were compiled and their tests run offline. The Compose, OkHttp and Android files were checked by reading. If a solution does not build on the first try, the fix is almost always one import or one API name; please open an issue or a PR.

## AI inside the app

Samples where a model does multi-step reasoning inside an Android app. Each one is a standalone project with tests and a design note.

| # | Sample | Folder | What it shows |
|---|---|---|---|
| 01 | Toolbelt: hybrid reasoning | [`ai-in-the-app/01-hybrid-reasoning`](ai-in-the-app/01-hybrid-reasoning) | One agent loop with tools behind one `LanguageModel` interface. Claude with native tool use when a key and a network exist, a Gemma model on the phone (LiteRT-LM) otherwise, a scripted demo when neither. 37 tests, no real model needed. |

## What comes next

**AI-assisted engineering for teams.** An IntelliJ and Android Studio plugin that builds skills and agents from templates, scans a codebase to suggest them, connects to a frontier model or a local Ollama model, and installs a Git hook that runs a skill on commit. Next project; it will live in its own repository.

## Toolchain

Gradle 9.6.0 (wrapper), AGP 9.4.1, Kotlin 2.4.20 (built into AGP 9), Compose BOM 2026.09.00, JDK 17. Each assignment folder and each solution folder is its own Gradle project; open the folder, not the repo root, in Android Studio.
