# V 2.0 beta for Android

Try “Hey V open Settings” without a pause. Standby keeps up to 20 seconds of the current utterance in volatile memory for offline decoding. Only final results can dispatch commands. If the combined phrase is missed, use the two-part flow below.

Run AI task defaults to Gemini. To use OpenAI Chat Completions, enable the OpenAI checkbox, enter its separate key and a JSON-capable model ID, then apply session settings. Provider selection is fixed for that task. Other AI features still use Gemini. A second request checks completion against an exact visible label. The label may be coincidental, so verify important results yourself. A failed action or stale screen can prompt one user-approved replan. Prior actions may already have taken effect.

On Android 14+ a blocked AI task or empty accessible window may offer a window preview. Check for private data before capture and again before sending. Send once shares the entire captured app window and goal with the selected provider for a manual hint. A vision-capable model is required. No image is saved to disk or used to trigger clicks. Stop task discards an unsent preview. Sharing cannot be undone.

## Getting started

Enable **V control** in Accessibility, return to V and choose **Start Hey V**. Grant microphone and notification access. Wait for standby. Say **Hey V** by itself and pause until the central listening card appears.

* Say **open Settings**, **open WhatsApp**, **recent apps**, **go home**, **go back**, **scroll down** or **scroll up**. App names must match a unique launcher label. Navigation happens immediately. Check the actual result.
* **Tap Search** or **type hello** brings up a review. Verify the screen and target before approving. Typing replaces text in a focused field. Sensitive screens and risky actions may be blocked. Complete sensitive steps yourself.
* Say **cancel** to dismiss, or **stop listening** while the card is open to end the session. After 18 seconds of inactivity V returns to standby. Stop anytime from V or the notification. Screen off ends listening. Restart manually after unlocking.
* Tap the V bubble for manual tools. Minimize to resume wake detection. One-shot Android recognition (Hindi or English) stops hands-free mode and may use network services.

Offline English recognition uses the microphone continuously during standby. It does not identify the speaker. Nearby audio may activate it. V does not write microphone recordings to disk. Optional AI planning sends instructions and visible UI text to the selected provider. Saved goals and drafts remain locally until cleared. Avoid private or financial screens. Screen checks are heuristic.

## Build and test

Android 8+, Java 17, SDK 35, Gradle 8.9. On Ubuntu run bash ci/voice.sh to prepare assets, then gradle :app:assembleDebug :app:assembleDebugAndroidTest. Run python3 ci/smoke.py only on a disposable emulator as it changes accessibility settings. CI tests typed approval and synthetic PCM recognition with an Android 35 emulator. Test the real mic, accent, device battery management and lock/stop behavior on your phone. The Actions ZIP contains a debug APK. Updates require the same signing key.

Uses Alpha Cephei Vosk and vosk-model-small-en-us-0.15 under Apache 2.0 (https://alphacephei.com/vosk/models), and JNA (https://github.com/java-native-access/jna). The application ID remains com.droidpilot.

## Multi-step control

Use the V bubble with **Run sequence** or speak commands separated by “then”. Try “open Settings then scroll down”, “search Maps for coffee” or “open YouTube and search for guitar lessons”. Search links require approval before leaving the device. Taps require a unique exact label. Review typing carefully because it replaces a focused field. Use Stop task on the floating strip to cancel remaining steps. Previously dispatched actions cannot be undone.

For a free-form goal, configure a provider key in V, open the target app, tap V and choose **Run AI task**. V requests approval before sending visible accessibility text and your goal to the provider for each app transition. During that task, later screens in the approved app can be shared automatically. V may go back or scroll, and asks before other supported actions. Avoid private content. Automated screen checks are imperfect. Images are advisory only. The task stops on unchanged screens, repeats, two minutes or eight actions. A screen change does not prove success. Check the result.

The emulator uses synthetic speech and a scripted planner for repeatable tests without a Gemini key. The Settings timing measures from an injected command to a visible approval button including UI polling. It excludes speech recognition and network latency.

## Timing in 1.2

The emulator runs the Settings sequence three times. The instrumentation stream reports milliseconds for the original UI observation (400 ms polling), internal proposal preparation, and first action dispatch. These overlap. Do not add the times together. The screen checker uses accessibility callbacks with a timer fallback and requires two matching changed snapshots. Speech input uses 40 ms frames with final recognition required. If you pause mid-command, verify the transcript before approving a step.

When a local sequence starts by launching a resolved app, V waits for a new window in that app. If the next action is a tap, V checks the exact target twice by label and position. On approval V scans for sensitive content, rechecks the target and requires a unique match before clicking. If the app reuses the current window, the task may stop. In that case run the remaining command on the already-open screen.

## Direct settings pages

Say "open display settings", "open Wi-Fi settings", "open Bluetooth settings", "open network settings", "open sound settings", "open location settings", "open app settings", "open storage settings" or "open battery saver settings". These open Android pages without changing a setting. Availability varies by device. The display shortcut test measures command to visible brightness controls separately from the multi-step test.
