# Changelog

What changed in each AutoBridge version since the project went public (November 23, 2026).
The truck app comes from the Play Store test. The phone app is on the [Releases](https://github.com/vlad8110/AutoBridge/releases) page; this link always downloads the newest one: https://github.com/vlad8110/AutoBridge/releases/latest/download/AutoBridge-Phone.apk

## 0.8.35 (December 15, 2026, truck app and phone app)
**Sierra: GM's shortcut icons work with the driver map on**
- With Driver map on and the phone connected, the shortcut icons at the top of the main screen (the camera, for one) reacted to a tap but never opened their app. They open again now.
- The map and now-playing card show as a layer over the driver display instead of a page there. GM's speed, PRND and range still show on top.
- It uses "Display over other apps". On most trucks it's already allowed. If not, turning Driver map on in Settings opens that page. Without it, the map works as before, but the icons don't.
- The log says which one is used.

Phone app: no changes besides its version number. Phone app 0.8.30 and newer still work. Pairings and saved hotspots are kept.

## 0.8.34 (December 11, 2026, truck app and phone app)
### ⚠️ ENERGY, REGEN AND EFFICIENCY DO NOT MATCH GM'S NUMBERS RIGHT NOW
**I'm testing how to close the gap. Until then, use GM's screen as the official number.**

**How GM reports it**
- Current Trip shows the average mi/kWh for the trip. It starts over when the truck is turned off or restarted.
- GM's energy screen covers driving, accessories, climate and battery conditioning.
- GM describes regen as miles gained from braking and One-Pedal Driving.
- I haven't found GM's exact formula, so I can't copy it.

**How AutoBridge's reports calculate it**
- **Energy used:** power leaving the battery × time, added up over the drive.
- **Regen:** power going back into the battery × time, shown in kWh.
- **Efficiency:** miles ÷ (energy used − regen).

**Why they differ**
- The truck gives apps power in whole kW, so small changes are lost.
- Drives can start and end at different times. The report starts a new drive after more than 5 minutes in Park.
- The trip number on the truck bar uses the battery's own kWh reading, so it can differ from the report too.

**What I'm doing:** comparing the same drives on both screens.

**In this update:** the Sierra shows this note once, in Park. Nothing else changes: the calculations, the phone app, pairings and saved hotspots are the same as 0.8.33. Phone app 0.8.30 and newer still work.

## 0.8.33 (December 11, 2026, truck app and phone app)
Update the truck app from the Play Store test. The phone app has no changes besides its version number; 0.8.30 and newer still work. Pairings and saved hotspots are kept. From the Dev AutoBridge test builds 0.8.72-0.8.81: 0.8.72-0.8.75 are truck-tested; dog mode, live drive turning into the report in Park and the new weather card spacing are not yet.
- Dog mode (Sierra): in Park, hold the P tile for a sign in the window while a dog waits, with your return time and an optional phone number. It turns red when you're late or the truck reports it switched off. It is only a sign: AutoBridge can't run the climate or read the cabin temperature, and the truck may shut itself off.
- Efficiency tab (Sierra): mi/kWh per drive, a trend over up to 5 drives, the average, and mi/kWh by outside temperature. Older saved drives still load.
- Live drive (Sierra): tap the meter while driving for this drive's graph and a live meter with peak power and regen. Shifting to Park turns it into that drive's report.
- Truck bar (Sierra): cards open above the bar, one at a time, and the tile that opened a card closes it. With a card open the EQ tile goes back to Android Auto (hold for the EQ). The temperature and EQ tiles are narrower.
- Charge port alert (Sierra): the middle tile says when the port is open with no cable, after 15 seconds in Park or at once while driving.
- Trips restart after more than 2 minutes in Park, or when the truck is switched off.
- Weather card (Sierra): the hours take only the height they need.
- The screen is rebuilt when its size changes, so the truck bar and cards can't stay stretched (every vehicle).
- Logs note when Android Auto restarts or stops its video, sends new video settings, or asks for the screen.

## 0.8.32 (December 7, 2026, truck app and phone app)
Update the truck app from the Play Store test. AutoBridge Phone 0.8.32 is recommended (link above); 0.8.30 and 0.8.31 still work with it. Older pairings and saved hotspots are kept.
- Drive report (Sierra): speed has its own graph under power and regen, on the same time line, with its own scale, the dashed average speed and the Avg and Peak chips. Charge reports and Silverado keep the combined graph.
- Restore New code with a Park-only confirmation. Only confirming replaces this truck’s code, ends its current connection and requires phones to enter the new code. Cancel and normal updates preserve the code; saved hotspot details and other trucks stay intact.
- Match Dev’s parked hold-to-move Settings button, monotonic weather refresh timer, clean EQ filter restart, serialized pairing-code additions, atomic hotspot saves and hidden driver-display refresh pause. Existing pairing codes, saved hotspot keys and older connection compatibility are retained.
- Sierra Settings and EQ both end above the truck bar when it is visible, keeping its readings and controls live. The page fills the space when the bar is hidden; Silverado/Cadillac layouts keep their existing behavior.
- Wake refresh results and errors cannot overwrite newer live sensor updates. Older refresh batches and results arriving after shutdown are ignored; saved pairings, hotspot details and connections are unchanged.
- After sleep, discard cached vehicle readings, keep static units/capacity, and request fresh properties off the main thread. Unavailable readings stay unknown instead of feeding stale values into the display and energy recorder. Saved pairings and hotspot details are untouched.
- Force Close matches Dev: one tap closes AutoBridge and Android Auto without a confirmation. Existing pairing codes and saved hotspot details are kept for the next connection.
- EQ editing matches Dev: unlock at a complete stop, remain unlocked through 35 mph, and lock above 35 mph or when speed is unknown. Slowing down alone does not unlock it. Presets and saved Custom loads remain available while locked; other Settings still require Park. Access changes keep the current sound, pairings and connections.
- Hidden pairing codes now match Dev: the last 4 characters stay visible, with dashes preserved. A parked tap still reveals the existing full code for 3 minutes; saved pairings and hotspot details are unchanged.
- Weather uses the newer Dev layout: days and Close along the bottom, units under the date, larger details and radar, and a smooth hourly temperature curve with labels and glow.
- Drive analysis pages through saved drives three at a time with Newer/Older; completed drives under 0.1 mile are hidden from the list without deleting their recordings. Close is on the left.
- Background Wi-Fi Test remembers each proved truck's own hotspot, with separate per-code entries. The cache is used only on the matching network and cleared by Forget all; session identity is cleared when the connection ends.
- Adding or re-entering a truck's pairing code keeps every other saved truck, including older lists with more than 4 codes. Only the Wi-Fi reply is limited, not the saved pairings.
- On the truck, tap the existing pairing code in Park to show it for 3 minutes, with the characters available to TalkBack. Driving or leaving the app hides it again; revealing the code does not replace it.
- On the phone, Forget all pairing codes asks for confirmation. Cancel keeps every saved pairing.
- Updating the phone app preserves existing pairings, including older saved lists with more than 4 codes. Wi-Fi replies prioritize the proved truck and newest saved codes, retaining support for code changes during an older truck's active session. Up to 12 complete proofs fit within the actual 1 KB UTF-8 reply limit; no stored pairing is pruned.

## 0.8.31 (December 5, 2026, truck app and phone app)
Update the truck app from the Play Store test. AutoBridge Phone 0.8.31 is recommended (link above); 0.8.30 still works with it. Older pairings and saved hotspots are kept. From the Dev AutoBridge test builds (0.8.64-0.8.68-dev, truck-tested), plus review fixes.
- Drive and charging reports (Sierra): in Park, tap the middle of the truck bar for the last drive or charge, with power, regen and speed on one graph, pinch to zoom. The last 30 drives and 3 charges are kept.
- Range goes down with the battery between the truck's own range updates, and after an app restart; a tap on the range brings the driver map forward.
- Pairing code: tap in Park to show it for 3 minutes (driving hides it, TalkBack reads it); hidden, it shows no letters. Closing Settings or making a New code hides it.
- Wi-Fi Test and Send log answer in a box with OK; only a short note while driving.
- Phone app: Forget all asks first; updating keeps every saved pairing code; the Wi-Fi answer signs with the connected truck's code first, then the newest (up to 11), so a Test right after New code works and the answer always fits.
- Fixes: Park look rechecks every second; the Forget box closes when you drive off; the Sierra Display row fits; Silverado hints are readable; the truck bar redraws only when something changes; energy reports handle a wrong clock at startup, a charge that ends while the truck sleeps, and a paused charge with the cable in.

## 0.8.30 (December 2, 2026, truck app and phone app)
Update both apps: the truck app from the Play Store test, and AutoBridge Phone 0.8.30 from the link above. From the Dev AutoBridge test builds (0.8.61-0.8.62-dev).
- One phone, several trucks: AutoBridge Phone keeps a pairing code for each truck. Pairing code now adds a truck's code instead of replacing the last one, says how many trucks are saved, and has Forget all.
- Each truck finds its own code when it connects, its Wi-Fi check accepts the phone's answer, and logs from any of them save on the phone.
- The phone keeps the last 4 trucks' codes: with more, its signed Wi-Fi answer got too big for the truck to read.
- With several trucks' hotspot passwords saved, the phone no longer guesses which hotspot it's on while in the background (two trucks can look alike); the Wi-Fi Test asks you to open AutoBridge Phone instead.
- With one truck nothing changes. If you use one phone with two trucks, update the truck app in both, and type each truck's code once into AutoBridge Phone.

## 0.8.29 (December 2, 2026, truck app only)
From the Dev AutoBridge test builds (0.8.60-dev). AutoBridge Phone 0.8.27 stays the right pair.
- Welcome guide: on first launch, in Park, a screen explains setup and what each feature does, with the driver's agreement (tap I agree). It covers What's New for that version, so only one screen shows.
- Read me in Settings opens the same guide again any time.

## 0.8.28 (December 2, 2026, truck app only)
Review fixes from the Dev AutoBridge test builds (after 0.8.58-dev). AutoBridge Phone 0.8.27 stays the right pair.
- Music: if the truck refuses Android Auto the speakers, it asks again every 2 s while music plays, not only at the next song; a late speaker change after Android Auto has ended is ignored.
- Send log from Settings says why when it can't send (no pairing code, no phone found, one already on its way), and when the log is saved or failed.
- Wi-Fi check: a device on the hotspot that answers with nothing, or half an answer, no longer passes for the phone; each wait counts toward a real 5 s limit. Before the pairing code, the messages say to type it into AutoBridge Phone (or fix it with Edit) instead of "tap TEST".
- The phone app's version in Settings comes only from an answer signed with the pairing code, and is read again at each connection, so an updated phone app shows without restarting the truck app.
- What's New asks you to update the phone app only while the truck hasn't seen the right one.
- What's New shows 5 s after you come back to AutoBridge or Android Auto stops, not the moment Android Auto connects; a short drop no longer brings it up.
- Sierra: an off switch keeps a faint grey bar so it still reads as a switch; the Driver map reminder has only Got it, hides while driving and comes back at the next stop until Got it; the weather card clears old rain numbers; TalkBack mentions the equalizer presets on the charge door and trip gauges while driving.

## 0.8.27 (December 1, 2026, truck app and phone app)
Update both apps: the truck app from the Play Store test, and AutoBridge Phone 0.8.27 from the link above. Settings says whether the two are the right pair.
- In line with the Dev AutoBridge test builds (0.8.40-0.8.57-dev, tested in the truck).
- One music at a time: when the truck's radio or its own music takes the speakers, Android Auto goes quiet and the phone's song pauses; a chime only quiets it for a moment.
- Weather card: the next 5 hours with the sky, on a map around you (Sierra: hold P in Park).
- Trip efficiency comes from the battery the truck really used, like GM's Current Trip.
- Hotspot details stay put: until the pairing code is typed on the phone, Test no longer changes saved hotspot details.
- New pairing codes are 16 letters; a 12-letter code you already have keeps working.
- Logs go to the phone only encrypted with the pairing code, and no longer mention your route.
- Sierra: a lamp that's off shows no bar; music wins over charging on the driver card; the truck bar explains its taps to TalkBack.
- The phone app sends its version inside its signed Wi-Fi answer, and a truck on 0.8.26 still sees it.

## 0.8.26 (December 1, 2026, truck app and phone app)
Update both apps: the truck app from the Play Store test, and AutoBridge Phone from the link above.
- Settings shows the truck app's and the phone app's versions with their release dates, and says when the phone app needs updating to match.
- What's New: now also shows over Android Auto when you're parked, and includes the update before this one if you missed it. Got it sits next to the title.
- New pairing code: a New code button under the pairing code (Park only, asks first). A lost or sold phone that knew the old code is locked out; type the new code into AutoBridge Phone.
- While driving, the floating button opens only the equalizer presets on every truck. Settings opens in Park.
- Force Close asks before closing Android Auto. Messages from Settings buttons now show on the Settings page.
- Silverado and Vistiq: bigger text and floating button in Settings, and the dialogs in GM's look. Sierra: the pairing code is easier to hold, and the chosen EQ preset keeps a bright outline.
- Connection fixes: the truck no longer hangs up Bluetooth when the hotspot isn't ready yet; one picture error can no longer slowly freeze the video; after a crash the screen comes back at the next connection; the end-of-drive log is kept for the next connection in more cases. Your destination is left out of logs until the pairing code is typed into the phone app.
- Phone app: another app on the phone can't take over the waiting Android Auto connection; a slow device on the hotspot can't block the truck's handshake; logs are only taken on the truck's hotspot; a failed log save no longer stops the relay; bigger buttons.

## 0.8.25 (December 1, 2026, truck app only)
- What's new screen: once after each update, AutoBridge shows what changed, in your truck's own look and only what applies to it. It shows in Park on the start screen, and Got it closes it until the next update.
- Silverado EV: Android Auto now fills the curved strip on the right of the screen, which used to stay black (the truck marks it as a screen cutout).
- The log from the end of a drive used to miss the phone (it had already left the truck's hotspot). It now waits and goes to the phone at the next connection.

## 0.8.24 (December 1, 2026, truck app only)
The Sierra equalizer from the test builds:
- Crossover: each tap cuts the bass below 40, 50, 60, 80, 100 or 120 Hz, then off; press and hold turns it straight off. A dashed red line marks the cut on the bands.
- Mono bass: the bass below 150 Hz is the same on left and right; above that stays stereo.
- Even volume (off by default): slowly evens out loud and quiet songs (at most 10 dB down, 6 dB up) and never boosts silence.
- Louder: the automatic cut that stops boosts from clipping takes only half the boost and leaves out bass the crossover already removes.
- New layout: Android Auto first in the top row (nearest the driver), Custom 1-3 before the presets. The chosen preset or Custom shows a row of small lights on top that pulse with the music; Android Auto's red lamp is on while it's connected.
- Saving a Custom: hold it 1.2 s while its top lights fill; they blink when saved.
- Black-film look: the lamps and outlines on the EQ page are dulled (half bright, no glow).
- While driving: the floating gear turns into the EQ icon and opens just the equalizer. Presets, Custom 1-3 and Android Auto work; everything else waits until you park, and Settings opens only in Park.
- White text is a little dimmer on the Sierra (it glowed on the truck's screen). The Silverado and Cadillac are unchanged.

## 0.8.23 (November 30, 2026, truck app only)
- Start screen: the times in the status lines start over when the phone reconnects, and TalkBack reads the current step or the problem. The error title follows one rule everywhere ("Truck hotspot not set", "Android Auto disconnected"). The Silverado's status lines use GM's navy greys.
- Silverado EV: the hotspot and Forget dialogs keep finger-sized buttons on the short screen. Settings hint text is easier to read.
- The Wi-Fi check gives up after 5 seconds instead of hanging on a slow device.
- Weather: the log no longer records your location, and it looks for a location again after 30 seconds instead of 5 minutes.
- Less work while driving: the truck bar, battery card and driver card skip updates that change nothing, the battery sweep reuses its gradient, and the truck readings skip formatting values they won't show.

## 0.8.22 (November 30, 2026, truck app only)
- Cadillac Vistiq (and other Cadillac EVs): the same treatment as the Silverado EV. Settings and the Equalizer in GM's look, sized to fit the screen with nothing to scroll, the name VISTIQ at the top of Settings, the wide start screen, and no truck bar. The Sierra is unchanged.
- Silverado EV: new start screen in GM's Chevrolet look. One wide box near the top with "Waiting for your phone" and Settings inside it, the phone and the truck on a dotted line that lights blue, the step card rolling on the line, and the status lines underneath. Nothing sits near the bottom edge. The line under the box now changes with the card, not before it. The Sierra's start screen is unchanged.
- Nightly audit fixes: the Wi-Fi check reads at most 1 KB from each answer (a device on the hotspot could crash the truck app with endless data); the driver card stops searching every app once a second when the truck has no copy of the playing app; the driver card's song wave redraws 30 times a second instead of 60.

## 0.8.21 (November 29, 2026, truck app only)
- Driver map card: on a phone call, the caller's name (and photo when the phone sends one) and how long you've been talking take the music's place; "Incoming call" while it rings.
- Driver map card: before anything has played, the next 5 days' weather (from Open-Meteo, using the truck's location rounded to about 10 km).
- Driver map card: this trip's efficiency in mi/kWh, like GM's Current Trip.
- The caller's name comes over a phone-call channel that only opens with the Driver map on (Sierra), so the Silverado EV's connection is exactly as in 0.8.20.
- The log now records the truck screen's shape (cutout, rounded corners, window edges) once per run, to work out the black curved corner on the Silverado EV's screen.

## 0.8.20 (November 28, 2026, truck app only)
- New **Driver map** tile in Settings, Display (Sierra page, off by default): Android Auto's map on the driver display, to the right of GM's speed block, with Android Auto's car, route and turn card kept clear of GM's gauges. It replaces GM's turn arrows there. After turning it on, restart the truck's screen once while parked (hold End Call about 30 s). It keeps working when you switch GM's driver display pages.
- Driver map card, top left above GM's speed block, in GM's font: the time and battery %, now playing (the app's icon, song on one line, a rolling progress squiggle) or, while charging, the power and time to the limit; on a route, this trip's miles and the battery % you'll arrive with.
- Truck bar: GM's font, GM's power meter (battery and regen icons, zero a quarter of the way in), the speed inside the gear ring, no outlines, one red everywhere, range rounded down like GM's own display.
- Truck bar (Sierra): range now sits in a gauge like the gear ring (filled to the battery's charge, range in the middle, the battery's kWh under it); tap it to bring the driver map back after switching GM's driver display pages. A trip gauge takes the charge door's place (mi/kWh on a 0-4 ring, kWh used, the trip's miles); the charge door comes back while it's open or the truck charges. While driving, the power meter is a row of bars (red right for power, green left for regen) with zero marked by a taller white bar.
- Trip (truck bar and driver map card): a new trip starts only when the truck leaves Park after more than 10 minutes in it, and it's saved, so AutoBridge restarting or a phone reconnecting mid-drive keeps it.
- Screenshots: while the driver map is up, a second picture of the driver display is saved next to the usual one (...-driver.png), even when AutoBridge isn't on the main screen.
- The pairing code shows as dots on Settings; press and hold it in Park to see it.
- Start screen: says "Truck hotspot not set" (with what to do) when the truck has no hotspot details, instead of waiting on Bluetooth; a repeated status line shows once; draws far less often, and not at all under Settings or the Equalizer.
- Silverado EV: the truck bar is always off; the Android Auto size is read aloud after a change.
- Equalizer (Sierra): each column has a thin peak line that jumps to its loudest point, holds 1.5 s, then drifts down. A new button next to EQ On picks the lights' colours: Classic (green, yellow, red), Rainbow (bass red to treble violet), Red or Ice; it's remembered. Classic now has 3 red lights at the top (10 green, 5 yellow, 3 red), and the truck bar stays showing under the Equalizer. Silverado unchanged.
- One shared copy of the pairing code check for the truck and phone apps (no change for the phone app; 0.8.9 still works).

## 0.8.19 (November 28, 2026, truck app only)
- Silverado EV: new Settings page and Equalizer in GM's Chevrolet look (navy screen, white line icons with labels, a blue dash under whatever is on). Everything fits on one screen: setup on the left (Check Wi-Fi, Edit, Forget, pairing code), everything else on the right. No battery card and no truck bar on the Silverado.
- Sierra EV: unchanged.

## 0.8.18 (November 28, 2026, truck app only)
- Silverado EV: Settings says SILVERADO EV (the Sierra picture is hidden until there's a Silverado one). Sierra trucks still show the Sierra and its name.
- The hotspot Edit box and other pop-ups fit a wide, short screen, so the BSSID field and Save are no longer cut off.

## 0.8.17 (November 28, 2026, truck app only)
- Wide screens (Silverado EV): the truck bar starts off, since GM's own bar already sits at the bottom, so Android Auto gets the whole area above it. You can still turn it on in Settings.
- Settings shrinks to fit a wide, short screen, so the whole page shows.

## 0.8.16 (November 28, 2026, truck app only)
- Settings: the left side (hotspot Edit, pairing code, version) now scrolls, so nothing is cut off on shorter screens like the Silverado EV's.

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
