## Review missed actions before retrying

- Enable screen recording under the Goal input to send short clips to OpenAI for that Goal. No follow-up instruction is required.
- When a screen action fails on the device or the planner reports a missed or uncertain result, anautomat records two seconds in the same eligible window. If the attempt was already recorded, the planner reviews that clip.
- The planner must describe what it saw and what to change before the next action runs. Look in the run log for the review. An immediate retry by tap, long press, swipe or multi-touch is recorded too.

Recording is off by default. Clips contain timestamped screen images sampled about every 350 ms. They can include sensitive information and increase API costs. Open the floating menu during recording to interrupt and discard the clip.

The planner can miss game events. A recording started after a failure cannot recover earlier footage. Secure stops, recording restrictions and step limits still apply.

Read the [controls and privacy guide](https://github.com/fuba/anautomat/blob/v1.7.0-beta.8/docs/automation.md#short-screen-clips-for-the-planner).

## Install

In **Settings → Updates**, enable **Include beta updates**, then tap **Download** and **Install**. You can also install **anautomat.apk** below over an existing release.

To leave the beta channel, turn off **Include beta updates**. The installed beta stays in place until a newer stable version is available. Back up important exports before testing. Uninstalling erases private app data.
