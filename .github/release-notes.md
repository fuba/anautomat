## Screen clips during game actions

- Check the recording box under the Goal input to send clips to OpenAI for that Goal. The first eligible game preview now records two seconds automatically if the Goal has not already recorded a clip.
- To review a retry, send “Record the next jump” or “次のジャンプを録画して” using the up arrow. The next eligible tap, long press, swipe or multi-touch gesture in the same app records for two seconds by default. Earlier attempts cannot be recovered. The app does not detect deaths automatically.
- The floating menu shows recording status beside the step count. The log reports why recording is unavailable or how many frames were attached.

Recording is off by default. Clips contain timestamped screen images sampled about every 350 ms. They can include sensitive information and increase API costs. Open the floating menu during recording to interrupt and discard the clip.

The offline emulator trial covered the first preview, a retry after a follow-up, passive recording and cancellation. Live model interpretation remains unverified.

Read the [controls and privacy guide](https://github.com/fuba/anautomat/blob/v1.7.0-beta.7/docs/automation.md#short-screen-clips-for-the-planner).

## Install

In **Settings → Updates**, enable **Include beta updates**, then tap **Download** and **Install**. You can also install **anautomat.apk** below over an existing release.

To leave the beta channel, turn off **Include beta updates**. The installed beta stays in place until a newer stable version is available. Back up important exports before testing. Uninstalling erases private app data.
