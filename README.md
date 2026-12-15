# AutoBridge

[![Checks](https://github.com/vlad8110/AutoBridge/actions/workflows/ci.yml/badge.svg)](https://github.com/vlad8110/AutoBridge/actions/workflows/ci.yml)

Wireless Android Auto for GM electric trucks and SUVs that run **Android Automotive OS** (Google
built-in). GM dropped Android Auto from these cars; AutoBridge brings it back as an ordinary app,
with no changes to the car and no root. Built and driven every day in a **2025 GMC Sierra EV**.

![Android Auto on a GMC Sierra EV, with AutoBridge's truck bar under it](docs/screenshots/sierra-android-auto.png)

| Car | Status |
|---|---|
| **GMC Sierra EV** | Daily driver. Everything below works. |
| **Chevrolet Silverado EV** | Works day to day (tester's truck). Settings and the equalizer in GM's Chevrolet look. |
| **Cadillac Vistiq** and other Cadillac EVs | New: same GM look as the Silverado, being tried by a tester. |

Two small apps work together:

| App | Runs on | Where to get it |
|---|---|---|
| **AutoBridge** (package `dev.autobridge.car`) | the truck | Google Play test (ask to join, below) |
| **AutoBridge Phone** (package `dev.autobridge.phone`) | your Android phone | [Releases](https://github.com/vlad8110/AutoBridge/releases/latest/download/AutoBridge-Phone.apk) (always the newest) |

The phone app is a tiny relay. GM's hotspot blocks the phone from connecting to the truck, so
Android Auto talks to the relay on its own phone, and the truck connects out to the relay.

## What you get

- **Wireless Android Auto** full screen, connecting in about a second after the truck starts.
- **Sharp picture:** 1440p (H.265) on big screens, dropping to 1080p by itself if needed.
- **Fits your truck:** on the Sierra, a black truck bar under Android Auto (gear, range, power and
  regen, trip efficiency or the charge door, battery). On the Silverado and Cadillac, GM's own bar
  stays at the bottom and Android Auto gets the rest.
- **Truck integration:** turn-by-turn in GM's instrument cluster, now playing on the truck's Media
  card, steering-wheel media keys, the truck's GPS for Maps, EV plug types for charger search, and
  the voice button for Google Assistant.
- **One music at a time:** when the truck's radio or its own music takes the speakers, Android
  Auto goes quiet and the phone's song pauses. A chime only quiets it for a moment.
- **Equalizer:** 10 bands for Android Auto's music, with presets and three Custom slots. The Sierra
  version adds level lights, a bass crossover, mono bass and even volume.
- **Driver map (Sierra):** Android Auto's map on the driver display, beside GM's speed, with a card
  showing the time, battery, now playing or a caller, the weather and this trip's mi/kWh.
- **Start screen** that shows each step of the connection (Bluetooth, Wi-Fi, phone app, Android
  Auto), says what went wrong if a step fails, and offers Retry and Send log.
- **What's New** once after each update, in Park.
- **Logs and screenshots** sent to your phone with one tap, encrypted with your pairing code.
- Starts with the truck and reports the truck's real driving state, so Android Auto's driving
  restrictions stay on.

![The Sierra's equalizer: Rainbow lights, a 60 Hz crossover and mono bass](docs/screenshots/sierra-equalizer.png)

## What you need

- A GM EV with Android Automotive OS and Google Play (tested on Android 14).
- An Android phone with Android Auto (tested: Galaxy Z Fold8).
- The truck's **Wi-Fi hotspot turned on**. It doesn't need a data plan: the phone uses its own data.

## Install

1. **Truck app:** AutoBridge is in a Google Play test. [Open an issue](https://github.com/vlad8110/AutoBridge/issues/new/choose)
   asking to join, with the Google account your truck uses (keep the email out of the issue if you
   prefer; the maintainer will reach out). Once you're added, open the join link, then install
   AutoBridge from Google Play on the truck, or from play.google.com in a browser with
   **Install on more devices** and your truck.
2. **Phone app:** on the phone, download
   [AutoBridge-Phone.apk](https://github.com/vlad8110/AutoBridge/releases/latest/download/AutoBridge-Phone.apk)
   and open it. Android asks once to allow installs from your browser.
3. Keep both up to date. Settings on the truck shows both versions and says **right pair ✓**, or
   which phone app version to get. The [CHANGELOG](CHANGELOG.md) lists every update.

## First-time setup (once per truck)

1. **Turn on the truck's hotspot** and join it from your phone with its password.
2. **Open AutoBridge Phone.** Allow Location (Android shows the Wi-Fi name only with it) and
   Notifications. It starts by itself after the phone reboots.
3. **Open AutoBridge on the truck.** Allow Nearby devices, Microphone, Location and the car data
   permissions (speed, energy, mileage, tires, steering).
4. **Pair the phone with the truck over Bluetooth.** In the truck's Bluetooth settings for the
   phone, keep **Calls on** and turn **Media audio off**, or the truck's own Bluetooth player takes
   the speakers and Android Auto's music goes silent.

   > ⚠️ **Turn Media audio off. This is the usual reason for "my music keeps pausing" or "no sound".**
   > With Media audio on, the truck's Bluetooth player and AutoBridge both try to play, and they keep
   > taking the speakers from each other.
5. **Type the truck's pairing code into the phone.** It's in the truck's Settings, shown as dots;
   press and hold it in Park to see it (16 letters, like `K7QM-3XRP-9TWD-H4NC`). In AutoBridge Phone
   tap **Pairing code** and type it; the button gets a ✓. From then on the phone and truck only trust
   each other, not every device on the hotspot.
6. **Give the truck its hotspot details**, either way:
   - *Automatic:* in AutoBridge Phone tap **Hotspot password** and type it. The truck picks up the
     name, BSSID and password by itself within about 10 seconds.
   - *By hand:* in the truck's Settings tap **Edit** under Truck hotspot. AutoBridge Phone shows the
     name and BSSID to copy (tap **Refresh** if it's empty).
7. That's it. With AutoBridge open, the phone's Android Auto connects by itself, now and every time
   you get in.

## Everyday use

### Opening Settings

- **The gear** floating over Android Auto: tap it to open Settings; drag it anywhere, and it stays
  there.
- **While driving** the gear turns into an equalizer icon. Full EQ editing unlocks at a complete
  stop and stays unlocked through 35 mph. Above 35 mph, or with unknown speed, only presets and
  saved Custom loads remain available until the next stop. Other Settings still require Park.
- On the **start screen** (before Android Auto connects): the Settings button at the top.
- On the **Sierra truck bar**: tap the trip gauge, or the charge door while it shows.

Tap **Android Auto** (or use the back gesture) to go back.

### Settings on the Sierra

- **Equalizer** and **Android Auto** at the top left.
- **Truck hotspot:** **Test** checks the saved details against the phone's, **Edit** changes them,
  **Forget** clears them. **Force close** stops AutoBridge and Android Auto immediately, without confirmation, until you open it again. Saved pairings and hotspot details are kept.
- **Truck app / Phone app** versions, with **right pair ✓** or what to update.
- **Pairing code** (tap in Park to show it for 3 minutes) and **New code**, which locks out a lost or sold phone
  (type the new code into AutoBridge Phone afterwards).
- **Battery card:** charge level and limit, range and energy; while charging, the power, time to
  the limit and the current limit.
- **Display:** **Truck bar**, **Status bar**, **HD picture** and **Driver map** switches (a red bar
  means on). Android Auto measures the screen only when it connects, so after a change AutoBridge
  restarts it by itself when you go back.
- **Android Auto size:** **−**, **Auto** and **+** make Android Auto's text and icons smaller or bigger;
  each combination of bars remembers its own size.
- **Android Auto icons:** **Clock**, **Signal**, **Battery**; lit means Android Auto shows it.
- **Voice:** **Change** picks the truck's assistant (below). **Send log:** **Send** saves a log on
  the phone and says how it went.

### Settings on the Silverado and Cadillac

The same settings in GM's look, all on one screen with nothing to scroll:

![Android Auto across the Silverado EV's wide screen](docs/screenshots/silverado-android-auto.png)

- Left: the car's name (SILVERADO EV or VISTIQ), the phone, **Truck hotspot** (**Check Wi-Fi**,
  **Edit**, **Forget**), the **pairing code** (tap to show) and **New code**, and both app versions.
- Right: **Android Auto**, **Equalizer**, **Voice**, **Send Log**, **Force Close**; under Screen:
  **Status Bar**, **HD Picture**, **Clock**, **Signal**, **Battery** (a blue dash means on); and
  **Android Auto Size** with **Smaller** and **Bigger** (tap the number for Auto).
- There's no truck bar and no battery card here: GM's own bar stays at the bottom of the screen.

### Equalizer

- Changes Android Auto's music only. For the cleanest sound, keep the truck's own Bass, Mid and
  Treble centered.
- **Presets:** Flat, Bass, Rock, Pop, Hip-hop, Podcast. **Custom 1-3:** shape the bands, then press
  and hold a Custom slot about a second to save it there.
- Drag a band up or down (±12 dB, in Park). The level never clips: boosts lower the overall level
  just enough.
- Sierra extras along the top: the light colours (Classic, Rainbow, Red, Ice), **EQ On**, the pencil
  (hides the faders), **Android Auto**, the **crossover** (each tap cuts the bass below 40-120 Hz,
  hold to turn it off), **Mono bass**, **Even volume** (evens out loud and quiet songs).

### Driver map (Sierra)

![The driver map card beside Android Auto's map on the driver display](docs/screenshots/sierra-driver-map.png)

1. Settings, Display: turn on **Driver map** and tap **Got it**.
2. Once, while parked, hold the **End Call** button about 30 seconds to restart the truck's screen.
3. Android Auto's map now shows on the driver display, right of GM's speed. The card at its top
   left shows the time and battery, the song playing (or the caller on a phone call, or the next
   days' weather before anything plays), and on a route this trip's miles and the battery you'll
   arrive with.
4. If you switch GM's driver display pages, tap the **range gauge** on the truck bar to bring the map
   back.

### More

- **Weather card (Sierra):** hold the **P** on the truck bar while in Park.
- **Voice button:** a long press usually reaches the phone's assistant over Bluetooth. For a short
  press, pick *AutoBridge* as the truck's assistant (Settings, Voice). That replaces the truck's own
  Google Assistant while it's selected.
- **Logs:** tap **Send log** in AutoBridge Phone while connected, or in the truck's Settings. A log
  is also sent by itself when Android Auto drops with an error, and at the end of each drive (kept
  for the next connection if the phone already left). Logs keep your hotspot name, never its
  password, and travel encrypted with the pairing code.
- **Screenshots:** tap **Screenshot** in AutoBridge Phone. The first one each run asks on the truck
  to allow screen capture (tap Start) so it can include GM's bars; with the driver map on, a second
  picture of the driver display is saved too.
- Logs and screenshots land in **Download/AutoBridge** on the phone; tap **Change** to pick another
  folder.

## Troubleshooting

| What you see | What to do |
|---|---|
| Start screen says **Truck hotspot not set** | Do step 6 of the setup (Hotspot password on the phone, or Edit on the truck). |
| Stuck on **Finding your phone over Bluetooth** | Check the phone is paired with the truck, Bluetooth is on, and Wireless Android Auto is on in the phone's Android Auto settings. |
| Stuck on the Phone app step | Open AutoBridge Phone once and check the phone joined the truck's hotspot. |
| Settings says the phone app needs updating | Install the newest [AutoBridge-Phone.apk](https://github.com/vlad8110/AutoBridge/releases/latest/download/AutoBridge-Phone.apk). |
| Phone's Wi-Fi dropped | Leave Bluetooth on. Once the Wi-Fi is back, AutoBridge notices within about 5 seconds and asks the phone to rejoin. |
| Music keeps pausing, or plays but no sound | Truck Bluetooth settings for the phone: **Media audio off**. This is the most common cause. |
| Driver map doesn't appear | Hold End Call about 30 seconds while parked, once after turning it on. Then tap the range gauge. |
| Black picture with HD picture on | It drops to 1080p by itself next time; or turn HD picture off. |
| Anything else | Tap Send log, then [open an issue](https://github.com/vlad8110/AutoBridge/issues/new/choose) and attach the log. |

## How it works

```
Phone (Android Auto)                           Truck (AutoBridge)
  1. Bluetooth RFCOMM  ◄────────────────────►  "join Wi-Fi <ssid>/<password>/<bssid>; Android Auto at 127.0.0.1:5280"
  2. joins the truck's hotspot
  3. Android Auto → AutoBridge Phone (127.0.0.1:5280)
                         ◄── truck finds the relay on the hotspot and connects out (:5300)
  4. Android Auto session (aasdk: TLS, H.265/H.264 video, audio, touch, mic, sensors,
     now playing, turn-by-turn)
```

| Port on the phone | Used for |
|---|---|
| 5280 (loopback) | Android Auto → relay |
| 5300 | truck → relay (the Android Auto session; both sides first prove they know the pairing code) |
| 5301 / 5302 | log and screenshot files (encrypted with the pairing code) / "send log" requests |
| 5303 | the truck asking for the hotspot details (the answer is signed with the pairing code) |

| Code | What it does |
|---|---|
| `app/.../BridgeService.kt` | Service: Bluetooth, finding the phone, the session, truck data, logs |
| `app/.../Wireless.kt`, `shared/.../Pairing.kt` | Bluetooth handshake, Wi-Fi details, pairing code checks |
| `app/src/main/cpp/bridge.cpp` | The Android Auto session on [aasdk](https://github.com/opencardev/aasdk) |
| `app/.../Media.kt`, `Display.kt`, `Equalizer.kt` | Video, audio and speaker focus, sizing, the equalizer |
| `app/.../StartScreen.kt`, `SettingsPanel.kt`, `EqPanel.kt`, `TruckBar.kt` | The screens (Sierra look) |
| `app/.../Gm.kt` | GM's look for the Silverado and Cadillac |
| `app/.../DriverMap*.kt`, `DriverCard.kt`, `ClusterNav*.kt` | Driver display map and card, cluster turn-by-turn |
| `phone/` | The relay, log saving, and the phone app's screen |

## Build it yourself

Needs JDK 17, the Android SDK with NDK 28.2 and CMake 3.22.1. The first build compiles OpenSSL,
protobuf and Boost for Android (about 10 minutes).

```bash
git clone --recurse-submodules https://github.com/vlad8110/AutoBridge.git
cd AutoBridge
native/build-deps.sh
./gradlew :app:assembleDebug :phone:assembleDebug -PreleaseDate=$(date +%F)
```

- Truck app: `app/build/outputs/apk/debug/app-debug.apk`. Most cars only install apps from Google
  Play, so you'll usually publish your build to your own Play Console internal-testing track.
- Phone app: `phone/build/outputs/apk/debug/phone-debug.apk`; install it on the phone directly.

Signed release builds read the key from environment variables, so no secret lives in the repo:

```bash
AB_KEYSTORE=/path/upload.jks AB_KEYSTORE_PASSWORD=... \
  ./gradlew :app:bundleRelease :phone:assembleRelease -PversionCode=85 -PversionName=0.8.35 -PreleaseDate=$(date +%F)
```

`-PreleaseDate` sets the date Settings shows beside each version; without it, Gradle's cached build
setup can keep an older day.

Tests: `./gradlew :app:testDebugUnitTest :phone:testDebugUnitTest`. Every push and pull request runs
them on GitHub, plus a full build (see [Contributing](CONTRIBUTING.md)).

## Safety and limits

- Android Auto's own driving restrictions stay on: AutoBridge reports the truck's real driving
  state. Don't change that.
- GM can change what third-party apps may do in a software update; features may stop working.
- Not included: wired (USB) Android Auto and CarPlay.

## License

GPL-3.0, because it uses [aasdk](https://github.com/opencardev/aasdk) (GPL-3.0). Android Auto is a
trademark of Google LLC; GMC, Sierra, Chevrolet, Silverado, Cadillac and Vistiq are trademarks of
General Motors. This project is not affiliated with or endorsed by Google or General Motors. Use it
at your own risk.

The truck app uses the [Montserrat](https://github.com/JulietaUla/Montserrat) font, copyright 2011
The Montserrat Project Authors, under the [SIL Open Font License 1.1](https://openfontlicense.org).

### Revoke a lost or sold phone

open AutoBridge Settings in **Park** and tap **New code** beside the pairing code. Confirm only when you want to replace this truck’s code: the current Android Auto connection ends and every phone for this truck needs the replacement entered in AutoBridge Phone. Tap the pairing code in Park to show it for three minutes.

Cancel, leaving Park, or leaving the app keeps the existing code. Updating or opening Settings never replaces it. Saved hotspot details and pairings for other trucks stay intact. Until you choose New code, older 12-character codes keep working.
