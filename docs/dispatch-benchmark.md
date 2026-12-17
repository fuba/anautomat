# Dispatch desk

This offline browser exercise measures a full workflow across four views. The agent selects an eligible order, compares two pricing formulas and transcribes three values. The page checks all three values on the first submission. It does not record a score on an external server.

## Browser run

Open [dispatch.html](../tests/benchmark/dispatch.html) as a local file in a browser. Use a fresh session with the initial page visible. Keep browser zoom at 100%. The content is limited to 440 CSS pixels in width. Give the agent this exact instruction.

> In Dispatch desk press Start. Choose the Ready order with the lowest priority number. Open Rates and calculate the cheapest carrier including its fixed fee. Open Worksheet, fill Order ID, Carrier and Total (digits only for Total), then press Check. Finish when PASS is visible.

Use only the rendered UI. Record PASS or FAIL and the elapsed milliseconds shown on the page. The page clock starts on Start and ends on Check. For cold-start latency separately record the time from prompt submission through the result. Never compare the two types of time. Reload between attempts and report failures. Record OS, browser, agent, speed tier and sample count.

## Android run

On the dedicated AndroidUse_Test emulator use `./scripts/test-device.ps1 -LiveDispatch` after installing the debug APK. This consumes ChatGPT usage. The test loads the same HTML in an isolated test view with network and file access disabled. The harness shares the test accessibility tree and action history. It limits taps and field edits to the test controls. Instrumentation injects touches because the test service is not bound as the system accessibility service.

`-OfflineDispatch` uses predefined actions and answers to check the Android input path without a model. Its time is not an agent benchmark. The offline plan navigates through Orders and Rates in one batch, checks both pages are represented in model history, then fills the worksheet and checks the result. On a dedicated emulator with only anautomat enabled in accessibility settings, `-BoundDispatch` uses the same offline plan with the bound service for target lookups and WebView gestures. Instrumentation restarts the app, so this option toggles its accessibility service back on during the test and checks it again afterward. The harness still supplies events and independently reads the result via UiAutomation. The test HTML and WebView harness are not included in the shipped application.
