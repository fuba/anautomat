# Starlark execution and macros

anautomat writes short Starlark programs on the Android device and executes batches of device operations without a model request between each operation. The APK contains the interpreter; no PC bridge, on-device compiler or runtime download is needed.

## Short screen clips for the planner

Before starting a Goal, check the screen recording box under the Goal input in the app or floating menu. This opts that Goal into sending short screen clips to OpenAI. The choice resets for the next Goal. Images can increase token usage and API charges. Keep sensitive content off screen.

When enabled, the first eligible game preview automatically starts a 15-second clip before the model chooses an action, unless that Goal has already recorded a clip. The game preview heuristic may also identify photographs or videos. A static menu or a game with many labels may not qualify. Check the floating menu beside the step count for the recording setting. The log reports blocked screens and how many frames were attached. A red dot marks recording when the floating button is visible. Opening the menu interrupts capture and discards the partial clip.

With recording enabled, a rejected tap, a failed macro or a missing completion marker triggers a 15-second recording in the same eligible app window. After an input the planner also checks whether the intended result is visible. If it reports a miss or uncertainty, the proposed action is discarded and the planner receives a clip before it can act again. An existing clip of the attempt is used when available. A safety stop, user interruption or step limit still takes priority.

The planner must provide a short observation and an adjustment before continuing after a failure or recorded gesture. Both appear in the run log. A missing or invalid review pauses the Goal. A direct gesture immediately after a failed or uncertain result records for at least two seconds. This can add time and image costs, especially with repeated failures. Recording begins when a failure is detected unless the attempt itself was recorded. A game can reset before the planner notices.

Try “Watch the moving platform for three seconds, estimate how often it passes, then explain when to jump.” The planner can use `record_screen` to watch for 1–60 seconds or set `record_seconds` on a direct tap, long press, swipe or multi-touch action to capture the attempt. Zero skips the optional recording. No following action starts until the gesture and clip both finish.

To see a retry, send “Record the next jump” or “次のジャンプを録画して” with the up arrow during an opted-in Goal. The next eligible direct gesture in that app will include a 15-second recording by default. This cue is checked only on submitted follow-ups. It does not enable recording by itself. The player must retry the obstacle. The app cannot recover earlier footage or automatically recognize every death. Multi-step macros and the local `play_game` controller do not record individual inputs this way.

Up to 16 time-spaced frames fit in a 700,000-character image budget. The phone samples approximately every 350 ms, so it may miss fast events. Each frame is a JPEG with a maximum long edge of 480 pixels. Android 14 and later capture the active window. Earlier versions capture the display and can include overlays. The app checks the active package and window and rejects locked screens, detected password or editable fields, truncated trees and several system packages. These checks cannot detect every secret. Frames stay in memory until the next request. The request includes timestamps and separate images followed by a fresh screen for coordinates. There is no audio, video file or recording archive. The model's conclusions can appear in normal job history.

## Visual decision loop

Select an OpenAI API key, open the target app and use the floating menu. Check **Use Decisions API on this screen (paid)** and run a Goal such as “Keep the gauge near 50 with the plus and minus controls. Stop when the timer ends.” The option is shared with the main Goal composer and resets for the next run. If you start from the main app, switch to the target and resume when prompted.

The planner receives a full screenshot to map controls. It can propose a decision loop, ask a question or explain a block. It cannot substitute an ordinary tap. The loop starts only after you approve the mapped controls, request limit and display capture. When a started loop returns to the planner, the normal tool set is available again. Without the checkbox the planner may still choose the tool on eligible images or request a screenshot first. Neither path requires a game preview, a visual surface, a particular label count, clip recording or code execution.

The run log separates mapping from consent, waiting for frames and the first Decisions API request. Initial planning can incur a charge before the control list appears. Use a stable foreground window without password or editable fields. System, permission, installer, cropped and incomplete screens are excluded. Use only for permitted, reversible tasks.

Check the target app, mission and every proposed touch location and duration. Select 2, 5 or 10 requests per second and a session cap of 30, 100, 300, 1,000, 10,000 or 100,000 attempts. The default is 5 requests per second with up to 100,000 attempts per session. Retries count toward the cap. Charges can be substantial. Select a smaller budget before approving if needed. Ordinary planning calls are separate. Each session needs explicit approval and Android display sharing. Hide notifications and private content. Full-screen capture can include overlays. The app checks the foreground package, window, bounds and input fields, but cannot detect all sensitive content.

