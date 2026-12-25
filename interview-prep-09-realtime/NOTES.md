# Notes: assignment 09

Answer each question in two to five lines, in your own words. Replace the text under each heading. Write this after the code, when you know what you did.

## 1. Why must the WebSocket listener never touch UI state directly, and what carries events across the thread boundary in your code?

Say which thread calls `onMessage`, what went wrong in the exercise when it wrote the list, and name the exact place in your code (file, function, line if you like) where an event crosses from the OkHttp thread to the main thread. Say what would happen if the collector were slower than the server.

## 2. Describe your backoff: the numbers, the cap, when it resets, and why not a fixed 1 second retry.

Give the sequence of waits as numbers. Say what counts as a failure and what resets the count. Say what a fixed 1 second retry does to a server that is restarting, and to a phone on a bad network. Name the test you broke on purpose to see it fail.

## 3. What happens to events sent by the server while the app was reconnecting, and how would a production system close that gap?

Say what the user sees in this app after a reconnect, and what they do not see. Describe one way a real client and server close the gap (think about what the client could send when it reconnects, and what the server would need to keep). Say what the UI should do while the gap is open.

## Not finished

If you ran out of time, list here what is missing and what you would do next.
