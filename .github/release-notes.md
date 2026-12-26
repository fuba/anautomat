## Multi-touch controls and short screen clips

- In a game that permits automation, try “Hold right for 900 ms and tap jump twice while moving.” A single gesture can combine 2–5 presses lasting up to 1.5 seconds in total. Experimental flight and orbit controllers can also use fixed button combinations. Review the positions and timings before approving the session.
- To let the planner watch motion, check the recording box under the Goal input before starting. This option is off by default and resets for each Goal. The planner can request 1–5 seconds at a time. A red dot marks recording. Open the floating menu to interrupt and discard the clip.
- The app sends timestamped screen images to OpenAI for the next decision. Images can increase API costs. Sampling about every 350 ms can miss fast events. Keep sensitive information off screen. The app records no audio and saves no video file.

An offline emulator test verified two taps during a continuous hold, frame capture, request assembly and cancellation. Live model interpretation of the clips has not been tested.

Read the [controls and privacy guide](https://github.com/fuba/anautomat/blob/v1.7.0-beta.6/docs/automation.md#short-screen-clips-for-the-planner).

## Install

In **Settings → Updates**, enable **Include beta updates**, then tap **Download** and **Install**. You can also install **anautomat.apk** below over an existing release.

To leave the beta channel, turn off **Include beta updates**. The installed beta stays in place until a newer stable version is available. Back up important exports before testing. Uninstalling erases private app data.
