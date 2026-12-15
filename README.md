# Life RPG

Personal Android app (sideloaded, single user) that turns real life into an RPG. See `CHANGELOG.md`
for what each phase delivered and `DECISIONS.md` for why things are the way they are.

## Build a release APK (this Mac)

```bash
scripts/build-release.sh phase0 0.0.1
```

Runs unit tests + lint, bumps `versionCode`, builds a release APK signed with the permanent key and
copies it to `releases/life-rpg-<versionName>-<phase>.apk`.

Requirements (already set up on this machine): JDK 21 at `~/Library/Java/JavaVirtualMachines/jdk-21.0.13+9`,
Android SDK at `~/Library/Android/sdk`, and `local.properties` with the signing entries.

## Developer tools on the phone

Settings → About → tap the version 7 times → **Developer tools**: the Debug panel (fire any game
event, fast-forward days to test degradation) and the Design gallery.

## Design tokens

Colours come only from `design/project/tokens.json`. After the designer updates it:

```bash
python3 scripts/generate_design_tokens.py
```

## ⚠️ Signing key — back it up

`signing/life-rpg-release.jks` + the passwords in `local.properties` (copy in
`signing/keystore-passwords.txt`) are the ONLY key that can update the installed app. If they are
lost, the next APK cannot be installed over the old one and all app data is lost with the
uninstall. Keep a copy of the whole `signing/` folder somewhere safe (password manager / encrypted
drive). Both are git-ignored and must never be committed.

## Install on the phone

1. Copy the APK from `releases/` to the phone (cable, Google Drive, Telegram "Saved messages", …).
2. Open it from the Files app / browser. The first time Android asks to allow **Install unknown apps**
   for that app → allow.
3. Updates: just install the newer APK over the old one — data stays.

## Optional: GitHub Actions

`.github/workflows/build.yml` builds the APK on every push (artifact) and on `v*` tags (GitHub
Release asset). It needs four repository secrets — see the comment at the top of the workflow.
