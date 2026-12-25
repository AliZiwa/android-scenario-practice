# OnCallRoster: feature spec

This is the spec a hiring team would send with a take-home. It says what the feature does. It does not say how to build it. The README in this folder says how the exercise is run and scored.

## Background

Field technicians have one on-call shift per day. The roster service knows the shifts. Some shifts are marked swappable: the technician may ask a named colleague to take that shift. The service records the request; the colleague answers later, outside this app.

The service has two endpoints. `RosterApi.kt` already talks to both. `FakeRosterService.kt` stands in for the service and documents its behaviour.

| Endpoint | Answer |
|---|---|
| `GET /v1/shifts?week=2026-W52` | `200` with a JSON array of shifts: `{"id":"S-3","date":"2026-12-23","start":"14:00","end":"22:00","technician":"Ali","swappable":true}` |
| `POST /v1/shifts/{id}/swap` with body `{"with":"Sam"}` | `200` with `{"status":"requested"}`, or `409` with `{"error":"already_swapped"}` when a colleague took the shift first |

Every answer takes 800 ms. A request with the header `X-Simulate: offline` fails like a dropped connection.

## The feature

1. **The roster list.** A screen that loads this week's shifts when it opens and shows them as a list. Each row shows the day (for example "Wed 23 Dec"), the time ("14:00 to 22:00"), and, on a swappable shift, a "Request swap" button. Shifts that are not swappable show no button.
2. **Asking for a swap.** Tapping "Request swap" opens a small inline field in that row for the colleague's name and a "Send" button. "Send" does nothing while the name is empty.
3. **Optimistic update.** Tapping "Send" shows the row as "Swap requested" immediately, before the service has answered. The request is then sent. If the service answers `200`, the row stays "Swap requested". If the service answers `409`, the row goes back to "Request swap" and shows the message "Already swapped by someone else". If there is no connection, the row goes back to "Request swap" and shows "No connection, try again".
4. **Simulate offline.** A switch, "Simulate offline", at the top of the screen. While it is on, every request carries the header `X-Simulate: offline`, so the no-connection path can be tried by hand.
5. **Loading and error states for the list.** While the week loads, the screen says "Loading...". If the load fails, the screen shows a message and a "Retry" button. Retry loads again.
6. **Unit tests.** At least these six, in virtual time, without `Thread.sleep` and without the real network: load success; load failure; optimistic update that is confirmed; optimistic update rolled back on `409`; rolled back on no connection; no duplicate submission while a swap is in flight.
7. **`NOTES.md`.** Three questions, already in the file: what you built first and why; where the optimistic update lives and how rollback works; what you left out because of the timebox and what would be next.

## Out of scope

Persisting anything. Picking the week. Showing the colleague's answer. Cancelling a request that was sent. A real network.
