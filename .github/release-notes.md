## Faster Android automation

- The planner can now launch an app and follow named menus, read several Settings pages, or fill a form in one request. It checks the current app and targets as it goes.
- For repeated read-only choices, Starlark can apply a rule to each new screen on the device. Pause interrupts the remaining steps.
- Screen previews and compact accessibility data reduce what the app sends. The planner can request a full-resolution view when it needs more detail.
- Model requests can reuse a connection during a run. API key users can opt into faster processing tiers on supported models. These tiers may cost more. ChatGPT sign-in stays on its existing plan.

See the [automation guide and measurements](https://github.com/fuba/anautomat/blob/v1.7.0-beta.2/docs/automation.md). Speed varies by device, model and task.

## Install

In **Settings → Updates**, enable **Include beta updates**, then tap **Download** and **Install**. You can also install **anautomat.apk** below over an existing release.

To leave the beta channel, turn off **Include beta updates**. The installed beta stays in place until a newer stable version is available. Back up important exports before testing. Uninstalling erases private app data.