The [Decisions API](https://developers.openai.com/api/docs/guides/decisions/) receives the mission, named options with timing, recent inputs and one or two timestamped JPEGs at up to 480 pixels on the long edge. GPT-6 Luna chooses one of up to 12 fixed gestures, WAIT, SUCCESS, FAILED, STUCK, REPLAN or UNCERTAIN. Only mapped moves can dispatch input. Other outcomes except WAIT return control to the planner. Each touch gesture consumes a step. Opening the floating menu interrupts capture. An already dispatched gesture may finish.

Only one request runs at a time. The next uses fresh frames after the current gesture finishes. Replies older than 500 ms are discarded. Six consecutive late replies, three consecutive transient errors or reaching the request limit end the loop. The ticker shows accepted decisions per second, latest round-trip time including encoding, latest choice, attempts against the limit and stale count. A rate setting cannot guarantee throughput.

The loop temporarily holds up to 30 seconds of samples, capped at 12 million base64 characters. Enable Goal clips before Run to share a selection of up to 16 frames with the planner on normal return, weighted toward recent motion. Session-relative times match the latest 128 dispatched inputs in the tool result. Interrupting discards the buffer. With Goal clips off, paid loop calls still send images if you explicitly approve the session.

## Holding and tapping game controls

On a full game preview, ask for an explicit combination such as “Hold right for 900 ms. While holding it, tap jump at 170 ms and 500 ms for 100 ms each.” The `multi_touch` action dispatches a single Android gesture. The first press starts at zero. Each additional press starts before the first ends. Use 2–5 presses, integer preview pixels and a hold of at least 32 ms. All presses must finish within 1,500 ms. A gesture already sent to Android may finish after a pause. This operates on touch controls only.

```json
{"type":"multi_touch","reason":"Jump twice while moving","buttons":[
  {"x":90,"y":520,"start_ms":0,"hold_ms":900},
  {"x":310,"y":515,"start_ms":170,"hold_ms":100},
  {"x":310,"y":515,"start_ms":500,"hold_ms":100}
]}
```

In `play_game` the planner can supply the same fixed `buttons` array. The consent screen lists the mapped device coordinates and timings. Return `"A"` to hold only the first button, `"A+B"` to include the second, or `"A+B+C"` for both taps. A combination must include A. The script cannot supply arbitrary coordinates. Set `buttons` to null for the built-in controls.

Run `./scripts/test-device.ps1 -MotionTrial` on the dedicated emulator with only anautomat accessibility enabled. This exercises a sustained press with two overlapping taps and a short clip on the offline flight fixture without invoking a model.

## Real-time obstacle controls (experimental)

For authorized offline play, open the game first and enable code execution. Try “Play this flight obstacle course for 30 seconds using play_game. The player is orange #ffb000 and the gates are blue #0080ff.” The tool is offered on game previews only. It needs a distinct player color, solid obstacles, a full-screen playfield and predictable control positions. It does not support arbitrary games or automatically read scores.

The planner supplies a Starlark controller, two RGB colors, a duration of 1–90 seconds and a mode. Review the target package and approve Android screen sharing for each session. The default display is captured at a maximum long edge of 320 pixels. The host samples at most one frame every 28 ms and drops work when busy. Android may deliver fewer frames. Frames stay local during the controller loop. Normal planner observations before and after the loop can include screenshots.

Each call to `def main():` receives an immutable `screen` dictionary with elapsed `ms`, `dt`, `x`, `y` and vertical speed `vy`. Position units are thousandths of the corresponding dimension. Velocities are per second. The controller uses a separate 8 KiB state dictionary within one isolated process per session. It must return a string. Queued UI operations are rejected.

- Flight mode reports the nearest detected wall column `front`, its velocity `vx` and opening limits `top` and `bottom`. Return `JUMP` for a short center tap.
- Orbit mode reports clockwise `angle` and `omega` in degrees and degrees per second. The 72 `rays` start at the player direction and increase clockwise by five degrees. Each gives clearance in thousandths of the inscribed radius, with 1000 for clear. Return `LEFT` or `RIGHT` for a 68 ms press on the corresponding side.
- Either mode can return `WAIT` or `STOP`. The host rejects stale taps after 100 ms from frame acquisition. Opening the floating menu interrupts this mode. A pause, app change, capture revocation or configuration change ends the session. A dispatched gesture can finish. Re-entry requires fresh permission.

With an API key selected and a planner request for advice, a separate unchecked consent box enables [Decisions API](https://developers.openai.com/api/docs/guides/decisions/) calls using GPT-6 Luna. Each call can incur charges. Only numeric sensor readings and fixed labels are supplied as evidence, up to two calls per second. The local loop does not wait. A successful choice may appear once in `screen.get("advice")` with sample age `age` in milliseconds. Suggestions older than 400 ms are discarded. For `JUMP_200` or `JUMP_350` subtract age from the indicated delay and ignore expired choices. A request failure disables advice for that session.

### Validation

Run `./scripts/test-device.ps1 -GameTrials` for two deterministic, simulated 30 Hz courses. The test uses real isolated Starlark, generated frames and hand-written policies. On AndroidUse_Test, flight passed 100 gates in 3,000 ticks with 14 ms median and 73 ms p95. Orbit passed 30 gates over 1,800 ticks with 13 ms median and 67 ms p95. These are sensor-to-script timings. The simulations advance one tick per response and exclude projection, real touch dispatch, network and model planning.

On the dedicated emulator only, run `./scripts/test-device.ps1 -ProjectionTrial` for a 12-second interactive flight fixture. Enable only anautomat accessibility, keep the device unlocked and grant capture when prompted. The trial exercises capture and jumps without cloud inference. It checks touch delivery, not game completion.

## Connection speed

At run start and resume the planner starts connecting while Android dismisses the composer and captures the screen. Preparation sends no inference request. Network resources are closed off the UI thread.

With an OpenAI API key, Settings → API speed can request [Fast](https://developers.openai.com/api/docs/guides/fast-mode/) or, for supported model IDs, [Ultrafast](https://developers.openai.com/api/docs/guides/ultrafast-mode/). Both can increase the cost of every model call. The default omits the service tier and leaves the choice to the project. Changing the model or replacing the key clears the choice. ChatGPT sign-in does not request a paid API tier. Availability, latency and actual processing depend on the provider and account.

## Repeated screen decisions

For repeated read-only choices under a known rule, `screen_loop` takes the same Starlark code and input as `run_code` plus a step count from 2 to 180. Above 16, the decimal count must occur in the goal. This numeric check cannot infer authorization. The script must stay within the actual user request. A summary records the number of completed taps and any in-flight operation even after a pause. The host runs a fresh isolated invocation on each changed screen. The script may queue one same-package tap on a unique visible text label or return without actions to hand control back. The service rejects repeated labels, coordinate actions, multiple taps and app changes. It checks the tree again before dispatch. Screens requiring vision, visible passwords, unchanged screens and cancellation end the loop. Each invocation counts toward the configured step budget. State is shared within the run. A text label alone cannot establish the consequences of a tap. Use this only for user-authorized read-only navigation.

The dedicated AndroidUse_Test emulator supports four opt-in benchmarks that consume ChatGPT usage. Each trial generates four random build IDs and asks the agent to tap the latest one. The next set of IDs is generated after the previous click. Run `./scripts/test-device.ps1` with:

* `-LiveChoice` for a separate model request per choice.
* `-LiveTerra` to temporarily select GPT-6.1 Terra for that test and restore the previous selection. The planner requests [reasoning effort none](https://developers.openai.com/api/docs/models/gpt-6.1-terra) for Terra.
* `-LiveLoop` to ask for a five-step Starlark loop with code execution enabled.

* `-LiveThroughput` for 150 consecutive selections. This asks for the fastest method without naming the tool. The harness requires a bounded screen loop and independently validates every click and the final state before requesting a model review. Other strategies fail this particular benchmark.

[TechCrunch](https://techcrunch.com/2026/12/14/openais-skydive-offers-high-speed-voice-controlled-computer-use/) reported a Skydive Fastest peak of 300 clicks per minute. Half that rate is 150 per minute. The reported peak is a reference point. [OpenAI](https://openai.com/index/meet-skydive/) measures desktop task completion separately. No matching Android workload or timing protocol was published there.

On 2026-12-17, three AndroidUse_Test runs of 150 selections finished in 44.529, 43.592 and 42.265 seconds including planning and final model review (202, 206 and 213 selections per minute). The last two runs include compact progress reporting. No target IDs were available before each screen was generated. The target rule was fixed throughout. The synthetic harness excludes the floating menu, user workspace, persistent log exports and live screenshot recognition. These numbers measure sustained accessible UI throughput and do not predict arbitrary task latency.

On 2026-12-17 individual screen-to-click medians over five choices were 2.356 and 2.771 seconds for GPT-6.3 Astra and 2.116 seconds for GPT-6.1 Terra. The two Astra loop trials took 9.585 and 7.515 seconds overall, including 8.502 and 6.416 seconds of planning. Subsequent choices took 196–232 ms from label change to click. Both loops selected all five IDs correctly. Measurements exclude a final model review. The loop test explicitly requests the strategy and uses synthetic accessible controls.

## Opening another app and navigating

For read-only navigation into another installed launcher app, the planner can return `launch_path` with a package and one to six distinct menu labels. Each label must occur verbatim in the goal. The device checks the source package before launching. It waits up to four seconds for the destination and checks the first unique target again at least 120 ms after detecting it. Unexpected packages, ambiguous targets, password fields and unreadable intermediate pages interrupt the batch. Each later target must newly appear following the prior tap. Intermediate labels go to history for the next model decision. The planner must use separate steps after a user instruction in the current history.

A label match cannot establish that an operation is read-only. Use this only for authorized browsing. For a supported Settings or Clock destination, prefer `open_screen`.

Run `./scripts/test-device.ps1 -OfflineLaunch` on the English AndroidUse_Test emulator to reset the Settings task, start Clock, execute a fixed launch and menu selection, and verify that the captured screen contains Brightness level and a percentage. The timing excludes test setup and model calls.

## Conditional navigation

For a known set of read-only outcomes the planner can issue a single `react` action with one to eight `cases`. Each case specifies exact visible text in `when` and a fixed tap selector in `target`. A matching label may already be visible. Otherwise the device listens for accessibility events for up to five seconds, checking every 100 ms if events are missed. The service checks the package, the unique condition and the tap target again before dispatch. An ambiguous condition, visible password field, missing target or package change ends the batch. An editable field cannot select a branch. The macro result records selected branches and the completed count separately.

Starlark can queue the same check as a guarded wait. This is the only conditional operation in the example. The sandbox itself receives no new screen data.

```python
def main():
    macro([{
        "type": "wait",
        "expect_package": screen["package"],
        "delay_ms": 0,
        "cases": [
            {"when": "Red", "target": "Report"},
            {"when": "Blue", "target": "Chart"},
        ],
    }])
```

Use `./scripts/test-device.ps1 -LiveReact` on AndroidUse_Test with ChatGPT signed in. It consumes ChatGPT usage. The test asks the model to plan from a synthetic screen, checks both mappings, then reuses that plan in nine trials with a randomly chosen label. Each trial starts the action before revealing the label. On 2026-12-17 two plans took 7.173 and 2.784 seconds. All 18 choices were correct. The median from setting the label to receiving the click was 39 ms in each run. That interval excludes planning, rendering to display pixels and subsequent verification. The benchmark tests preplanned reactions to accessible labels only.

## Adaptive image encoding

When an image is needed the service samples horizontal pixel differences in the original frame. For frames of at least 512,000 pixels it selects JPEG quality 90 if over a quarter of sampled neighbours differ by more than four total RGB levels. Other frames use lossless PNG. Ordinary automatic JPEG captures with a long edge over 1024 pixels use a preview at that limit. The model sees preview coordinates for both UI bounds and gestures. The device validates the gestures at preview size, maps them to native pixels and validates them again. The model can request a new native capture via `inspect_screen` for small details, overlays and code. That extra observation costs a step. Ordinary PNG captures and explicit full-screen requests retain native dimensions. JPEG may blur small details. The classifier measures texture and cannot determine whether a region contains important small text.

### Game previews

For sparse screens with fewer than three labels and either a visible rendering surface or a textured image, the preview limit is 640 pixels on the long edge. This heuristic can also select a video or a photograph. Editable fields, password nodes, truncated trees and several system packages exclude this path. The existing password check takes precedence over all image requests. Preview gestures map to device coordinates. For game gestures, the event wait is capped at 300 ms after completion. The 350 ms interval between screenshot requests still applies.

- `inspect_region` requests a fresh native crop in the same app. Supply the top-left corner `x,y` and dimensions `w,h` in preview pixels. Each side must be at least four pixels. A region may cover at most half the preview. The next observation uses crop-local coordinates and excludes out-of-region nodes. Android adds the origin back and validates the gesture again. Use `inspect_screen` to see the entire native frame.
- A WebSocket turn can reuse the immediately preceding full game preview. The host compares uncompressed preview pixels and pads the changed rectangle by 16 pixels on each side. If the rectangle covers at most a quarter of the preview and saves space, it sends that JPEG patch with `changed_rect` in full preview coordinates and the prior response ID. Gestures still use the full preview grid. The next turn refreshes the full image. Reconnects, HTTPS, app or dimension changes, skipped steps and widespread changes use full previews. No extra inference request is needed to locate the rectangle.
- `tap_icon` accepts a distinctive 12–128 pixel rectangle on each side and a count of 1–6. For repeats the original goal must contain that count followed by “times” or its Japanese equivalent, with no follow-up instructions. The number check alone cannot establish the user's intent. The planner must use this only for requested gameplay, never purchases, rewards, confirmations, messages, account or permission changes. Ask for a specific icon and count, for example “Tap the yellow star 3 times.” Each tap consumes a step. The phone checks a fresh preview against the original template before each tap. It rejects flat, ambiguous or stale matches, displacement beyond 32 preview pixels per axis and package changes. A successful match skips compression and the model call for that tap. A miss returns control to the planner with the completed count. A matching icon does not prove that the control's effect is unchanged.
- Preview pixels remain in memory for matching and patch generation. They are excluded from tool history and the Starlark sandbox. Pause, stop or a new instruction cancels outstanding matches.

Run `./scripts/test-device.ps1 -AutomationOnly` to test a synthetic 900 × 1600 textured scene. The test compares the same pixels at both resolutions, moves one icon, checks the patch bounds, maps a native crop and rejects duplicate or absent targets. It also exercises the guarded dispatch path with a simulated gesture driver. It does not use a model account.

On AndroidUse_Test (API 36, x86_64), the 2026-12-20 fixture produced 163,188 Base64 characters at 1024 pixels and 62,392 at 640 pixels. Moving one icon produced a 3,604-character patch. Its 100 × 100 native crop used 1,788 characters. One local template search took 952 microseconds including the initial uniqueness check. These figures exclude screenshot capture, network, model processing and gesture dispatch. An animated background can invalidate most of the preview and force a full refresh.

Run `./scripts/test-device.ps1 -LivePixels` and `-ReversePixels` separately on AndroidUse_Test with ChatGPT signed in. Each run consumes four requests. The test times a UI Automation screenshot and discards it. Only a generated dashboard bitmap goes to the planner. It checks each returned point before injecting a touch and verifies the view received it. The test covers the app encoder and planner. Capture and input injection use instrumentation APIs.

The current comparison uses native JPEG versus preview JPEG with each of four labels targeted once per run. In two runs on 2026-12-17 all eight taps landed correctly. Base64 size fell from 478,068 to 150,568 characters. Native JPEG took 5.936, 4.753, 5.534 and 4.606 seconds. Preview JPEG took 3.259, 3.209, 4.252 and 3.590 seconds. The preview request omits code instructions and allows a full-resolution follow-up. These timings include that prompt difference.

In the earlier PNG versus native JPEG comparison at commit `d040d9d`, the first run used random button requests and the reverse run targeted all four positions. All eight taps landed inside their requested buttons. On this textured test image, PNG produced 1,956,572 Base64 characters and JPEG produced 478,068. Encoding took 258–295 ms and 13–15 ms respectively. Median elapsed times including network, inference and tap were 12.082 s and 5.219 s. These measurements do not estimate performance on flat screens, dense text or other devices.

## Reading several system pages

For a read-only question involving multiple system pages, `read_screens` opens two to six distinct destinations from the same list as `open_screen`. It collects visible non-editable labels in tree order. They enter model history as untrusted tool results with the requested destination and observed package. The page name is not proof of its contents. Android may restore a different view. The model must check the visible information. Missing handlers, a package mismatch, password fields, sparse or visual trees, excessive text, or two identical successive label lists interrupt the sequence. Pausing cancels remaining launches. Normal observation resumes on the last page.

On the English AndroidUse_Test emulator, `./scripts/test-device.ps1 -LiveSurvey` starts in Clock and asks ChatGPT for display brightness, audio output and date. The test resets the Settings task and allows only these three pages. It sends a filtered subset of labels and checks all three values against the reply. Use `-SequentialSurvey` to request one page per turn. Both options use ChatGPT quota.

Use `-OfflineSurvey` to measure only on-device execution of the same three-page batch. This supplies a fixed plan, checks the captured values against the expected formats and output device, and makes no model requests. On 2026-12-17 three baseline runs took 3,147, 2,408 and 2,124 ms. With animation suppression requested for system destinations and the shorter settling interval, five runs took 2,049, 1,736, 2,373, 1,959 and 2,240 ms. Sample sizes are small and the ranges overlap. Android can ignore the animation flag.

On 2026-12-17 five successful batched trials took 8.961, 7.155, 10.826, 9.508 and 7.385 seconds. Three sequential trials took 12.777, 13.619 and 12.478 seconds. This small comparison includes planning and answering, and excludes the initial test setup. It measures settings navigation on a single device.

## Action timing

The planner returns a single typed action. Only fields relevant to that action are required. A tap needs its type, reason and two coordinates. The host waits for a completed response and validates the action before dispatch. The model receives a compact copy of visible nodes with empty strings and false flags omitted. Starlark retains the full node dictionaries.

For a unique label or resource ID, the planner can use `fill` or `tap_target` directly. The host binds these actions to the observed app and resolves the target again at dispatch. A predictable sequence such as filling two fields and tapping a button can share one guarded macro. A fresh observation verifies the result.

For predictable read-only menus, `{"type":"navigate","path":["Browse","Details"],"reason":"Open details"}` binds two to six distinct tap targets to the current package. Before a tap the next target must be absent. Accessibility changes wake the wait for that target, with an 80 ms polling fallback and a 1,800 ms timeout. Each tap still requires a fresh unique match. A package mismatch, timeout or ambiguous target stops the batch. The planner must avoid this action for confirmations, changes and permissions. The device cannot infer the meaning of a button from its label. A fresh observation goes back to the model for verification.

The planner can request `open_screen` with one of 14 fixed destinations. These open Settings pages (display, sound, Wi-Fi, Bluetooth, storage, date and time, language, battery saver, apps, notifications, device information or location) or Clock views (alarms or timers). The host resolves an exported system activity and supplies no model-controlled intent, extras or URI. Availability depends on the device. A failed launch returns to the planner. The action cannot be nested in a macro.

After an operation completes, the service waits for relevant accessibility changes to settle. Timing starts at dispatch so changes during a gesture count, but observation always waits for the completion callback. The minimum and timeout below run from completion. Each relevant event restarts the quiet period up to the timeout.

| Operation | Minimum | Quiet period | Timeout without a stable change |
| --- | ---: | ---: | ---: |
| Text replacement, fill, input method text | 50 ms | 45 ms | 350 ms |
| Tap, long press, Enter | 100 ms | 80 ms | 1,000 ms |
| Swipe | 100 ms | 100 ms | 600 ms |
| Direct Settings and Clock destinations | 145 ms | 75 ms | 1,000 ms |
| Launch, other system navigation | 220 ms | 120 ms | 1,000 ms |

After an app launch, if the target is still absent when settling ends, the service checks the foreground at 60 ms intervals until the target appears or 1.6 seconds from launch completion have elapsed.

An explicit standalone `wait` takes one second. Macro delays always run in full. The last operation's settling time overlaps its delay, with at most 300 ms of additional settling after the batch. Slow pages can still require another wait. Image capture may take longer to hide the overlay and respect Android's screenshot rate limit.

On the dedicated emulator, run `./scripts/test-device.ps1 -AutomationOnly` after installing the development APK. The `Text to fresh tree` line reports seven samples and their median. Each sample starts when the service receives a text action and ends when it has read the new value from the accessibility tree. A stale value fails the test. The test uses Android UI Automation to forward events and excludes the floating menu, screenshot encoding, network and model inference.

On 2026-12-15, the same test APK ran three times per build on the AndroidUse_Test emulator (API 36, x86_64). All 42 observations contained the expected value.

| Build | Seven-sample medians (ms) | Overall median | Range |
| --- | --- | ---: | ---: |
| Previously installed 1.4.0 debug APK | 1,313 / 1,311 / 1,310 | 1,311 ms | 1,307–1,321 ms |
| Event-driven debug APK | 91 / 84 / 86 | 86 ms | 77–382 ms |

### Beta transport and form timing

The planner uses a persistent Responses WebSocket with `store=false`. Up to six consecutive node-only requests can share a response chain. Each continued turn sends a fresh screen, new history entries and changed workspace and launcher data. History truncation, image input or a new planner starts a fresh chain. Launcher labels are cached for up to 30 seconds within a run.

For screens with at least 12 nodes, the planner groups repeated property names in `node_layouts` when this shortens the screen JSON. Each `node_rows` entry begins with its zero-based layout index followed by values in that layout's order. This preserves node order, duplicate labels, flags and coordinates. Scripts and local guards use the original tree. In the 120-node JVM fixture the screen JSON decreased from 8,981 to 5,793 characters. This excludes instructions and schema and does not measure inference latency.

A `form` expands into same-app fills and an optional final target click. The app validates the full batch and resolves each target again. No artificial delay separates independent fields. Use a normal macro if the UI needs time to validate or react between fields.

For an explicit goal clause such as “Finish when PASS is visible.” the planner may propose `finish_when` for a final tap. Only a new unique non-editable, non-clickable exact text match in the same package can finish locally. Ambiguous or missing evidence goes back to the model. This does not prove anything outside the observed screen.

Use `./scripts/test-device.ps1 -LiveForm` on a dedicated, signed-in ChatGPT test emulator. `-CompareTransport` requires model verification and runs the same fixture over WebSocket followed by HTTPS. It also compares a requested navigation batch with individual tap requests on a synthetic menu that reveals Details 250 ms after Browse. Both options consume ChatGPT usage. The harness sends synthetic fixtures without the user's workspace, and checks the resulting field value and PASS label independently.

On 2026-12-17 one paired menu test with gpt-6.3-astra took 6.122 seconds for navigate (two model calls) and 9.874 seconds for individual taps (three calls), including model verification over WebSocket. Each prompt explicitly requested its strategy. This measures the strategies on one fixture, not automatic selection or general device speed.

Run `./scripts/test-device.ps1 -LiveDisplay` only on the English AndroidUse_Test emulator with ChatGPT signed in. This resets the Settings task and starts Clock before timing. The planner chooses how to reach Display & touch and reports the brightness. The harness limits the shared data to selected labels, bounds, a percentage, two app identities and test history. It verifies the answer against the observed percentage and permits only navigation to the requested screen. This consumes ChatGPT usage.

On 2026-12-17 the earlier launch and tap path took 8.690 seconds in one trial (three calls). The direct path took 6.571, 5.828 and 6.186 seconds (two calls each), including model verification. The earlier harness re-read the tree after settling. The final harness uses the service's captured tree. This small sample excludes app setup, real workspace context and screenshot processing.

Four paired runs with gpt-6.3-astra took 5.212, 5.602, 6.040 and 6.809 seconds via WebSocket and 6.562, 7.451, 5.441 and 6.266 seconds via HTTPS. Each transport won twice. The samples include two model calls and native execution. They exclude cold app startup, screenshots, the floating menu and unrelated applications. The fixed order, small sample and variable network latency limit the comparison.

## Transparent pages

`show_overlay` is a terminal action. It takes the exact observed `package`, a `reason`, an `html` fragment of up to 24,000 characters and a `mode` of `pass_through` or `interactive`. The page uses the system WebView with a transparent background. Position elements with CSS viewport units. Reserve the upper right for the native controls. The model has no handle to those controls. No further inference runs while a page is displayed.

Pass-through routes touches to the app below the entire document. Interactive mode captures touches across the page, including transparent regions. Use an anchor such as `<a href="anautomat:1">Check</a>` with the corresponding 1-based entry in `actions`. Each binding performs one tap or swipe in original screen pixels. Up to 12 bindings are allowed. A fresh touch release and gesture-driven main-frame navigation are required. Omit bindings with `actions: null` for captions. Bindings cannot launch apps, enter text, execute code or run a batch. They are unsuitable for simultaneous touches, sustained joystick input or automatic repeats.

Use `<video controls playsinline src="/media"></video>` or `<audio controls src="/media"></audio>`. Select a local file using the paperclip. Each page has one media slot. The file must be seekable with a known length and a supported WebView codec. Close the page to stop playback and release the descriptor. Remote URLs, scripts, forms and external navigation are unsupported.

For a dedicated test emulator, run `./scripts/test-device.ps1 -PrepareOverlayGoal` or `-PrepareTranslationGoal`, reconnect accessibility if needed, open the test activity with `adb shell am start -n dev.androiduse.tests/dev.androiduse.AutomationFixture --ez vision true`, and press Play from the floating menu. These opt-in tests use the selected model. Verify that the Check link activates Verify, that the hand changes touch routing, and that × removes the page. Restore the previous draft with `./scripts/test-device.ps1 -RestoreGoal` between tests.

## Program

`run_code` takes a Starlark file in `code` and an optional JSON object encoded as a string in `input`. Define `main()` and return a JSON-compatible value. Use ordinary Starlark indentation, functions, loops, comprehensions, strings, lists and dictionaries.

```python
def main():
    total = 0
    for i in range(1, 101):
        total += i * i

    ui.fill("Result", str(total))
    ui.tap("Verify")
    state["sum_of_squares"] = total
    return total
```

The example needs a current screen containing one editable control with the hint `Result` and one visible clickable control with the exact text `Verify`. UI calls queue an operation plan; they do not perform operations while the program is running. The parent validates the entire plan after successful execution and then runs it as a macro. No fresh screen observations are available between operations in that plan. A script failure, invalid result, invalid state or invalid operation record discards the whole plan and state changes. State is committed after program and plan validation, before device execution; it does not attest that the subsequent batch succeeded.

| Value or function | Purpose |
| --- | --- |
| `input` | Read-only input dictionary; defaults to `{}` |
| `screen` | Read-only observation dictionary: Goal, package, screen size, UI nodes and launchable apps; no image or authentication credentials |
| `state` | Mutable dictionary retained within the current Goal; reset for a new Goal |
| `log(value)` | JSON-compatible value or string to the bounded log |
| `print(...)` | Standard Starlark print, routed to the same bounded log |
| `macro([action, ...])` | Queue raw macro action dictionaries; at most 32 operations across all API calls |

Return strings, booleans, `None`, finite numbers, lists/tuples and dictionaries with string keys. Integers returned in JSON must fit in a signed 64-bit value; use `str(value)` for larger integers. Functions, cycles, non-finite floats and oversized/nested output are rejected. Queued raw actions are copied immediately, so mutating a source dictionary cannot change an already queued operation.

## Device API

| Call | Operation |
| --- | --- |
| `ui.fill(target, value)` | Replace text in one editable control, without needing a preliminary tap |
| `ui.tap(target)` | Click one labelled control, or its nearest clickable ancestor |
| `ui.tap_at(x, y)` | Tap screenshot pixel coordinates |
| `ui.long_press_at(x, y)` | Long press screenshot pixel coordinates |
| `ui.swipe(x, y, x2, y2)` | Swipe between screenshot pixel coordinates |
| `ui.text(value)` | Replace the focused editable field |
| `ui.input_text(value)` | Append through the input method; Android 13+ and a valid input connection required |
| `ui.enter()` | Send Enter through the input method |
| `ui.launch(package)` | Launch an installed app |
| `ui.back()`, `ui.home()`, `ui.recents()` | Android navigation |
| `ui.notifications()`, `ui.quick_settings()` | Open the corresponding Android panel |
| `ui.wait(delay_ms)` | Wait before the next operation |

All calls accept `app="package.name"` and `expect_text="literal visible text"`. Use a non-negative integer number of milliseconds. For example, `ui.wait(30000)` waits 30 seconds, and `ui.tap("Start", delay_ms=5000)` waits five seconds **after** the tap. These waits run on Android uptime after the interpreter returns. Deep sleep can extend the elapsed time. Defaults are 100 ms, or 700 ms for `launch`.

`app` defaults to `screen["package"]` independently for every call. After an app launch or a cross-app transition, specify the destination package explicitly for subsequent operations. The program cannot assume that a queued launch has already completed.

```python
def main():
    ui.launch("com.example.notes")
    ui.tap("New note", app="com.example.notes", delay_ms=400)
    ui.fill("Title", "Build notes", app="com.example.notes")
    return "note prepared"
```

Only use selectors and app packages from actual observations. Label selectors match exact visible text, accessibility description or input hint. A selector beginning with `id:` matches an accessibility resource ID, such as `id:com.example.notes:id/title`. Lookup occurs immediately before execution, requires a unique match and fails closed on an oversized UI tree. Hidden controls do not match; `fill` requires an enabled editable control. Use `tap_at` when the observed screen does not expose an unambiguous label. Coordinates must come from the current screenshot.

The host independently checks every touch/text operation's expected app package. Guards are checked by the macro executor and again immediately before dispatch, including after hiding the floating menu. Missing targets, multiple matches, disabled controls, rejected Android actions or changed guards stop the remaining batch.

## Macro lifecycle

The planner can also use `type: "macro"` with an `actions` array directly. Items support tap, long press, swipe, text replacement/input, Enter, app launch, navigation, notification/quick-settings panels and wait. The label-based forms are `tap_target` and `fill`, with `target` holding the selector. Tools and nested macros are forbidden inside a macro.

The complete batch is validated before its first operation. Gestures run sequentially and wait for Android's completion callback. Touch and text operations require `expect_package`; `expect_text` optionally checks literal visible text or descriptions. Use settling delays for transitions and small batches when the next screen is uncertain.

Pause, Stop, a failed guard, a failed action or a timeout discards remaining operations. History records the completed count and whether an operation was in flight. Already dispatched Android gestures may finish. After a tool error the host captures a fresh observation and sends it with a `tool_result` history event so the model can correct its plan. A failed script or rejected queue commits no state or device actions. A runtime macro failure includes `completed`, `total` and `in_flight`. The planner must verify effects before continuing. Manual pause waits for Resume. An old batch is never resumed automatically. Completed operations are not rolled back.

## Limits and isolation

| Resource | Limit |
| --- | --- |
| Starlark source | 32,768 UTF-8 bytes |
| JSON input / observation / state | 16,384 / 131,072 / 8,192 UTF-8 bytes |
| Tool result / logs | 65,536 / 8,192 UTF-8 bytes |
| JSON nesting | 32 levels, also checked before parsing results in the app process |
| Interpreter computation | 100,000 Starlark steps; 2-second cancellation deadline including parsing |
| Android process | 8-second startup deadline; 2.5-second execution watchdog |
| Parent-side deadline | 15 seconds including binding and startup |
| Macro | Up to 32 operations per batch, 20 seconds per outstanding Android operation excluding queued delays |
| Per-operation delay | 0 to 2^53 − 1 ms (safe JSON integer), no cumulative delay cap |

Each invocation binds a fresh non-exported Android `isolatedProcess` service. The Go implementation of Starlark receives only converted Starlark values and explicitly registered host functions. The JNI boundary accepts and returns UTF-8 JSON byte arrays; no Java/Android object references or callbacks enter the interpreter. Source is interpreted in memory. Java compilation, bytecode API filtering, runtime DEX conversion and dynamic class loading have been removed.

Imports/module loading, reflection, Java/Android APIs, direct filesystem/network access, the system clock, threads, processes and native calls are unavailable to scripts. Recursion, `while` and top-level control statements remain disabled. These are language/API restrictions, not string-based checks for forbidden words.

A computation-step limit does not bound the cost of one builtin operation. Execution uses at most two Go scheduler processors. Go's 48 MiB runtime memory limit is a **soft GC target**. A separate Android watchdog samples process PSS growth every 50 ms and kills the disposable process above 80 MiB growth. Neither is a strict resident-memory cap; an allocation can exceed a threshold before the next sample. The watchdog stays outside the Go interpreter, and the parent handles process death, deadlines and cancellation. Bindings are released on every completion/cancellation and processes are not reused.

The parent rechecks JSON bounds, state and the complete macro independently. A successful sandbox result cannot bypass the operation validator. Device operations still use the app's accessibility capabilities and require authorization by the user's Goal. Model instructions about sensitive actions are not a complete authorization enforcement system.

Disable Starlark execution in Settings to remove `run_code` and the library tools from the planner's schema. Disabling it during an invocation pauses the Goal and cancels the process. Macro and ordinary screen controls remain available.

Generated source, logs and results appear in bounded encrypted app history and configured workspace exports. Exports can contain source and visible-screen data. Planner context retains up to 40 events / 256 KiB plus current state. Authentication credentials are never passed to the interpreter.

## Workspace and reusable macros

The sidebar and floating menu share a workspace and job selection. On compact windows, the sidebar button and a rightward swipe near the left edge open the sidebar. Back, a tap outside or a leftward swipe closes it. At 680 dp or more the sidebar stays visible. The run pane shows a conversation with a separate log and source viewer. Settings opens in the same pane. Back restores the conversation and reply draft.

The encrypted run journal holds the original GOAL and ordered chat events. Older records without chat show a log excerpt. Reading a run keeps the saved job draft intact. Choosing **Use this goal** replaces the draft and waits for Play. The app and floating menu share a follow-up draft while a run is active. A follow-up of up to 2,000 characters enters planner history as a `user_instruction`. The planner also receives the latest 12 follow-ups within a 24,000-character JSON budget, with up to five preceding chat messages per update. This context survives the rolling 40-event operation history. Private replies are excluded from this copy. The original goal remains unchanged and stopping clears the extra context. During execution this cancels outstanding work and requests a fresh observation. When paused or out of steps, it waits for manual resume or continuation.

A workspace owns a set of named jobs, one saved GOAL per job, shared notes, remembered answers, a macro library and a journal of runs. The active job and workspace survive process restart. Pause and continuation keep the same run. A new run clears transient action history and Starlark state.

The planner receives workspace and job names, notes (up to 4,000 characters) and the newest saved answers (about 6,000 JSON characters). Repeated questions with identical wording ignoring case and surrounding whitespace replace the prior answer when saved. The current Goal takes precedence. Past answers and artifacts cannot authorize a new action.

| Lookup | Inputs | Result |
| --- | --- | --- |
| list_answers | offset | Five remembered answers, newest first |
| list_runs | offset | Twenty runs, newest first, with IDs, job names, start times and goal excerpts |
| read_run | run, offset | Up to 12,000 log characters and code step numbers |
| read_code | run, step | Exact Starlark source for that step, with code execution enabled |

Start at offset 0 and use next_offset to continue. These tools resolve opaque run IDs through the selected workspace index. No tool selects a workspace, changes jobs or edits user notes. Lookups do not execute source. The sandbox receives no automatic workspace memory. The planner can supply relevant values as script input.

Private run records begin with this version and are available without a folder grant. The default workspace keeps the earlier export structure below. Additional workspaces each use the same structure under workspaces/&lt;id&gt;/. An unconnected workspace uses an encrypted local macro library. Connecting a folder selects its macro library instead. Disconnecting returns to the local library. No library is copied automatically.

Optionally choose **Export folder** in the app. The existing folder selection is retained on upgrade. anautomat uses Android's persisted Storage Access Framework grant; it does not request broad storage permission. The layout is:

```text
<selected folder>/
  runs/
    2026-10-16_12-30-00-123_Check display_a1b2c3d4/
      log.txt
      steps/
        step-0003-9f8e7d6c.star
        step-0003-9f8e7d6c.input.json
        step-0003-9f8e7d6c.result.json
        step-0003-9f8e7d6c.macro.json
        step-0003-9f8e7d6c.execution.json
  macros/
    check_display.star
```

Run names contain the start time in Asia/Tokyo, a sanitized Goal summary and a random suffix. `log.txt` is updated throughout the Goal; pause, resume and continuation keep the same run. Original root-level `.txt` exports remain intact. A pre-upgrade current archive is copied into the new layout when next exported; historical files are not moved or deleted. Encrypted private snapshots continue to recover the current log after app restart.

Source and input are queued for export before sandbox invocation. A successful result records returned data, state, logs and queued actions; failed/cancelled invocations record their status when the callback or cancellation is handled. A generated macro has a separate validated plan and execution record, including partial completion/cancellation. A completed program result does **not** mean the macro completed: check `.execution.json`. Standalone macro batches also produce plan/execution files. Source preserves exact Unicode, indentation and blank lines. These artifacts are written on an ordered background worker. They are exported only while a folder is selected; unavailable providers or process termination can leave an incomplete export. Private run logs and source remain available. Selecting a folder later does not reconstruct old sidecars.

The planner can use three app-side tools while Starlark execution is enabled:

| Tool | Arguments | Behavior |
| --- | --- | --- |
| `list_macros` | None | Saved `.star` names, at most 256 |
| `read_macro` | `name` | Read one UTF-8 program, at most 32,768 bytes |
| `save_macro` | `name`, `code` | Create a new reusable program; existing names are rejected |

Names match `[a-z0-9][a-z0-9_-]{0,63}.star`, for example `check_display.star`. Paths, parent traversal, URIs and malformed Unicode are rejected. The app lists at most 4,096 documents per directory and rejects duplicate names, document type conflicts and virtual documents when opening a target. Large or invalid externally edited programs fail before execution. Existing macros may be managed with a file manager; anautomat does not overwrite or delete library files.

For example, ask: “Save this as check_display.star for reuse,” then in a later Goal: “Read check_display.star and use it to check the display.” The planner reads and inspects the source against the new Goal/current screen, then calls the ordinary `run_code` tool with that source and suitable JSON input. Saved files never execute automatically, and cannot authorize operations. The isolated interpreter still has **no filesystem access**, URI, Android object or file callback. Reading/saving files happens in the app process under the selected tree. A pause cancels queued storage work; a provider write already in progress may finish, while its stale callback cannot continue the Goal.

**Disconnect folder** disables exports and returns to the private local library without deleting files. Local history remains encrypted. Exported logs, programs, inputs and results are ordinary readable files. Do not store credentials in reusable programs or input data.

## Screen observation and follow-up questions

Both connections use the Responses API. The planner receives screen bounds and visible accessibility nodes. With fewer than three labeled nodes, 350 collected nodes, a SurfaceView or a TextureView, the host requests a screenshot automatically. Otherwise the planner can return `inspect_screen` to request an image on its next step. A native image observation or failed capture omits that action from the schema. A preview allows a native follow-up. Visible password nodes suppress screenshot capture and their values are omitted. If capture fails and no nodes are available, the Goal pauses. The sandbox never receives image bytes.

The top-level `ask_user` action puts one question in `text` (up to 500 characters). A pending question pauses the Goal and invalidates the previous generation. Replies are limited to 2,000 characters. The current question and draft are shared between the app and menu. The shared remember checkbox defaults to on. Turn it off to omit the text from saved answers and store a placeholder in the conversation. Sending a reply adds one `user_answer` event to the planner history and resumes with a fresh observation. Stop discards the pending reply. Neither action is allowed in a macro.

For the optional live vision test, run `scripts/test-device.ps1 -PrepareVisionGoal` and open the test Activity with `adb shell am start -n dev.androiduse.tests/dev.androiduse.AutomationFixture --ez vision true`. Start the Goal in the floating menu. The number 47 is drawn on a canvas and absent from accessibility text. Answer 5 when asked. The expected result is `PASS: 52`. Restore the original draft with `scripts/test-device.ps1 -RestoreGoal`.

## Build and validation

`security/go.lock.json` records exact module versions, upstream publication times, archive/module SHA-256 hashes and Go checksum-database records. The pinned Go SDK is covered by `security/dependencies.lock.json`. Downloads require the existing seven-day cooldown and advisory checks. Go builds use a local file proxy, a local-only toolchain and disabled VCS resolution. SDK/NDK packages must already be installed. The Go SDK archive remains unchanged. A repository-pinned source patch corrects two pointer format specifiers in the Android cgo thread local storage diagnostic. The patch manifest and the complete source file before/after application have SHA-256 pins; unexpected source, context or output fails the build. The C/C++ high-severity gate remains enabled. Third-party notices are included in the app.

`scripts/test.ps1` runs the protocol/macro tests plus real Starlark programs, rejected host access, quotas, immutable inputs, JSON cycles/alias expansion and Unicode checks. With Starlark enabled and a test workspace selected in the emulator, `scripts/test-device.ps1` checks the isolated process, native UTF-8 boundary, execution/memory pressure, cancellation, real label-based fill/click operations and pause without replay. It also exercises real SAF migration/restart, exact source sidecars, invalid/oversize external files, rejected overwrites, cancelled/disabled storage requests and saved-program reuse across separate Goals. Test-owned runs and library files are removed afterward.

The opt-in live model fixture is an offline test Activity, never packaged in anautomat. `scripts/test-device.ps1 -PrepareGoal` preserves the user's draft and configures a sum-of-squares Goal. Open `dev.androiduse.tests/dev.androiduse.AutomationFixture` and start that Goal through the floating controls. The expected result is `PASS: 338350`. Run `scripts/test-device.ps1 -RestoreGoal` afterward. The task authorizes only the fixture screen; its planner uses the normal ChatGPT connection.

Primary references: [Starlark language](https://github.com/bazelbuild/starlark), [Go implementation and resource-limit caveats](https://github.com/google/starlark-go), [embedding API](https://pkg.go.dev/go.starlark.net/starlark).
