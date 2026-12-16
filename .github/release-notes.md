anautomat 1.5.0 lets Goals run beyond 100 steps and recover from tool errors.

- **Goals have no step limit by default.** Set a positive step limit to cap inference requests. Clear the field or enter 0 for unlimited steps. Existing explicit limits are preserved.
- Starlark and macros support long delays such as `ui.wait(30000)` for 30 seconds. Pause or stop cancels the delay and discards pending operations.
- When a script fails or a macro stops partway through, the model receives the error, a fresh screen observation and any available completion counts. It can plan the remaining work without automatically replaying the batch.
- The app uses accessibility events to detect when the screen settles. The model can tap or fill a uniquely labeled control directly.

Each new inference can use tokens and incur API charges, including after a tool error. Pause or stop from either the app or the floating menu. Interpreter resource limits and the 32-operation limit per macro still apply.

Install over an existing release to keep settings and workspace access.
