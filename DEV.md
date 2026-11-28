# Dev AutoBridge

Test bed for AutoBridge. Try things here first, then port what works to `~/AutoBridge`.

This repo is a git clone of `~/AutoBridge` (remote `autobridge`), so porting is
`git cherry-pick` / `git format-patch` from here into the real repo.

## Dev-only differences (never port these)

Every one is marked `DEV-ONLY` in the code (`grep -rn DEV-ONLY app phone`).

| What | Real AutoBridge | Dev AutoBridge |
|---|---|---|
| Truck app package | `dev.autobridge.car` | `dev.autobridge.dev.car` |
| Phone app package | `dev.autobridge.phone` | `dev.autobridge.dev.phone` |
| Names | AutoBridge / AutoBridge Phone | Dev AutoBridge / Dev AutoBridge Phone |
| Phone relay ports | 5280, 5300-5303 | 6280, 6300-6303 |

Different ports mean the dev truck app only ever talks to the dev phone app, and both phone
apps can stay installed and running.

## Using it in the truck

Both truck apps answer Android Auto on the same Bluetooth channel, so only one may run at a time.
Before opening Dev AutoBridge, stop the real one: the truck's **Settings > Apps > AutoBridge >
Force stop** keeps it stopped (even across truck restarts) until you open it again. AutoBridge's
own *Force close* button only lasts until the truck next boots, then both start. Same the other way
round to go back.

The dev apps keep their own hotspot details and pairing code, so do setup steps 4 and 6 from the
README once for the dev pair. On the phone both relay apps can stay installed and running.

## Porting a change back

```bash
git format-patch autobridge/main --stdout -- . ':!DEV.md' > /tmp/dev.patch
cd ~/AutoBridge && git apply --3way /tmp/dev.patch
```

Skip any hunk that touches a `DEV-ONLY` line.

## Play

App "Dev AutoBridge" (`dev.autobridge.dev.car`), internal testing on its own "Automotive OS only"
track. Opt in once with the truck's Google account:
https://play.google.com/apps/internaltest/4699904214651249757

Build (needs JDK 17: `export JAVA_HOME=/opt/homebrew/opt/openjdk@17`):

```bash
AB_KEYSTORE=~/.openautolink/upload.jks AB_KEYSTORE_PASSWORD="$(security find-generic-password -s openautolink-upload-key -w)" \
  ./gradlew :app:bundleRelease :phone:assembleRelease -PversionCode=66 -PversionName=0.8.16-dev
```
