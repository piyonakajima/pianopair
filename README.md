<p align="center">
  <a href="https://github.com/piyonakajima/pianopair"><img src="docs/mark.svg" width="88" height="88" alt="PianoPair"></a>
</p>

<h1 align="center">PianoPair</h1>

<p align="center"><strong>An Android recorder for Bluetooth MIDI pianos. One take, two MIDI files.</strong></p>

<p align="center"><strong>English</strong> &nbsp; · &nbsp; <a href="README.ja.md">日本語</a> &nbsp; · &nbsp; <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">
  <a href="https://github.com/piyonakajima/pianopair/releases/tag/v1.0.0"><img src="https://img.shields.io/badge/APK-v1.0.0-006b61?style=flat-square" alt="APK v1.0.0"></a>
  <a href="AndroidManifest.xml"><img src="https://img.shields.io/badge/Android-12%2B-107364?style=flat-square" alt="Android 12+"></a>
  <a href="#standby"><img src="https://img.shields.io/badge/Bluetooth-LE%20MIDI-17697a?style=flat-square" alt="Bluetooth LE MIDI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-af472e?style=flat-square" alt="MIT License"></a>
</p>

<p align="center">
  <a href="https://github.com/piyonakajima/pianopair/releases/download/v1.0.0/PianoPair-1.0.0.apk"><strong>Download the signed APK (109 KiB)</strong></a>
  &nbsp; · &nbsp; <a href="https://github.com/piyonakajima/pianopair/releases/tag/v1.0.0">Release notes</a>
  &nbsp; · &nbsp; <a href="https://github.com/piyonakajima/pianopair/issues">Issues</a>
</p>

You sit down to warm up, play four bars you like, then lose the second bar while reaching for Record. PianoPair starts a take on the first note it receives from your connected piano. When you pause, you get two MIDI files. Keep your phrasing in **Original**, or try **Polished** against a drum track before deciding which one to use.

<p align="center">
  <img src="docs/phone.png" alt="Register a piano on a phone" width="30%">
  <img src="docs/fold.png" alt="Compare Original and Polished on an unfolded device" width="64%">
</p>
<p align="center"><sub>Phone and unfolded layouts. The take history is simulated. The app interface is in Japanese.</sub></p>

<p align="center"><a href="#start">Quick start</a> &nbsp; · &nbsp; <a href="#files">Files</a> &nbsp; · &nbsp; <a href="#timing">Timing</a> &nbsp; · &nbsp; <a href="#standby">Standby</a> &nbsp; · &nbsp; <a href="#faq">FAQ</a> &nbsp; · &nbsp; <a href="#build">Build</a> &nbsp; · &nbsp; <a href="#contributing">Contribute</a></p>

<a id="start"></a>

## Record your first take

You need an Android 12 or newer phone with Bluetooth Low Energy and MIDI support. Use a piano with built-in Bluetooth MIDI, or a MIDI adapter such as the Yamaha MD-BT01. A Bluetooth audio connection alone cannot carry key presses.

The app is in Japanese. The labels below match what you’ll see in version 1.0.0.

1. Install the APK from Downloads, turn on Bluetooth and power up the piano. If a tablet or another music app is using the adapter, disconnect it first.
2. Tap **ピアノを探す** (Find piano). Allow Nearby devices and enable notifications to see connection status on the lock screen. Select your device in PianoPair. The app remembers one piano at a time.
3. Wait for **録音待ち** (Ready). Play four bars twice, a little softer in the left hand the second time. Hold the final chord with the damper pedal, release the keys, then lift your foot. Wait 12 seconds.
4. Under **最近の演奏** (Recent takes), tap **原演奏** (Original) and **補正版** (Polished) to compare them. To start a fresh take immediately, tap **ここで保存して次の演奏へ** (Save and continue) while recording.

Want two separate takes? Release the keys and pedal between passes and wait for the first save. If the piece has a long rest, increase the pause in **設定** (Settings) before you start.

<details>
<summary>Verify the APK or use the backup download</summary>

