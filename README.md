# anautomat

**Give your phone a goal. Let it build the tool.**

An Android agent that reads the screen and operates across apps. Connect with ChatGPT or your own OpenAI API key. Choose a model and answer follow-up questions from the floating menu.

[Download APK](https://github.com/fuba/anautomat/releases/latest/download/anautomat.apk) · [Watch the demo](https://github.com/fuba/anautomat/releases/download/v0.1.2/anautomat-fractal-demo.mp4) · [Security](SECURITY.md)

[![One goal creates a working Mandelbrot explorer on Android](docs/demo/fractal-demo.gif)](https://github.com/fuba/anautomat/releases/download/v0.1.2/anautomat-fractal-demo.mp4)

One goal. **32 steps. A working Mandelbrot explorer.** anautomat installs Python in Termux, writes an HTML/JavaScript canvas app, starts a server on `127.0.0.1`, opens Chrome, zooms twice, and resets the view. The generated app has no external code dependencies.

The video shows a real emulator run. The 54-second edit labels accelerated sections; the GIF is a further sped-up preview. [Full recording](https://github.com/fuba/anautomat/releases/download/v0.1.2/anautomat-fractal-full.mp4), [exact goal and setup](docs/demo/README.md), and [generated source](docs/demo/generated-index.html) are available. The PC installed the APKs and recorded the emulator; inference and every goal action ran inside Android.

## Code and macros

The agent writes **Starlark**: short, Python-like programs that run entirely on the phone. anautomat supplies `ui.fill("Result", value)`, `ui.tap("Verify")` and other guarded operation APIs. The interpreter receives data and queues operations in a fresh permissionless Android process. No compiler, PC bridge or runtime download is needed on the phone.

```python
def main():
    total = 0
    for n in range(1, 101):
        total += n * n
    ui.fill("Result", str(total))
    ui.tap("Verify")
    return total
```

This program completed the offline Android smoke test in two model steps. [Exact run and screenshot](docs/automation-evidence.md).

Macros execute up to 32 validated operations sequentially without a model request between them. Label-based targets are resolved immediately before each operation and must be unique. Package guards, optional visible-text guards and settling delays prevent a stale batch from continuing after a mismatch. Pause or failure discards remaining actions; manual resume reads the screen again. Disable Starlark execution in Settings when it is not needed. [Tool APIs, limits and security boundaries](docs/automation.md) · [On-device test evidence](docs/automation-evidence.md).

## Install

1. Download **anautomat.apk** from GitHub Releases. Android 11 or later is required.
2. Install the APK and open anautomat. Android may ask you to allow installation from the browser or file manager.
3. Open anautomat **Settings**. Tap **Accessibility settings** and enable anautomat. On devices that restrict accessibility for sideloaded apps, use **App info → Allow restricted settings**, then return to Accessibility settings.
4. Choose **Continue with ChatGPT** and complete sign-in and consent in the system browser. After the app verifies and saves the credentials, it returns to the control center. If your device blocks the automatic return, tap **Open anautomat** on the completion page.
5. Choose a model in **Settings → Connection** or in the floating menu. Return to your job, enter a goal and press **▶**.

Execution needs internet access. ChatGPT sign-in requires plan-inference access. Both connection modes run directly on Android without a PC bridge. This independent experimental project is unaffiliated with OpenAI and Google.

### Use your own OpenAI API key

To use API billing, skip ChatGPT sign-in and choose **Connection → OpenAI API**. Enter a personal key in the protected dialog. Leave **Model ID** empty to load the project catalog or enter an exact ID to skip the list request. With an explicit ID, the first inference checks access. API charges are separate from ChatGPT.

The [models endpoint](https://developers.openai.com/api/reference/resources/models/methods/list/) lists IDs available to the project. The picker filters likely general-purpose models by name. Choose one that supports Responses, [structured outputs](https://developers.openai.com/api/docs/guides/structured-outputs/) and [image inputs](https://developers.openai.com/api/docs/guides/images-vision/). **Enter model ID** supports IDs outside the filtered list. Change models while idle or paused. Stop the Goal before switching credentials. Each connection remembers its own model. **Remove key** deletes the local copy. Revoke keys through the OpenAI dashboard.

OpenAI [recommends server-side key storage](https://help.openai.com/en/articles/5112595-best-practices-for-api-key-safety). This optional personal-device mode stores your own key on the phone, encrypted with Android Keystore. A compromised device can still expose a key during use. Use a dedicated project key with limited permissions. Keep credentials out of Goals and replies.

### Screen reading and questions

The agent starts with accessibility labels and screen bounds. It attaches a screenshot automatically for sparse trees, the 350-node limit and visible SurfaceView or TextureView content. If text alone is ambiguous, the model can request a new observation with an image. That request uses another step. When Android cannot capture an image, accessible nodes remain available. An empty observation without an image pauses execution. Visible password nodes suppress image capture and their text is omitted. On game-like screens the agent uses a preview up to 640 pixels on the long edge. It can zoom in on a small region, send a patch for a localized change or match a distinctive game icon locally before each requested tap. Other detailed backgrounds may use a larger JPEG preview. The agent can request a native-resolution screenshot when small text or controls are unclear. See [image encoding and measurements](docs/automation.md#adaptive-image-encoding).

After an action, the agent listens for Android window, content, text and scroll changes. It reads the screen after a short quiet period, with a timeout for silent or continuously changing apps. Explicit waits and macro delays still apply. The planner can fill a uniquely labeled field directly or group predictable operations in a guarded macro. [Timing and local benchmark](docs/automation.md#action-timing)

When the model needs a preference or missing detail, the Goal pauses and shows a question. Type a reply and tap **↑** to continue with a fresh observation. The app and overlay share one draft. Closing the menu keeps the question pending. Reopen it with the **?** badge or use **■** to end the Goal. Waiting consumes no inference steps. Replies go to the selected model as part of the current Goal.

Release APKs use a persistent release signing certificate. Development APKs use a separate debug certificate and cannot be updated in place to the release build. The application ID remains `dev.androiduse` for compatibility with the prototype's data and settings.

### Transparent pages

Open the floating menu over the target app. Try one of these Goals.

- “Translate the visible instructions into Japanese. Put the captions over the English text and let my touches pass through.”
- “Put a Check button near my right thumb. Each press should tap the visible Verify button once.”
- “Show a compact video player over the bottom left of this screen. I will pick a local file.”

The model creates an HTML/CSS page and chooses the initial touch mode. The Goal ends when the page opens. A **filled hand** means the page receives input across the screen. Tap the hand to let touches reach the app below, including underneath captions. Use **×** to dismiss the page. Both controls belong to Android host code and stay outside the document. For media pages, tap the paperclip to choose a local audio or video file and press Play.

Translations are snapshots. Re-run the Goal when the text changes. Controller bindings use fixed screen positions, so check the layout before pressing. Changing the focused app, locking the device, changing the display configuration or starting a new Goal closes the page. [Page format and limitations](docs/automation.md#transparent-pages)

### Updates on the phone

The app checks for stable releases by default. In **Settings → Updates**, choose **Check for updates** or leave automatic checks on for checks about every six hours. Android battery and background restrictions can delay checks. Allow notifications for a one-time alert per version.

**Beta access is optional.** On version 1.6.1 or later, turn on **Include beta updates** to check immediately and include signed beta releases in future checks. The app picks the newest eligible version, including a newer stable release. Beta builds can be unstable and use the same app data as stable builds. Back up important exports before testing.

Turn the switch off to discard the pending update and check for stable releases only. If a beta is already installed, keep it until a stable release with a higher version code appears. Uninstalling would erase local data.

Tap **Download**, then **Install**. The first time, Android asks you to allow installation from anautomat; return and tap Install again. Android always asks for installation confirmation. End any active or paused Goal before installing. Updates preserve application data and sign-in.

The updater accepts only this repository's versioned release assets for the selected channel, bounds downloads, checks SHA-256 against `SHA256SUMS` and GitHub's asset digest when present, and requires the same package ID and signing certificate as the installed app with a strictly newer version. APKs are kept in private cache and exposed only through a read-only URI grant to Android's installer. A development build cannot install production releases because their signing certificates differ. No additional update SDK, server, API key, or PC is required.

## Controls

For fast visual tasks, select an OpenAI API key and check **Use Decisions API on this screen (paid)** in the floating menu over the target app. This requests [decision_loop](docs/automation.md#visual-decision-loop) directly. Review the proposed controls and paid request limits before approving screen sharing.

For motion-sensitive tasks, check the screen recording option under the Goal input before pressing **Run**. This sends clips to OpenAI for that Goal. The first eligible game preview records 15 seconds automatically. When a screen action fails or the planner is unsure it worked, the planner reviews a clip before continuing in the same eligible window. Check the log for what it observed and how it plans to adjust. On a game preview, try “Hold right for 800 ms and tap jump after 200 ms while still holding right.” [Clip privacy, timing and multi-touch controls](docs/automation.md#short-screen-clips-for-the-planner)

- The translucent circular button stays above other apps while the accessibility service is connected. Drag it to reposition; tap it to open the menu in place.
- Opening the menu keeps execution running. The app and floating menu share the microphone, play/pause and stop controls. The primary button starts an idle goal, pauses a running goal, resumes a paused goal, or continues after the step limit. Its tooltip and accessibility label describe the current action.
- The microphone opens Android's speech recognizer. Review the recognized goal before running it. Speech service availability and audio processing depend on the installed provider.
- **■** ends the current session in either surface. **Open control center** returns to the app. Sign-in cancellation is a separate action in the connection section.
- Both GOAL fields share a persistent draft and synchronize while typing, including voice input from either surface. During execution, pause or a step-limit stop, the conversation starts with the active goal and the floating editor locks the goal and voice controls. End the session with **■** before changing the goal.
- The white orbiting point indicates execution. A small pause badge indicates pause. The bottom ticker shows each new progress message once, for up to eight seconds, when the app and menu are hidden. Swipe it left or right to dismiss that message; streaming appends do not restore a dismissed message. Seen messages stay suppressed across app switches and overlay recreation. Messages received while the app or menu is open are not replayed later. Full history remains in the app log.

Goals have **no step limit by default** in both the app and the floating menu. Each inference can consume tokens and incur API charges. Set a positive **Step limit** to cap requests per run or continuation. Clear the field or enter 0 to restore unlimited steps. Explicit limits survive upgrades. On exhaustion, **▶** continues in either surface. It grants another configured budget while preserving the active goal, action history, cumulative step number, token usage and log file. Execution/continuation state is held in memory and is lost when the service or process stops. Each inference has a 150-second timeout.

When Starlark fails, an action is rejected or a macro stops partway through, the model gets the error and a fresh observation to plan its next action. This uses another inference step. The host discards any remaining operations. Pause or stop also cancels a pending delay, including long waits such as `ui.wait(30000)`.

Temporary response failures, interrupted streams, network timeouts and eligible HTTP failures trigger at most two automatic retries, with approximately 2- and 4-second backoff plus jitter. Valid `Retry-After` delays are honored; delays longer than a day pause instead. Authentication, permission, quota and malformed response errors pause immediately. After retries are exhausted, press the play icon to resume manually. Each retry reads the current screen and counts toward the configured step budget. Only inference is retried; partially streamed actions are discarded and device actions are never replayed by the retry mechanism. The [OpenAI error guide](https://developers.openai.com/api/docs/guides/error-codes) describes the backoff and rate-limit behavior used here.

Resume preserves an in-memory session while the accessibility service stays alive. Ending the session, force-stopping the app or restarting the service does not retain a resumable execution; saved goals and exported logs remain available.

The overlay is hidden briefly during screen capture and input so it does not intercept the target app. Android can suppress accessibility overlays on protected system screens; visibility is not guaranteed on every surface. Already dispatched gestures may finish after pause or stop. Late inference results from a cancelled generation are ignored.

## Language

English is the default interface language; Japanese translations are included. Android 13 and later expose **App language** in **Settings**. Earlier versions follow the system locale. Voice-recognition language and planner reasons follow the app locale. Existing goals and historical logs retain their original language.

Repository documentation, comments, workflows and release notes are written in English. Japanese is confined to translation resources and escaped localization test data.

## Workspaces, jobs and runs

Open the sidebar with the top-left button or swipe right from near the left edge. Swipe left to close it. At 680 dp of usable width the sidebar stays beside the run. Use **+** beside **Workspace** or **Jobs** to create one. Tap the workspace name to switch. Each job keeps its own GOAL and lists its runs by time and goal.

Select **New run**, edit the GOAL and press **▶**. The conversation shows your goal, action summaries, questions, replies and outcome. Send a follow-up to redirect the current run. A running agent interrupts its pending work and observes again. A paused agent waits for **▶**. Answering a question resumes the run. End the run before switching jobs or workspaces.

Open **Settings** from the sidebar or the top-right button to manage the connection, model, language, execution limits, updates and storage. Back returns to the conversation.

- **Memory** holds shared notes and replies. Leave **Remember in this workspace** checked for reusable answers or clear it before sending a one-time reply. Use **×** beside a saved answer and then **Save** to forget it. Keep secrets out of notes and replies.
- Select a run to read the conversation. The log button opens the full log and saved Starlark source. **Use this goal** copies the old goal into the editor for review before starting. In the floating menu, **Runs** lists runs across the workspace. A fresh run starts with empty interpreter state and action history.
- Notes, recent answers and job and workspace names go to the selected OpenAI connection on each step. Older replies, logs and code can be retrieved on demand. Use separate workspaces for unrelated contexts. The selected workspace belongs to the device and persists across connection changes.
- The initial workspace retains your previous GOAL, on-screen history, chosen folder and macro library. New run records start with this update. Older exported logs stay in place.

## Logs

The recent log under **Settings → Storage** supports scrolling, selection and copying. It uses one line break per entry. Auto-scroll follows new entries only when you are already at the bottom. The recent log retains up to 500 entries or 150,000 JSON characters and is encrypted in app-private storage.

- Optionally choose an **Export folder** to keep a plain-text copy of each run. Each new workspace gets its own subfolder under `workspaces/<id>/`. Within that folder you will find `runs/<time + summary>/`: compact logs, exact Starlark source, inputs, results and macro execution records. Store reusable programs in `macros/`; ask anautomat to save, list or read one for a later Goal. Existing folder settings and old exports are retained. See [workspace details](docs/automation.md#workspace-and-reusable-macros).

```
runs/2026-10-15_16-55-00-123_Open Settings_a1b2c3d4/log.txt
```

Names use the start time in Japan Standard Time, including milliseconds, followed by the first sentence of the goal shortened to 36 Unicode characters. Forbidden filename characters are removed. This title is a deterministic excerpt, without an additional model call.

New entries, pause, continuation and completion update the same file in the background. The 500-entry UI limit does not truncate the run's exported history. Selecting a folder after a run exports the retained last run; before any run using the new logger, the existing UI history is exported as **Log history**. **Disconnect folder** stops future updates. **Clear log** clears the UI history. It leaves saved runs, workspace memory and exports intact. Save errors appear in **Storage**.

Local history, run conversations, workspace notes, saved replies, private run archives and the latest-run recovery copy are encrypted with Android Keystore. Exported files are ordinary text in the folder you choose and may contain goal text and public reasoning summaries. No authentication tokens, raw API responses or private chain-of-thought are logged.

## Data and supported operations

During execution, screenshots when needed, visible UI text, installed-app labels, the goal, replies and action history are sent directly to the official OpenAI Responses endpoint. OAuth tokens are encrypted, excluded from backups and refreshed when required.

Supported actions: launch app, tap, long press, swipe, replace focused editable text, commit text to custom inputs such as Termux and press Enter (Android 13+), Back, Home, Recents, notifications, quick settings, wait and completion/block reporting. The planner re-observes the screen after each action.

Protected screens, unlocking, biometric authentication, root-only operations, arbitrary key injection beyond Enter, multitouch and input fields without an Android input connection are unsupported. Sensitive actions require explicit goal authorization in the model prompt; this does not constitute a complete approval system. The app has not been prepared for Play Store distribution.

Completed responses contribute to displayed goal token usage. A numeric rate-limit remaining-tokens header is shown only when the API provides it. This is not the remaining allowance of the entire ChatGPT plan. Cancelled or failed requests without a completed usage event cannot be counted.

## Build and test

The app uses Java and native Android resources, with a Go implementation of Starlark and a small JNI byte-array bridge. There is no Gradle. Builds require Windows, PowerShell 7, Python 3.10+, a JDK 17+, Android SDK **platform 36 / build-tools 36.0.0**, and **NDK 29.0.14206865**. CI uses preinstalled Java 21 and Android SDK/NDK packages from `windows-2025`. The scripts fetch a pinned Go SDK and module archives only after a seven-day cooldown and upstream/hash checks. Go builds use a local file proxy with network resolution disabled; the phone receives only the compiled interpreter.

Set `ANDROID_HOME` and `JAVA_HOME` when the tools are not in their standard Android Studio locations. `ANAUTOMAT_JAVA_HOME` overrides JDK selection; `ANAUTOMAT_PYTHON` overrides the Python executable.

```powershell
./scripts/test.ps1
python -m unittest discover -s tests -p 'test_*.py' -v
./scripts/build.ps1
./scripts/start-emulator.ps1
./scripts/install.ps1 -Serial emulator-5556
./scripts/test-device.ps1 -Serial emulator-5556
```

`build/anautomat.apk` is the development APK. The dedicated emulator is named `AndroidUse_Test` and uses port 5556. Install the SDK's `system-images;android-36.1;google_apis_playstore;x86_64` package before creating it. Device tests check Keystore encryption/tamper rejection, shared-goal synchronization and English/Japanese resources; if an export folder is configured, they also check actual SAF file writes and same-file updates using a separate temporary test file.

Tests download only the locked, checksum-verified test JSON library after its cooldown. Builds do not install or upgrade SDK packages. Do not use `uiautomator dump` during an active goal: UI Automation can suppress the accessibility service. Screen capture is safer for observing a live run.

## CI and releases

Pushes to `main` and `codex/beta`, pull requests and a weekly schedule run the build, JVM tests, security-gate regression tests, dependency age/integrity checks, GitHub advisory audit, Gitleaks secret scanning, actionlint, Android manifest policy, translation parity and CodeQL for Java/Go/C/Python/Actions. High-severity CodeQL findings fail the job. Development APKs are available as workflow artifacts.

CI downloads have a **seven-day cooldown**, exact versions and SHA-256 checksums. Actions are pinned to full commits and their release age is checked before execution. The CodeQL bundle is explicitly locked; the build never requests an unpinned latest SDK/JDK. See [SECURITY.md](SECURITY.md) for the trusted runner-image boundary and failure behavior.

Develop stable releases on `main` and previews on `codex/beta`. Push a tag such as `v1.6.1` to publish a stable release as Latest. Tags such as `v1.7.0-beta.1` publish a GitHub prerelease and preserve the stable download link. Beta numbers run from 1 through 99 and require patch zero. Stable patch numbers run from 0 through 900. The remaining 99 version codes precede the next minor or major release so Android can upgrade a beta to the final release. Security checks run first. Only then does it build and sign `anautomat.apk`, attest provenance and publish an APK plus `SHA256SUMS` to GitHub Releases. Signing requires these repository secrets:

- `ANDROID_KEYSTORE_BASE64`: base64-encoded PKCS12 release keystore.
- `ANDROID_KEYSTORE_PASSWORD`: the store/key password.
- `ANDROID_KEY_ALIAS`: the signing alias.

Keep a secure backup of the signing key. Losing it prevents in-place updates to installed release APKs. Release keys and device data are excluded from Git.

Verify a downloaded APK's provenance with GitHub CLI:

```sh
gh attestation verify anautomat.apk --repo fuba/anautomat
```

The monochrome identity and original SVG mark are documented in [design/README.md](design/README.md). Run `scripts/sync-icon.ps1` after editing the mark; the build also runs it automatically.

## Live Monitor

Open **Live Monitor** from Settings or the floating menu before running a Goal. Start Wi-Fi, Bluetooth LE or both and share the corresponding QR. Watch from the same trusted Wi-Fi network or open the [Bluetooth pairing page](https://fuba.github.io/anautomat/live/) on a nearby compatible device. [Connection and privacy guide](docs/live.md).

## License

[MIT](LICENSE).

For native updater verification, run `scripts/prepare-update-tests.ps1`, reinstall the normal development APK, and run `scripts/test-device.ps1`. Optional fixture APKs stay in ignored `build/update-test-assets`; they exercise matching-signature acceptance and different-signature/version rejection without installing a fake newer app. Native update tests also contact the real GitHub API and checksum asset and check the private provider and persisted network job.
