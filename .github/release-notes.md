## Game screens and live follow-ups

- Game-like screens now use a smaller preview. The agent can request native detail for one area. When only a small part of the screen changes, it can send that patch over an existing connection.
- For a distinctive game icon, try “Tap the yellow star 3 times.” The phone checks the icon before each tap and stops the sequence if the match becomes ambiguous. Animated backgrounds and small controls can reduce accuracy.
- Open the latest job log from the floating menu. You can scroll back without losing your place as new entries arrive.
- Send follow-up instructions from the app or the floating menu during a run. Both views share the draft, and the agent keeps recent instructions in context during longer jobs.

See the [game preview guide and measurements](https://github.com/fuba/anautomat/blob/v1.7.0-beta.4/docs/automation.md#game-previews). The image measurements use a synthetic test screen. Actual speed depends on the game, device, connection and model.

## Install

In **Settings → Updates**, enable **Include beta updates**, then tap **Download** and **Install**. You can also install **anautomat.apk** below over an existing release.

To leave the beta channel, turn off **Include beta updates**. The installed beta stays in place until a newer stable version is available. Back up important exports before testing. Uninstalling erases private app data.
