# Uyg'ot — an alarm clock you cannot silence until you get up

[![tests](https://github.com/javohirxonahatov/uygot/actions/workflows/build.yml/badge.svg)](https://github.com/javohirxonahatov/uygot/actions/workflows/build.yml)
[![license: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

*O'zbekcha hujjat: **[README.uz.md](README.uz.md)***

An Android alarm clock built for people who switch alarms off in their sleep.
The sound does not stop when you tap something. It stops when you **point the
camera at a place you registered in advance** — your sink, a shelf inside the
fridge, the bathroom mirror — which means you have to physically get out of bed
and walk there.

Everything runs on the device. No network, no Play Services, no AndroidX, no
machine-learning runtime, **no third-party dependencies of any kind**. The
signed APK is **67 KB**.

> **Download:** [latest release](https://github.com/javohirxonahatov/uygot/releases/latest)
> · package `uz.uygot.alarm` · Android 8.0 (API 26)+
>
> The app's interface is in **Uzbek**. English and Russian are planned.

<p align="center">
  <img src="docs/screenshots/01-ring.png" width="245" alt="The alarm screen: mission kompyuter, live camera, match 88%, bar green">
  &nbsp;
  <img src="docs/screenshots/02-alarms.png" width="245" alt="Alarm list with a 07:00 weekday alarm">
  &nbsp;
  <img src="docs/screenshots/03-edit.png" width="245" alt="Editing an alarm: repeat days, mission, strictness, fallback delay">
</p>

<p align="center">
  <sub><b>Left:</b> the alarm screen — mission <i>kompyuter</i>, the live match at 88%,
  the bar green. The siren stops only once this holds above the threshold for 0.9 s.<br>
  <b>Middle:</b> the alarm list. <b>Right:</b> editing an alarm — repeat days, its
  mission with three reference shots taken, match strictness, fallback delay.</sub>
</p>

---

## How it works

**Setup, once, the evening before.** Create an alarm, attach 1–3 missions to
it, and for each mission take **three reference shots** of the place, each from
a slightly different angle.

**In the morning.** The alarm fires, the screen turns itself on over the
lockscreen, and the camera starts immediately. You point the phone at the
place. A live *match* percentage moves on screen. Once it stays above the
threshold for **0.9 seconds**, that mission is done and the next one begins.
When the last one is done, the sound stops.

## The matching

Each camera frame is reduced to three descriptors:

| Descriptor | Size | What it captures |
|---|---|---|
| Luminance grid | 32×32 | the overall shape of the place |
| Gradient-magnitude grid | 16×16 | structure, independent of lighting |
| Chroma grids (U, V) | 8×8 ×2 | separates places by colour |

Frames are compared with **Pearson correlation**, which removes each frame's
mean and contrast. That is the reason a reference captured under a lightbulb at
night still matches the same corner in grey daylight. To absorb hand shake and
framing differences, the best alignment is searched over a ±3-cell shift, and
each mission keeps three references — the score is the best of them.

The whole matcher is one dependency-free file,
[`Descriptor.java`](src/uz/uygot/alarm/Descriptor.java), about 300 lines.

### Benchmark

[`tools/MatchTest.java`](tools/MatchTest.java) generates 120 synthetic scenes,
registers three references for each, then probes them under morning-like
distortion: lighting gain 0.55×–1.55×, brightness offset, ±20 px translation,
Gaussian noise and blur. 720 same-place and 717 different-place trials:

```
Same place      : mean 0.953   worst 0.510
Different place : mean 0.202   best  0.753
Threshold 0.62  : false reject 1.1%,  false accept 0.3%
```

Both test harnesses run on a plain JVM — no emulator, no device:

```bash
bash build.sh && bash tools/run-tests.sh
```

## Why you cannot escape it

| Escape route | What stops it |
|---|---|
| Volume keys | key events are swallowed; the alarm stream is forced back to maximum every 0.8 s |
| Back button | disabled |
| Home button | the sound lives in a **foreground service**, not the activity, so it keeps playing; a watchdog brings the screen back |
| Swiping the app away | the service restarts with `START_REDELIVER_INTENT` |
| Locking the phone | the alarm screen shows over the lockscreen and turns the display on |
| A dark room | the torch switches on by itself when frames are too dark |
| Covering the lens | featureless frames are rejected (`isBlank`) |

The sound itself is synthesised sample by sample with `AudioTrack` rather than
loaded from a ringtone file, so there is no "ringtone missing" failure mode: a
two-tone siren with odd harmonics and a 9 Hz tremolo, joined after 45 seconds
by a detuned second voice, with the tremolo speeding up after 90 seconds.

**What it honestly cannot stop:** powering the phone off, Settings → Apps →
*Force stop*, or uninstalling. No app can block those.

## Not getting trapped

A false reject at 6 a.m. would leave someone under a siren they cannot turn
off, so the design deliberately keeps an exit:

- three reference shots per mission, not one;
- three strictness levels, chosen per alarm;
- the match percentage is shown live, so the failure is visible rather than mysterious;
- a **rehearsal mode** — test a mission any time without an alarm running;
- a **fallback**: after a configurable delay (15 min by default; can be turned
  off) you can type a 24-character random code instead. Still requires being
  awake, but it is a guaranteed way out.

## Install

1. Download `Uygot.apk` from the [latest release](https://github.com/javohirxonahatov/uygot/releases/latest).
2. Allow installation from unknown sources.
3. Open the app and work through **every permission card** it shows: camera,
   notifications, full-screen intent, display-over-other-apps, and the battery
   optimisation exemption. Each one is explained in place.
4. On Xiaomi / Redmi / Realme / Oppo / Huawei, also enable **Autostart** and
   mark the app as protected/locked, or the system will kill the alarm.

### First run

Create an alarm → add a mission → take three reference shots → press
**"Sinash"** (rehearse) and confirm the indicator turns green → press
**"Hozir sinab ko'rish"** (fire it now) once → save.

Do not skip the rehearsal. Take references in lighting close to what the
morning actually looks like, and choose a place with structure — a sink with
the mirror above it, the shelves inside a fridge. A blank white wall will not
work.

## Project layout

```
AndroidManifest.xml
build.sh                    Gradle-free build: aapt2 -> javac -> d8 -> apksigner
res/                        colours, styles, icons (no layout XML — views are built in code)
src/uz/uygot/alarm/
  Descriptor.java           frame fingerprint + matching          <- the interesting part
  CameraMatcher.java        Camera2 capture and frame analysis
  AspectTextureView.java    aspect-preserving preview surface
  Siren.java                synthesises the alarm waveform
  AlarmService.java         sound, vibration, wake lock, watchdog
  Scheduler.java            AlarmManager.setAlarmClock
  AlarmReceiver.java  BootReceiver.java
  RingActivity.java         the alarm screen
  MainActivity.java  EditActivity.java  CaptureActivity.java
  Alarm.java  Mission.java  Store.java  App.java  Ui.java
tools/
  MatchTest.java            matcher benchmark (JVM)
  SchedTest.java            scheduling tests (JVM)
  add_dex.py  make_icons.py
```

## Building from source

```bash
bash build.sh               # -> dist/Uygot.apk
bash tools/run-tests.sh
```

Needs a JDK 17, an `android.jar` (API 33+), Android build-tools, and Python 3.
The script finds them in this order:

1. `ANDROID_HOME` / `ANDROID_SDK_ROOT` — a normal Android SDK;
2. `UYGOT_SDK` — a hand-assembled toolchain (just `android.jar` plus a
   build-tools directory);
3. `JAVA_HOME`, or `javac` on `PATH`.

```bash
ANDROID_HOME=~/Android/Sdk bash build.sh
PYTHON=/usr/bin/python3 bash build.sh
```

There is no Gradle and no Android Studio in the loop. That was not a stylistic
choice — the app was written on a machine that had only a JRE 8 and could not
run Android Studio, so the build drives `aapt2`, `javac`, `d8`, `zipalign` and
`apksigner` directly. If that is the part you came for, it is all in
[`build.sh`](build.sh).

### Signing key

`keystore/` is gitignored — **the signing key is not in this repository.**
`build.sh` generates a fresh one on first run, which means an APK you build
cannot be installed over the one from the releases page; uninstall first. Keep
whatever key you generate, or your own future updates will not install either.
The password can be supplied with `UYGOT_KS_PASS`.

## Status and limitations

- Built and verified on the author's own device. It has not been tested across
  a range of phones, and OEM power management differs widely.
- The matcher is validated against **synthetic** scenes. A benchmark over real
  photographs of real places at different hours is the next thing it needs.
- Uzbek-only interface.
- Written with heavy use of [Claude Code](https://claude.com/claude-code); the
  commits carry a `Co-Authored-By: Claude` trailer rather than hiding it.

## License

MIT — see [LICENSE](LICENSE).
