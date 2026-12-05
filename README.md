# Xorex's Home

A fast, clean home screen (launcher) for Android TV and Google TV. It replaces the TV maker's home screen,
which is often full of ads and suggestions, with your own apps and nothing else.

| Home | Inputs | Customisation |
|---|---|---|
| ![Xorex's Home on a Dawlance TV: clock, weather, top pills and the dock](docs/screenshots/home.jpg) | ![The Inputs menu listing HDMI 1-3 and AV](docs/screenshots/inputs.jpg) | ![The Customisation screen: apps per row, rows below the dock, dock opacity](docs/screenshots/customisation.jpg) |

- Your apps in a grid, with a dock row for the ones you use most
- 26 built-in wallpapers that rotate, or send your own from your phone over Wi-Fi (off until you turn it on, PIN optional)
- Weather on the home screen, from [Open-Meteo](https://open-meteo.com) (no account)
- An Inputs switcher for HDMI and the tuner
- Hold OK on a tile to move it, remove it from Home or open its App info
- **Customisation** screen: apps per row, dock opacity, wallpaper, animations, and the TV's address for phone upload
- No ads, no analytics, no accounts. Needs Android 8.0 (API 26) or newer.

Based on the launcher from [Clean Your TV](https://github.com/Gathin23/cleanyourtv) by Gathin, under the MIT licence.
The full debloat kit with this launcher built in is at [XorexYT/cleanyourtv](https://github.com/XorexYT/cleanyourtv).

---

## Install it (about 10 minutes)

You need a computer on the same Wi-Fi as the TV, and [ADB](https://developer.android.com/tools/releases/platform-tools)
(on a Mac: `brew install android-platform-tools`).

1. **Turn on debugging on the TV.** Settings → Device Preferences → About → press OK on *Build* seven times.
   Then Settings → Device Preferences → Developer options → turn on **USB debugging** (and **Network debugging**
   if your TV has it). Note the TV's IP address from Settings → Network.
2. **Download the APK** from [Releases](https://github.com/XorexYT/xorex-home/releases/latest):
   `XorexsHome-1.0.apk`.
3. **Connect and install.** Replace `192.168.1.50` with your TV's IP, and press *Allow* on the TV when it asks:

   ```bash
   adb connect 192.168.1.50:5555
   ```

   ```bash
   adb install -r XorexsHome-1.0.apk
   ```

4. **Make it your Home.**

   ```bash
   adb shell cmd package set-home-activity --user 0 com.xorex.home/com.gathin.tvhome.MainActivity
   ```

   Press Home on the remote. If the TV asks which app to use, pick **Xorex's Home** and choose *Always*.
5. **Check, then close ADB.** Reboot the TV once and make sure Xorex's Home comes back. Then turn USB debugging
   and Network debugging off again: port 5555 is not encrypted, and anyone on your Wi-Fi could use it.

Disabling the TV's own launcher afterwards gives a smoother experience, but do it only once Xorex's Home has
survived a reboot as Home, and never uninstall it: the agent prompt below asks you first and does it safely. If you want the ads and bloat gone as well, use
the agent prompt below or the full kit at [XorexYT/cleanyourtv](https://github.com/XorexYT/cleanyourtv): it backs
up first and only ever *disables* apps, so everything can be undone.

### Customisation

Move up to the pills at the top of the home screen and open **Customisation**. The *Phone upload*
line shows the TV's address (for example `http://192.168.1.50:<port>   PIN 1234`) once phone upload is turned
on and the TV is on your network. Open that address on a phone on the same Wi-Fi to send wallpapers.

---

## Let a coding agent do it

Paste this into Claude Code, Codex, Gemini CLI or another coding agent that can run commands on your computer.
Fill in your TV's IP first.

```text
Install the Xorex's Home launcher on my Android TV at <tv ip> and make it my Home screen.

1. Check that adb is installed (on a Mac: brew install android-platform-tools). Run `adb connect <tv ip>:5555`
   and wait for me to press Allow on the TV. Confirm with `adb devices` and
   `adb shell getprop ro.build.version.sdk` (it must be 26 or higher; stop and tell me if it is lower).
2. Download the latest XorexsHome APK from https://github.com/XorexYT/xorex-home/releases/latest and install it
   with `adb install -r`. If the install fails, stop and show me the error. Do not build another APK instead.
3. Make it Home: `adb shell cmd package set-home-activity --user 0 com.xorex.home/com.gathin.tvhome.MainActivity`,
   then confirm with `adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME`.
   It must answer com.xorex.home/...
4. Ask me to press Home on the real remote and tell you what I see. Then reboot once (`adb reboot`), reconnect,
   and confirm Home is still com.xorex.home.
5. Ask me whether I want the TV's own (stock) launcher disabled. Tell me it gives a smoother experience (the
   stock one stops running in the background and stops taking Home back) and that it can be undone. Only if I
   say yes, and only after step 4 passed:
   - Find it: `adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME`
     and tell me its package name. If it is com.google.android.tungsten.setupwraith, or a com.cvte.tv.launcher.*
     package, do not disable it: tell me why and stop this step. On Google TV, also check
     `adb shell dumpsys wifi | grep -o 'cname=[^ ]*'` and leave setupwraith alone if it owns the Wi-Fi network.
   - Disable only that one package: `adb shell pm disable-user --user 0 <package>` (never pm uninstall).
   - Confirm Home still answers com.xorex.home, reboot once, reconnect, and confirm Home and ADB came back.
     If anything goes wrong, undo it at once with `adb shell pm enable <package>`.
   - Tell me the undo command so I have it: `adb shell pm enable <package>`.
6. Rules: never run `pm uninstall`, never use root, and never disable the TV/HDMI input apps, the keyboard,
   Bluetooth/remote pairing, Play Store or Play Services. Never open factory or test menus.
   If I want ads and bloat removed too, use the PROMPT.md in https://github.com/XorexYT/cleanyourtv instead.
7. When done, remind me to turn USB debugging and Network debugging off on the TV, and run `adb disconnect`.
```

---

## Build it from source

JDK 17 and the Android SDK (platform 34, build-tools 34.0.0).

```bash
./gradlew assembleRelease
```

The APK is `app/build/outputs/apk/release/app-release-unsigned.apk`. Sign it with your own key
(`apksigner sign --ks my.jks app-release-unsigned.apk`) before installing. An APK you sign yourself cannot
update one signed with another key: uninstall the old one first.

The maintainer's release key lives outside the repository (`../keystore.properties` and its `.jks`). When those
files exist, `assembleRelease` signs with them; they are listed in `.gitignore` and never committed.

To build under another package name (for TVs that only allow certain launchers):
`./gradlew assembleRelease -PlauncherApplicationId=<package>`.

## Licence and credits

MIT, see [LICENSE](LICENSE). Originally by Gathin ([Clean Your TV](https://github.com/Gathin23/cleanyourtv)).
The Outfit font is under the SIL Open Font License ([FONT-LICENSE-OFL.txt](FONT-LICENSE-OFL.txt)). Wallpaper
photos come from Wikimedia Commons under their own CC BY / CC BY-SA licences; see
[app/src/main/assets/credits.txt](app/src/main/assets/credits.txt).