Download the checksum next to the APK and run the command from that directory on Linux. [SHA256SUMS](https://github.com/piyonakajima/pianopair/releases/download/v1.0.0/SHA256SUMS) · [Backup APK](https://github.com/piyonakajima/pianopair/raw/refs/heads/main/downloads/PianoPair-1.0.0.apk)

```text
ff106d94e3f22af91bb4b8e717a74cd9e48b9051f043ee31ab95e0832fe9579b  PianoPair-1.0.0.apk
```

```bash
sha256sum -c SHA256SUMS
```

</details>

<a id="files"></a>

## One performance, two MIDI files

Open `Download/PianoPair/` on your phone. Files from one take share a timestamp, such as `PP_20261231_204530_012`.

| Suffix | What’s inside | When to use it |
| --- | --- | --- |
| `_Original.mid` | Key presses and releases, velocities, pedal values and other channel messages at their received times | Check how the hands line up or keep a rubato passage |
| `_Polished.mid` | Small timing changes that preserve pitches, velocities and pedal timing | Try the take against a bass line or a click |
| `.musicxml` | Optional two-staff draft from Original with estimated chord symbols | Open it in a notation editor and refine the score |
| `_Preview.wav` | Optional synthesized piano preview of Polished, up to 30 seconds | Send a quick listen to someone without a MIDI player |

**Compare in a DAW.** Tap **共有する** (Share) and choose **原演奏と補正版を一緒に** (Both MIDI files). Import each file onto a separate instrument track at the same start position. Use the same piano sound on both, turn off quantization on import, and solo one track at a time. Listen for the space between the bass note and the right hand.

Both MIDI files contain the full take. They use Standard MIDI File format 0, one track, 15,360 ticks per quarter note and one tempo per take. Times round to the nearest tick. System messages, including SysEx, are excluded. If the link drops, PianoPair attempts to save the take and adds missing note and pedal releases so playback can end cleanly.

<a id="timing"></a>

## How much does Polished move a note?

Suppose the surrounding beats are steady and one note lands 30 ms late. With room to move and the default strength of 35%, PianoPair shifts that note 10.5 ms earlier. It still lands 19.5 ms behind the beat. The maximum move at this setting is 12.6 ms.

![With a 35% correction a note 30 ms late ends up 19.5 ms late](docs/timing.svg)

[The timing code](src/jp/piyonakajima/pianopair/MidiFiles.java) looks for agreement between nearby attacks. Notes played within 30 ms of the first note in a group move together, so a chord keeps its internal spacing. Unclear beats and fast ornaments can pass through untouched. With fewer than four attack groups, the two files are identical.

Change these values in **設定** and tap **保存** (Save). Existing files stay as they are.

| Setting | Default | What to try |
| --- | --- | --- |
| タイミング補正 · Timing strength | 35% | Choose 0% to 100%. At 0%, both MIDI files are identical. |
| 演奏を区切る休止 · Pause between takes | 12 s | Choose 3 to 90 s. If a key or damper stays down, 120 s of inactivity ends the take. |
| テンポを自動推定 · Detect tempo | On | If you get half or double the expected tempo, turn this off and set 40 to 220 BPM manually. |
| 楽譜も保存する · Save score | Off | The draft uses 4/4 and a sixteenth-note grid. Middle C divides the staves. Hand assignment and pedal resonance are left for you to edit. |
| 試聴音声も保存する · Save preview | Off | Adds the WAV file. The preview treats sustain as on or off. MIDI retains the pedal values that arrived. |

<a id="standby"></a>

## Screen off and automatic reconnection

Registering a piano starts an Android foreground service. While standby is active, the service can keep listening after you leave the app and try to reconnect the next time you turn on the piano. **Wait for 接続済み (Connected) in the notification before playing.** Notes played before the connection completes cannot be recovered.

Tap **待受を停止** (Stop standby) in the notification to switch it off. Tap **待受を開始** (Start standby) in the app to resume. After a reboot or app update, PianoPair tries to resume if standby was on and permissions are still granted. Reopen the app after a force stop.

> [!IMPORTANT]
> The target setup is a KORG D1 with a Yamaha MD-BT01. Connection and reconnection have been tested with simulated devices. Real Bluetooth latency, power cycling and long sessions with the screen off still need hardware testing. Try a short take with the phone locked before relying on it.

Standby uses battery. If your Galaxy stops listening when locked, try **Unrestricted** under the app’s battery settings.

<a id="faq"></a>

## Frequently asked questions

<details>
<summary>Why can’t I find the piano?</summary>

Check Bluetooth, the Nearby devices permission and any connections to other devices. With an MD-BT01, check whether its light is blinking. After several quick scans, wait 30 seconds before searching again. For a registered piano, stop and restart standby. If its address changed, tap **機器変更** (Change device) to register it again.

</details>

<details>
<summary>Why does playback stop after 30 seconds? Where is my piano’s sound?</summary>

The in-app player and WAV preview synthesize the first 30 seconds. Open a MIDI file in a sequencer to hear the entire take through your chosen instrument. To capture the piano’s own sound, record its audio separately.

</details>

<details>
<summary>Where are my older takes? What if a save failed?</summary>

The app lists the latest 120 takes. Older exports stay in Downloads. Moving a file can break its entry and reinstalling the app resets the list. If a save fails, free up space and tap **再試行** (Retry) or reopen PianoPair. The app keeps a temporary local journal for recovery, but an interrupted recording may be incomplete.

</details>

<details>
<summary>Does anything leave my phone?</summary>

Capture, timing correction and export run locally. The [Android manifest](AndroidManifest.xml) requests no microphone, location or internet permission. To share a take, choose the receiving app yourself via **共有する**.

</details>

<a id="build"></a>

## Build from source

With Bash and JDK 21 you can run the six host test suites. They cover MIDI parsing, take boundaries and recovery, timing, notation, audio and a simulated Bluetooth connection.

```bash
git clone https://github.com/piyonakajima/pianopair.git
cd pianopair
bash tests/run.sh
```

For the APK, use Linux with zip, OpenSSL, Android SDK Platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` to the SDK root, then run the build.

```bash
bash build.sh
```

The script writes `build/apk/PianoPair-1.0.0.apk`. On the first build it generates a signing key and password in `private/`. Keep them out of version control. A locally signed APK cannot update an installation signed with the release key.

After building, install Maven, curl and unzip and run `bash verification/check.sh`. The [Robolectric checks](verification/UiCheck.java) use a simulated Android 15 device to exercise phone and foldable layouts, retry after a failed save, and service startup and shutdown. The first run downloads dependencies.

<a id="contributing"></a>

## Contributing

[Report a hardware test](https://github.com/piyonakajima/pianopair/issues/new) with the phone, Android version, piano and adapter model. Try turning the piano off and on with the screen locked. Did it reconnect? Was the first note after connection captured? Did the pedal behave as expected? Do both MIDI files open? Please leave out Bluetooth addresses and private recordings.

For code changes, start with [PianoLink](src/jp/piyonakajima/pianopair/PianoLink.java) for connection state, [Capture](src/jp/piyonakajima/pianopair/Capture.java) for splitting takes or [Archive](src/jp/piyonakajima/pianopair/Archive.java) for saving files. A small regression case in [tests](tests/) helps others reproduce a fix.

## License

[MIT License](LICENSE) · © 2026 [piyonakajima](https://github.com/piyonakajima)
