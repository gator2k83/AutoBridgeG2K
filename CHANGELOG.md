# Changelog

What changed in each AutoBridge version since the project went public (November 23, 2026).
The truck app comes from the Play Store test. The phone app is on the [Releases](https://github.com/vlad8110/AutoBridge/releases) page; this link always downloads the newest one: https://github.com/vlad8110/AutoBridge/releases/latest/download/AutoBridge-Phone.apk

## 0.8.56-dev (December 1, 2026, Dev AutoBridge only, truck and phone apps)
Needs Dev AutoBridge Phone 0.8.56-dev (What's new says so first).
- Settings shows "Truck app" and "Phone app", each with its version and release date, and whether they're the right pair (or which phone app to install).
- The phone app tells the truck its version in its hotspot-details answer; older trucks ignore the extra line.

## 0.8.55-dev (December 1, 2026, Dev AutoBridge only, truck app only)
- What's new shows whenever the truck is parked after an update, over Android Auto too (it waited for the start screen, which Android Auto covers, so 0.8.54-dev's never showed).
- It always lists the last two updates, newest first, after the phone-update notice when one is needed.

## 0.8.54-dev (December 1, 2026, Dev AutoBridge only, truck and phone apps)
Needs Dev AutoBridge Phone 0.8.54-dev (What's new says so first).
- Settings only while parked on every truck (the look no longer decides); the EQ's Custom can't be saved while driving.
- Dulled lamps: off shows no bar at all. Settings messages pop up; Driver map's step stays in a box until Got it.
- The Forget and Wi-Fi boxes and the start screen's Retry and Send log get the dulled Sierra look.
- One log and one screenshot at a time; the Wi-Fi check stops after 5 s in all.
- Until the pairing code is typed, Test no longer changes saved hotspot details.
- TalkBack: the bar's door, trip and range say what a tap does.
- Weather keeps refreshing (thread-safe flags); map tiles aren't kept after the card closes; the driver card shows dashes before the first forecast.
- Phone: one sound player for saved files instead of one per file.
- Build: Google's repository serves only Google's groups.

## 0.8.53-dev (December 1, 2026, Dev AutoBridge only, truck and phone apps)
- What's new screen from AutoBridge 0.8.25: once after each update, in Park, on the start screen, in the dulled Sierra look.
- Nightly-audit fixes from AutoBridge: the Wi-Fi check reads at most 1 KB, the driver card stops searching for an app the truck doesn't have, the song wave redraws 30 times a second.
- Review fixes:
  - The vehicle is decided in one place (start screen size by screen shape, the Sierra picture only on a Sierra, the make as a fallback name, one model-name table).
  - The chosen EQ preset's first light is a steady grey, visible with the EQ off.
  - The driver card reads the song inside the app instead of asking the system each second.
  - A refused music focus is asked for again.
  - Logs and screenshots go only encrypted: type the pairing code into the phone first.
  - What's new never shows over Settings or Weather, or as a flash on connect.
  - The floating gear can't be dragged while driving.
  - Bigger words on the truck bar (the trip's kWh-used line is gone).
  - TalkBack reads the start screen's problem.

## 0.8.52-dev (December 1, 2026, Dev AutoBridge only, truck app only)
- Sierra Settings: red lamps are dulled and 40% of the button's width, like the EQ top row; every button and card outline is dulled.
- Sierra EQ: the presets and top-row buttons get the dulled outline too.

## 0.8.51-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Sierra EQ: presets and Custom 1–3 have no red strip at the bottom; their top lights show which is chosen.
- The top row's red lamps are dulled (half bright, no glow) and 40% of the button's width.
- Crossover: press and hold turns it straight off.

## 0.8.50-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Sierra EQ: the outlines of Custom 1–3 and of the equalizer's frame are dulled, as if under black film, like the top lights.

## 0.8.49-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Sierra EQ: the chosen preset or Custom shows a row of 6 dulled lights on top that fill left to right like the 500 Hz column, in the visualizer's colours; no red lamp on presets and Custom any more. Android Auto has no top lights; its red lamp is on while it's connected.
- Saving a Custom: hold it 1.2 s while its top lights fill left to right; when saved they blink. Letting go early saves nothing.

## 0.8.48-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Driver display: while charging, music that plays takes the card; paused or no song shows the charging.
- Sierra EQ: Android Auto moved first in the top row (nearest the driver), Colours took its old spot; Custom 1–3 moved before the presets. Android Auto (while connected) and the chosen preset or Custom get a small light on top, in the visualizer's colour, pulsing with the 500 Hz column.

## 0.8.47-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Trip efficiency: the driver display's mi/kWh now counts the battery's drop (regen gives some back) instead of adding up power over time, which missed about 30% on the Sierra. It now matches the truck's own Current Trip.
- Driver display (Sierra): the weather shows Now and the next 4 hours instead of 5 days, with the chance of rain. The card's background softly shows the current sky (sun, clouds, rain, snow or a starry night). A moon replaces the sun at night. The Silverado keeps the 5 days.
- EQ: music is louder again. The automatic volume cut that stops boosts from clipping now takes half the boost, and leaves out the bass the crossover already cuts.
- EQ (Sierra): new "Even volume" button, off by default. It slowly evens out loud and quiet songs (at most 10 dB down, 6 dB up, 1 dB a second) and never boosts silence. Works with the EQ on or off; set it while parked.

## 0.8.46-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Sierra EQ while driving: Custom 1–3 work again, to load a saved curve; saving one (press and hold) still waits until you park.

## 0.8.45-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Sierra EQ while driving: the floating gear turns into the EQ icon, and a tap opens just the equalizer (so does the bar's door). Only the presets and the Android Auto button work; the pencil, EQ on/off, colours, crossover, mono bass, Custom 1–3 and the settings gear are dimmed until you park. Closing it goes straight back to Android Auto. An EQ already open when you drive off stays open, presets only.

## 0.8.44-dev (November 30, 2026, Dev AutoBridge only)
- Settings (Sierra): only while parked. While driving, the settings dot, the bar's door and holding the dot for the EQ say "Park the truck to open settings"; driving off closes the page. A display change made before driving off no longer restarts Android Auto mid-drive: it applies the next time you close Settings while parked, or at the next connection.
- Music after FM or another source: when the car gives the speakers back, AutoBridge asks for them again as soon as the phone plays, so the volume knob and ducking follow AutoBridge again.
- Driver display (Sierra): paused or stopped music hands the space back to the weather; a call still shows the call, and the song comes back when it plays. The song's wave line only rolls while parked.
- Truck bar: the gear letter shows small under the speed while moving. Holding P only opens the weather if the truck is still in Park when the ring fills.
- Weather: says "No location yet" or "No internet" instead of waiting forever; a forecast kept from yesterday no longer calls yesterday "Today"; one over an hour old shows this hour's forecast and "Updated" with its time. Dimmed white on the weather card too, and its map is freed when it closes.
- Ready for other cars: the car's make is saved the first time it's shared, so every screen agrees on which truck this is; a wide screen only decides before that. Another wide car no longer gets the Silverado look, and other cars show their own model name in Settings. The truck bar (and hold P) shows only on a tall screen like the Sierra's. The start screen buttons, weather card and bar fit other screen shapes; the Sierra looks the same.
- The low-battery colour on the Settings page matches the bar's red.
- Logs no longer include the route's destination or road names.
- Pairing: new codes are 16 letters (older trucks keep their 12-letter code; both work). The phone relay takes only a few connections at a time on each port.
- Build: the native downloads (Boost, OpenSSL, protoc) are checked against pinned SHA-256 hashes.

## 0.8.43-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Weather card map: no more blinking black squares. The map shows about 60 pieces but kept only 40, so pieces pushed each other out and reloaded.

## 0.8.42-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Weather card map: OpenStreetMap's own street map, darkened in the app (CARTO's dark map now needs an API key and showed "API KEY REQUIRED" over the map). Sharper too: zoom 8 streets under the zoom 7 radar.
- Weather uses the truck's location rounded to about 1 km instead of 10 km, so the right town shows (Port St. Lucie, not Fort Pierce) and the pin and forecast are local.
- The rain and snow chips say "0 in/h" instead of "0/h".

## 0.8.41-dev (November 30, 2026, Dev AutoBridge only, truck app only)
- Weather card (Sierra): in Park, press and hold the P on the truck bar; a white ring fills around it, then the weather covers the whole screen. Close button, or shift out of Park, to go back.
- Seven days along the top: tap one to see its big temperature, wind, humidity, visibility, pressure, UV and dew point, an hourly chart with rain or snow, and the hours. Today starts from now.
- National Weather Service warnings in an amber strip (US only). °C/°F switch.
- A dark street map (CARTO, OpenStreetMap) with RainViewer's latest rain radar and the truck's rough spot. Today: the next hour's rain or snow every 15 minutes; other days: morning to evening.

## 0.8.40-dev (November 29, 2026, Dev AutoBridge only, truck app only)
- Equalizer (Sierra): a Crossover button next to Mono bass, left of the gear. Each tap cuts the bass below 40, 50, 60, 80, 100 or 120 Hz, then off; its red lamp is on while it cuts, the number is in the middle and a small white light on top shows which step. Off shows the crossover sign. A dashed red line marks the point on the bands.
- Equalizer (Sierra): Mono bass makes the bass below 150 Hz the same on left and right; above that stays stereo. Turning either on also turns the EQ on.
- Equalizer (Sierra): the colours button now matches: the colour's name in the middle and four small white lights on top.
- Equalizer (Sierra): peak lines fall in about 3 s after the music stops (they hung for ~20 s), fall at the same speed at any frame rate, start fresh when the page opens, and the colours button does nothing while driving.
- White text and icons are dimmer (they glowed on the truck's screen). Silverado unchanged.

## 0.8.39-dev (November 29, 2026, Dev AutoBridge only, truck app only)
- Equalizer (Sierra): each column has a thin peak line that jumps to its loudest point, holds 1.5 s, then drifts down. A new button next to EQ on picks the lights' colours: Classic (green, yellow, red), Rainbow (each band its own colour, bass red to treble violet), Red or Ice; it's remembered. Silverado unchanged.

## 0.8.38-dev (November 29, 2026, Dev AutoBridge only, truck app only)
- Driver map: the log now shows, every 10 s, how many frames of the driver map arrive and are shown, and when the screen gets or loses its picture, to find why the map comes back black after a tap on the range.

## 0.8.37-dev (November 29, 2026, Dev AutoBridge only, truck app only)
- Driver map back the old way (its own screen with the now-playing card): GM never handed its map page to AutoBridge (0.8.35-dev), and the steering-wheel buttons never reach AutoBridge (0.8.36-dev), so both are undone. GM's turn arrows go off again while the driver map is on (once, while parked: hold End Call about 30 s to restart the truck's screen).
- Tap the range gauge on the truck bar to bring the driver map back after switching GM's driver display pages.

## 0.8.36-dev (November 29, 2026, Dev AutoBridge only, truck app only)
- Steering wheel (Sierra): press and hold the music (play/pause) button to switch from Android Auto to the Equalizer, and again to go back. A short press still plays or pauses. Every media button press is now logged, so a sent log shows what each button sends.

## 0.8.35-dev (November 29, 2026, Dev AutoBridge only, truck app only)
- Driver map (experiment): Android Auto's map now draws into GM's own map page on the driver display (through the Templates Host), so GM brings it back whenever you switch back to that page. Before, GM put its other pages over AutoBridge's own screen and never brought it back. The now-playing card isn't on the driver display in this version. Once after updating, while parked: hold End Call about 30 s to restart the truck's screen.

## 0.8.34-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Truck bar (Sierra): range now sits in a gauge like the gear ring: the ring fills to the battery's charge with a white needle, the range in the middle and the battery's kWh (left / full) under it.
- Truck bar: a trip gauge in the charge door's place, parked or driving: mi/kWh on a 0-4 ring with a needle, kWh used, and the trip's miles under it. Starts at 0 on a new trip. The charge door comes back only while it's open or the truck charges (tap either for settings, as before).
- Truck bar: the power meter's zero (where regen turns into power) is always marked with a taller white bar.

## 0.8.33-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map card: trip efficiency shows in mi/kWh with one decimal, like GM's Current Trip (it was kWh/mi).

## 0.8.32-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Truck bar: while driving, the power meter is a row of bars lit from zero: red to the right for power, green to the left for regen.
- Driver map card: a new trip starts only when the truck leaves Park after more than 10 minutes in it, and the trip is saved, so AutoBridge restarting mid-drive keeps it (a phone reconnecting no longer matters).
- Driver map card: this trip's average kWh/mi on its own line above the trip.
- Driver map card: on a phone call, the caller's name (and photo when the phone sends one) and how long you've been talking take the music's place; "Incoming call" while it rings.
- Driver map card: before anything has played, the next 5 days' weather (from Open-Meteo, using the truck's location rounded to about 10 km; AutoBridge's first use of the internet).
- Equalizer (Sierra): 3 red lights at the top of each column instead of 2 (10 green, 5 yellow, 3 red), and the truck bar stays showing under it.
- Brought over from AutoBridge 0.8.16-0.8.19 and the 0.8.20 fixes:
  - Silverado EV: Settings and the Equalizer in GM's Chevrolet look, sized for its wide, short screen; Settings says SILVERADO EV; the truck bar is always off (GM's own bar is at the bottom). The Driver map tile stays on the Sierra page only, since its layout was measured on a Sierra.
  - Settings' left side scrolls on shorter screens; pop-ups such as the hotspot Edit box fit wide screens.
  - The pairing code shows as dots (hold, in Park, to show it).
  - Start screen draws less often (15 a second while only the lamp pulses, nothing under Settings or the Equalizer).

## 0.8.31-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Screenshots: while the driver map is up, a second picture of the driver display (map and card) is saved on the phone next to the usual one, named ...-driver.png. GM's own gauges aren't in it: GM draws them over AutoBridge, and apps can't capture them.

## 0.8.30-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map card: trip miles show even when the truck doesn't share its odometer (the distance is added up from the speed instead). The odometer still wins when it's there.

## 0.8.29-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map card: the song's progress bar reaches closer to the card's edge, level with GM's speed block. A new line along the bottom: this trip's miles (from the truck's odometer; a new trip starts when the phone connects after 10+ minutes away) and, on a route, the battery % you'll arrive with (from the route distance and the truck's own range).
- Truck bar: GM's font (it was the system font); GM's meter layout (the line low, end ticks and the marker standing on it); GM's regen battery (turned round, bolt sticking out past it); every colour a shade darker; range rounded down like GM's own display (it was rounded to the nearest mile, so it could read 1 more).

## 0.8.28-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map card: a long song name stays on one line and ends in "…", so the artist and progress bar no longer move down.

## 0.8.27-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map card: flat black all the way up (no corner or edge design), and 10 px narrower so its right edge lines up with GM's speed block.
- Driver map card: the song's progress is a squiggle like Google's music player: the played part a wave that rolls while playing (flat while paused), a small upright thumb, then a straight line for what's left. The charging bar stays straight.

## 0.8.26-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Truck bar: every red (power meter and number, power icon, parking-brake brackets, low battery) is now the same red as the lit buttons, not the old pinkish red.

## 0.8.25-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Truck bar: no outline around the bar or the gear ring (the truck's black screen frames it). Out of Park the speed shows inside the gear ring in place of the letter (the ring still lights the gear), replacing the separate speed box; no word under the ring.
- Driver map card: now playing 10 px lower; the battery icon and % 10% smaller.

## 0.8.24-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map card: the playing app's icon sits right before the song's name, leaving the bottom of the card free.
- Truck bar: the driving meter now looks like GM's on the driver display. GM's battery icon on the left (its bolt turns green while regen fills the battery), GM's red bolt-minus on the right, a thin line with end ticks and a double-bar marker, and no "Regen / 0 / Power" words. Zero sits a quarter of the way in, so regen (up to 150 kW) has the short side and power (up to 400 kW) the long one, both straight-line, so 200 kW reads halfway along the power side. Charging still shows the battery bar and limit.

## 0.8.23-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map card: no arrival line (Android Auto shows its own under the map now); now playing sits a little lower, clear of GM's N; the app playing shows as its icon, taken from the truck's own copy of that app (its name when the truck doesn't have it); the battery uses GM's own glyph (minus and plus inside, nub on the left) next to the %.

## 0.8.22-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map comes back after switching GM's driver display pages: the map keeps decoding while hidden and continues as soon as it's shown again, instead of staying black until a force close.
- Driver map: Android Auto keeps your car and the speed limit above GM's bottom strip (PARK, odometer, PRND), which covers the bottom of the map.
- Driver map card: ends exactly where GM's speed block starts, so nothing hides under it. Battery with an icon on the top left, the time on the top right, now playing higher up, the arrival time and app name above GM's block, and bigger text throughout.

## 0.8.21-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map card, all in GM's own font:
  - Lined up with GM's speed block: same right edge, and it meets the block's top with no gap.
  - GM's corner: the top-right is cut at an angle with a thin light edge that fades out, like GM's own panel.
  - Top line: the time on the left, the truck's battery % on the right.
  - Now playing with a thin bar showing how far into the song; while charging, the charging power and time to the limit instead.
  - On a route: "Arrive 6:12 PM · 4.2 mi".
  - The app playing (Spotify, NPR One…) along the bottom edge, from what Android Auto reports.

## 0.8.20-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map: the map now starts at the right edge of GM's speed block instead of running under it, and the now-playing card fills the whole top of the left column above that block.

## 0.8.19-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map: the now-playing card's words fit (smaller text, artist on one line, a slightly smaller cover), and it leaves a gap above GM's speed block.

## 0.8.18-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map: a now-playing card in the top left of the driver display, above GM's speed limit and speed: cover art, song and artist, dimmed while paused, hidden until something plays.

## 0.8.17-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- Driver map: Android Auto now keeps your car, the route, the turn card and the speed limit in the part of the driver display GM leaves clear, instead of under GM's speed and range block on the left or the seatbelt icons on the right. The map itself still fills the whole display.

## 0.8.16-dev (November 28, 2026, Dev AutoBridge only, truck app only)
- New **Driver map** tile in Settings, Display (off by default): shows Android Auto's map on the driver display, as a second picture the phone sends just for it. It replaces GM's turn arrows there, since GM gives that display to one or the other. After turning it on, restart the truck's screen once while parked (hold End Call about 30 s). Every display the truck reports is written to the log, so a log shows what was found if the map doesn't appear.

## 0.8.15 (November 27, 2026, truck app only)
- Equalizer: the level lights are softer while the EQ is on (the brightness they used to have when it was off), and dimmer still when it's off.

## 0.8.14 (November 27, 2026, truck app only)
- New start screen while Android Auto comes up, in the truck's style: your phone and the truck on a dotted line that turns red as the connection builds, and one step card that rolls from Bluetooth to Wi-Fi, Phone app, Android Auto, then Android Auto's badge, which turns blue (and the truck's lights come on) when the picture arrives. The latest status lines roll underneath with their timings. If a step fails, its card turns red and a panel says what went wrong, with Retry and Send log. Replaces the Linux-style text.
- Equalizer: while driving, the greyed-out pencil button no longer reacts at all when pressed (no press bounce, no sound).

## 0.8.13 (November 27, 2026, truck app only)
- Equalizer faders redesigned ("Ribbed"): about 15% smaller, truly black caps with fine vertical ribs that catch the light only at their tops, and a short dull red slit in the middle instead of the bright lamp.

## 0.8.12 (November 27, 2026, truck app only)
- Equalizer faders: the caps are true black, and the red lamp is dimmer, like smoked glass with a small glow in the middle (closer to the chosen design).

## 0.8.11 (November 27, 2026, truck app only)
- Equalizer: each band's knob is now a slim black fader cap with a smoked-red lamp, and the line joining the bands is gone. The Equalizer icon (settings page and the equalizer's top row) has matching fader caps. Everything works as before: drag, presets, Custom 1-3, the pencil, hidden while driving.

## 0.8.10 (November 27, 2026, truck app only)
- Truck app: hiding Android Auto's Signal or Battery icon no longer breaks Android Auto's layout (in 0.8.9 the picture shifted left and the app dock disappeared). Back to the 0.8.8 way: the clock hides; on some phones, like the Galaxy Z Fold8, the signal and battery icons stay.

## 0.8.9 (November 27, 2026)
- Equalizer: while driving, the drag knobs, the curve and the dB numbers hide, leaving the lights. A new pencil button (between the EQ switch and Android Auto) hides them in Park too; tap it again to bring them back. The EQ switch and the Android Auto button on that page are now icons, like the settings page.
- Android Auto icons: hiding the phone's signal and battery now also uses the newer way Android Auto asks for it (the head unit lists the icons it draws itself), since newer Android Auto versions ignore the old switch. The clock already worked.
- Two phones on the hotspot: only the phone whose Android Auto the truck started over Bluetooth answers the truck, so the truck no longer connects to a passenger's phone that also runs AutoBridge Phone. Update both apps.

## 0.8.8 (November 27, 2026)
- **Update both apps.** New pairing code: the truck shows a 12-letter code in Settings (under Sound). Type it once into AutoBridge Phone (Pairing code). From then on the phone and truck recognize each other by the code, not the hotspot password that everyone on the hotspot knows, so another device on the hotspot can't pose as either one. Until the code is typed, the hotspot password works as before.
- With the code typed in: logs and screenshots travel encrypted over the hotspot, and Settings > Test only trusts hotspot details from your phone.
- Phone app: a connection to the Android Auto port that waits more than a minute for the truck is dropped, so a stray app can't sit waiting there.
- Only the truck's own apps (media card, source switcher) can control AutoBridge's music.
- Full-screen screenshots: the screen capture ends 10 minutes after the last screenshot, so Android's "screen is being shared" icon doesn't stay up all drive. The next screenshot in Park asks again.
- Settings: Test, Edit, Forget and Force close are as tall as the other buttons, easier to hit. The Voice line reads "Truck assistant" or "Google, through the phone" instead of being cut off. The truck picture is a little smaller and the repeated Android Auto status line is gone, so the card's bottom lines show in full.
- The charge-port glow in the truck bar breathes at 8 frames a second instead of 16, half the work over a long charge.
- From last night's audit: the mic and GPS no longer risk stopping after a screenshot session ends; the equalizer redraws 4 times a second instead of 30 while no music plays; the settings page doesn't animate under the open equalizer; the start-after-reboot part listens only to Android; and the screen-capture question never pops up while driving.
- On a GMC, AutoBridge now uses the truck's own font (GM's GMSUIGMCGlobal, read from the truck; Montserrat elsewhere). The log says which font files it used.
- Screenshots can take the whole truck screen, status bar and climate bar included: the first screenshot asks on the truck to allow screen capture (tap Start, once per run). Tap Cancel, or a truck that doesn't allow it, and screenshots stay AutoBridge-only as before.
- Equalizer Custom 1-3: an empty slot is Flat, and tapping it no longer copies the current curve into it (that's how one save could look like it landed in all three). Saving is press and hold only, and now says so: a buzz, a short chime and the slot's light blinking.
- Phone app: when the truck's log or screenshot is saved, you hear a chime (log) or a camera shutter (screenshot) and feel a double buzz, instead of an "Asked the truck" message. A message only shows if the truck isn't connected.
- Phone app: the Refresh button no longer gets cut off against the hotspot box under it.
- Press and hold the floating gear to go straight to the equalizer (a tap still opens settings, a drag still moves it).
- Truck bar: the speed shows only out of Park, and the charge port only while it's open, plugged in or charging. When they're hidden, the regen/power meter stretches into their space. (Tapping the port, the hidden shortcut to settings, works whenever it shows; the floating gear always does.)
- The settings gear over Android Auto: no more dark circle behind it, and the owner's gear: a thin light-grey outline with eight tapered teeth and a large round centre (with a soft shadow so it still shows over a light map). It starts lower, in the middle of Android Auto's bottom bar.

## 0.8.7 (November 26, 2026)
- The settings gear over Android Auto now starts in the empty part of Android Auto's bottom bar (between the mic and the app icons) instead of over Android Auto's own buttons in the top-right corner. Drag it anywhere; it stays there.
- Android Auto size: the layout named under the size now matches what the truck shows ("Map on top, two cards" where it used to say "Map and one card").
- Android Auto now sees the truck as a GMC Sierra EV Denali (GM reports only its code, BT1CG).
- Phone app: its button lights match the truck's: thinner, a little dimmer, fading at both ends.
- New font: Montserrat, the closest free match to the truck's own wide, round climate-bar font, on the settings, equalizer and dialogs (the truck bar under Android Auto is unchanged). A few labels got shorter to fit: Voice, To the phone, Lit: shown.
- The log now records the Android Auto size and hidden icons, and lists the fonts installed on the truck.
- Send log now sends everything the truck has saved (up to about 4 MB, several days of drives) instead of only the newest 10,000 lines, with the newest app start at the top and the oldest at the bottom.

## 0.8.6 (November 26, 2026, truck app only)
- Settings: Display moved up against the battery card, with a bigger heading. Truck bar, Status bar and HD picture are now one "Screen" row of three buttons, like the Android Auto size row.
- Settings: the truck hotspot moved into the truck card under the phone name, as a quiet set-once setting (name, address, then small Test, Edit and Forget buttons), so the address isn't cut off any more.
- Exit is now "Force close", next to the hotspot buttons. Each force close is written to the log, so a log shows it was done on purpose.
- The Android Auto button shows a round Android Auto badge: blue while it runs, grey when not.
- Button lights are thinner, a little dimmer, and fade at both ends like a curved lens.
- Battery card: while not charging, power never drops below 1 kW (the truck reports whole kW, so under 1 kW read as 0 and the box disappeared).

## 0.8.5 (November 26, 2026)
- Fixed: the battery card on the settings page lost its bottom edge when the truck wasn't charging.
- Equalizer: Truck, Vocal and Highway presets removed. Three saved curves (Custom 1, 2, 3) at the end of the presets, like the truck's radio favorites: tap to load, press and hold to save the curve you have now. An empty one saves on the first tap.
- Equalizer lights now hit on the beat: they wait for the speakers instead of showing the music about a second early.
- Phone app: on home or work Wi-Fi it says "Not on the truck's hotspot" instead of asking for a password in amber.
- Security: the truck and the phone app now check each other before Android Auto starts. Each proves it knows the hotspot password, so another device on the hotspot can't pose as the phone (to hear the cabin mic or see the truck's location) or as the truck (to see your phone's screen). Update both apps together: 0.8.1 won't connect to a 0.8.0 phone app or truck app. The phone app needs the hotspot password saved (Password).
- A see-through gear sits over Android Auto: tap it for AutoBridge's settings without restarting; drag it anywhere and it stays there.
- Settings › Display › Android Auto size: Auto (the truck's own density) or − / + to make Android Auto show more or bigger. Kept separately for each truck bar / status bar combination, with the layout it should give shown under it.
- Settings › Display › Android Auto icons: show or hide Android Auto's clock, signal and battery. All shown by default.
- Android Auto now sees the truck's own make, model and year instead of "AutoBridge AAOS 2025".
- Android Auto keeps the same layout for the same settings. With the status bar hidden it sometimes came up with the map beside the cards instead of on top, until a restart: AutoBridge had measured the screen mid-change (the status bar still showing). It now remembers the size for each truck bar / status bar combination, measured only once the screen has settled.
- Charging: the charge-port glow and battery sweep no longer pile up into a full-speed redraw; AutoBridge's screen work while idle is less than half what it was.
- Fixed: leaving AutoBridge's screen while the picture was starting could crash the app and drop Android Auto. A decoder error now restarts the picture instead of freezing it, and the "use 1080p next time" fallback only kicks in when H.265 really showed nothing.
- Fixed: after one failed start, the microphone (Google Assistant) stayed silent until the phone reconnected.
- Smoother: album art no longer stalls sound and picture at song changes; disconnecting no longer freezes the screen for 200 ms; the phone's Screenshot button no longer freezes touches; switching an EQ preset no longer clicks.
- Truck GPS is used only while Android Auto runs. A new truck with no phone app looks for it less often over time (up to every 2 minutes). The EQ lights stop measuring when AutoBridge leaves the screen.
- AutoBridge no longer opens the permission screen at every start on cars that lack some of the newer car permissions.
- Hotspot passwords are no longer copied into Android's cloud backup (both apps).
- Fixed: AutoBridge no longer crashes at truck start or after an update when its Bluetooth permission hasn't been granted yet.

## 0.8.0
- New look on both apps: black buttons with white text, a red light inside each button that shows what's on, and a spring when pressed. No more blue anywhere; the waiting screen is black.
- Truck bar: grey outline like every other card, all text white; only the power (kW) is coloured, green charging, red driving.
- Settings: Equalizer and Android Auto buttons under the truck name (the Equalizer light shows the EQ is on; the play sign turns red while Android Auto runs), then the phone and quiet system details. The battery card is white with only power coloured, and shows power while driving. Updates live when Android Auto starts or stops.
- Equalizer: research-based presets for the Sierra EV's Bose system, including a new gentle "Truck" preset; the top band is now an "Air" treble shelf (the old 16 kHz band barely worked); a soft limiter replaces hard clipping; LED lights half as wide; a settings gear replaces Done.
- Hotspot details: a bigger dialog you can read while typing, an eye to show the password, and colons added to the BSSID automatically. Warnings clear as you fix them.
- Phone app: the same buttons as the truck, a Recent card with the newest 3 events (tap for the last hour), and a clearer connected status that no longer gets confused after several log sends.
- Failures on the waiting screen are marked FAIL, not OK. The dashboard media card no longer shows the last drive's song at start-up.

## 0.7.4 (truck app only)
- Equalizer: each band is now a column of LED meter lights (green, yellow, red) that move with the music actually playing, like a stereo's level meter. They dim when EQ is off and fall dark when the music stops. Measured only while the EQ page is open.
- Equalizer: an Android Auto button next to Done goes straight back to Android Auto.
- Settings: Equalizer and Android Auto are side-by-side buttons with icons; Close app moved under Send log.
- The truck bar is 5 px shorter, everything in it scaled to match.

## 0.7.3 (truck app only)
- Turn-by-turn on the dashboard comes back by itself if the truck drops it during navigation (seen when the phone's Bluetooth reconnects).
- Truck bar: says each thing once ("1 h 45 min left", limit on the meter, Charging under the port) and lines up with Android Auto's edges.
- The battery card shrinks when plugged in but not charging.
- The waiting screen's Settings button matches the truck's style.

## 0.7.2
- New look for the phone app, matching the truck: black panels with the cut corner, the connection status first in big type (Connected / Waiting / Add the hotspot password), log buttons next, hotspot details last. Plain-word activity list.
- Settings: the status label (Plugged in, Charging) no longer spills out of its box; long phone names are cut with "…"; the battery is no longer shown twice; charging-only details hide when not charging; Forget asks first; buttons in normal case; one green everywhere.
- Equalizer: a Custom chip lights up when you drag a band; EQ on/off looks like a switch; shorter help.
- The phone only treats a connection as the truck once Android Auto runs through it; quiet after the phone app restarts; no crash when Android stops the relay; uploads side by side again.
- Truck log reader can't leak if storage fills; a new phone gets 60 s (was 20 s) for Android Auto's first-time screens.

## 0.7.1
- Fixed: when Bluetooth reconnected during a session, the truck asked the phone to rejoin Wi-Fi, which could knock a working Android Auto off. It now leaves a running session alone.
- A failed Wi-Fi join now says the hotspot password is probably wrong (the phone is near the truck if Bluetooth works), and the Wi-Fi check names which part differs.
- The microphone can no longer get stuck on after a session ends.
- Fixed a rare crash when the video catches up just as the phone disconnects.
- Reverse speed shows without a minus sign.
- Turning a setting on and back off no longer restarts Android Auto.
- The truck log keeps recording if its log reader restarts.
- Fewer leaked connections when searching for the phone; the phone relay no longer piles up retries.
- Less work while charging (charge-port glow) and while Android Auto is on screen (hidden console cursor, one scan per video frame).
- Removed unused code (outside temperature, unused bar fields).

## 0.7.0
Security and reliability fixes from a full code audit.
- Phone app: only hands a truck the hotspot details when it's on that truck's network (same router and frequency), so another device on home or café Wi-Fi can't ask for the password.
- Phone app: accepts logs and screenshots only from the truck it's connected to, one at a time, without reserving memory for what a sender merely claims.
- Truck: the automatic Wi-Fi check no longer changes saved hotspot details by itself; it asks you to tap TEST.
- Truck: no more screen freezes while the Wi-Fi check waits on the network.
- Truck: a connection that drops during the handshake no longer sits at "connected" forever; it gives up after 20 s and retries.
- Truck: a Wi-Fi blip while connecting no longer switches the picture to 1080p for good.
- Truck: GPS stops when you exit AutoBridge.
- Truck: an error inside a phone callback no longer crashes the app when the session ends.

## 0.6.9 (truck app only)
- Driving safety: the hotspot EDIT box (it opens a keyboard) only opens when parked, and closes if the truck starts moving. EQ and the other settings still work while driving.
- If the truck's car service doesn't answer, AutoBridge now tells Android Auto the truck is moving, so its own driving limits stay on (it used to say parked).

## 0.6.8 (truck app only)
- Fixed: music briefly cut out a few minutes in, and whenever the phone's notification shade was pulled down. The truck now holds 0.4 s of music in reserve and rebuilds it if it ever runs dry. Directions and voice still play instantly.

## 0.6.7
- Quieter Wi-Fi check: a truck that already works only reports when it fixed something (TEST still reports everything).
- When the phone can't rejoin the hotspot, the message now says it may just be out of range.
- Phone app: no longer says "isn't on Wi-Fi" when Android hides the hotspot from it; it asks you to open the app instead.

## 0.6.6 (truck app only)
- Screenshots now capture the whole truck screen: Android Auto plus the truck bar, and the settings or EQ page when one is open.

## 0.6.5 (phone app only)
- Fixed: a new truck couldn't get its hotspot details while AutoBridge Phone was in the background. The phone app now remembers the hotspot from the last time it was open.

## 0.6.4
- New **TEST** button in Settings → Truck hotspot: checks the hotspot name, BSSID and password against your phone and fixes them.
- The truck checks its hotspot details against the phone by itself each time it finds the phone.
- First setup: the truck waits for the hotspot details instead of dropping the phone.
- The phone app tells the truck what's missing (Location, password, not on Wi-Fi).
- Clearer messages when the phone can't join the hotspot or Bluetooth isn't connected.
- Typing the hotspot details by hand checks the name and the 8–63 character password.

## 0.6.3
- Screenshot of the truck screen from the phone app, saved on the phone.

## 0.6.2
- Drive logs record every truck value AutoBridge can read, and which car permissions it has.
- The log lists the truck data GM won't share (tire pressure, doors, odometer and more).

## 0.6.1
- Reconnects about 10 seconds sooner after a Wi-Fi drop.
- Smoother audio processing.

## 0.6.0
- 10-band music equalizer in settings, with presets.

## 0.5.3
- Fixed: the phone's Send log button stopped working after a Wi-Fi reconnect.

## 0.5.2
- Reconnects by itself after the phone's Wi-Fi drops.

## 0.5.1
- Fixed: frozen small screen after Exit and reopen.

## 0.5.0
- The truck's log is kept in a file that survives restarts.

## 0.4.9
- Fixed: small, unresponsive picture after reopening AutoBridge.

## 0.4.8
- Live EV battery panel on the settings page.

## 0.4.7
- GM-style settings page with Android Auto and Exit buttons.

## 0.4.6
- Black truck bar with gear, charge door and battery icons.
- Fixed: the volume knob controlled navigation volume.

## 0.4.5
- Full setup and usage guide in the README.
- Settings switch to hide the truck's status bar.
- Truck bar in a dashboard-strip layout, with the charge port's Closed state.

## 0.1.0 – 0.4.4
- Wireless Android Auto on the truck screen through the AutoBridge Phone relay app.
- Every Wi-Fi channel advertised, so any truck hotspot works.
- Truck data: battery, range, speed, gear and parking brake.
- Now playing on the dashboard, turn-by-turn on the cluster, steering wheel keys.
- Voice button goes to Android Auto; truck GPS; sharper H.265 picture with fallback.
- A new truck gets its hotspot details from the phone app.
- Send log from truck button in the phone app.
- Waiting screen styled as a Linux console.
