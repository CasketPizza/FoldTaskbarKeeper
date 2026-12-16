<p align="center">
  <img src="Keeper.png" alt="" width="104">
</p>
<h1 align="center">Fold Taskbar Keeper</h1>
<p align="center">
  Use a third-party launcher on your Galaxy Z Fold and keep Samsung’s native taskbar.
</p>
<p align="center">
  <a href="https://github.com/CasketPizza/FoldTaskbarKeeper/releases/latest/download/FoldTaskbarKeeper.apk"><strong>Download APK</strong></a>
  · <a href="https://github.com/CasketPizza/FoldTaskbarKeeper/releases/latest">Release notes and checksum</a>
  · <a href="#build-from-source">Build from source</a>
</p>

Fold Taskbar Keeper is designed for the **Samsung Galaxy Z Fold series**. Choosing a third-party launcher as the default home app can disable Samsung’s taskbar. Keeper leaves **One UI Home as the default** and opens your preferred launcher when the home screen appears. Samsung still supplies the taskbar, its favorites and Recents.

No root, ADB, Shizuku or PC is needed to use the app.

## Optional Shizuku mode (1.8.0 trial branch)

The download above is the stable 1.7.3 release. To try this branch, build it from source. Start [Shizuku](https://shizuku.rikka.app/) v13 or newer in ADB mode as the main Android user, enable Keeper in Accessibility, then turn on **Shizuku mode** and approve its prompt. Look for **Shizuku active**. Turn the switch off to return to Accessibility alone.

The helper listens for task focus changes and checks the foreground task on unlock. It reads the top task on the default display, checks whether the owner’s One UI Home is focused and sends Keeper a Home signal. Other apps’ names and task contents are not sent to Keeper or stored. Keeper still needs Accessibility to start the launcher, handle the transition and count arrivals. If Shizuku stops, Keeper falls back to Accessibility. After a reboot, restart Shizuku to restore acceleration.

## Set up

1. Install your preferred launcher. In **Settings → Apps → Choose default apps → Home app**, select **One UI Home**.
2. Unfold your phone and turn on **Settings → Display → Taskbar**.
3. Install [FoldTaskbarKeeper.apk](https://github.com/CasketPizza/FoldTaskbarKeeper/releases/latest/download/FoldTaskbarKeeper.apk) and open it.
4. Tap **Accessibility → Installed apps → Fold Taskbar Keeper** and enable the service. Return to Keeper to see the controls.
5. Choose your preferred launcher in Keeper, then press **Home**.

<p align="center">
  <img src="KeeperSetup.png" width="390" alt="First-run instructions, the Accessibility button and an explanation of optional Shizuku mode">
</p>

## Everyday controls

| Control | What it does |
| --- | --- |
| Inner screen / Cover screen | Choose where to redirect Home. Turn off Cover screen to use One UI Home when folded. |
| Pause / Resume | Stop or restart redirects in Keeper or from the optional Quick Settings tile. |
| Edit One UI | Open One UI Home for five minutes to change taskbar favorites or wallpaper. Press Home after the timer expires. |
| Black transition | Optionally cover a brief flash of One UI Home. Adjust the minimum duration and extra time after launch. A one-second timeout dismisses the cover. |
| Total redirects | Count the first window change from the selected launcher within five seconds of each launch request. |

To go back to the stock experience, turn off **Fold Taskbar Keeper** under **Accessibility → Installed apps**. Uninstalling also removes its settings and counter.

## Compatibility

Keeper requires **Android 14 or later** and Samsung’s native taskbar. The taskbar appears on the inner screen. The cover screen keeps its normal navigation.

**Tested on:** Galaxy Z Fold 5 with Square Home, Android 17 / One UI 9 and three-button navigation.

This workaround depends on Samsung’s One UI Home window events. Other firmware versions may behave differently. Launchers that require the default Home role may not work. If Keeper reports **Setup required**, check that One UI Home is still the default and that the selected launcher is installed.

## Accessibility and privacy

Keeper uses an [accessibility service](bridge/HomeBridge.java) to listen for window-state changes from One UI Home and the selected launcher. It checks the active display and lock state before launching. The optional [black overlay](bridge/Transition.java) does not intercept touches.

The [service configuration](bridge/res/xml/service.xml) does not request screen content, screenshots, key filtering or gesture control. The app has no internet permission. Settings and a single redirect total stay on the device.

## Build from source

On Windows, install Android SDK Platform `android-37.0` and Build Tools `36.1.0`. Set `ANDROID_HOME` to the SDK directory. Set `JAVA_HOME` to a compatible JDK or use Android Studio’s bundled runtime in its default location.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

The script downloads checksum-pinned [Shizuku API 13.1.5](bridge/res/raw/shizuku_license.txt) and AndroidX annotations on the first build. `stubs/` supplies compile-only Android framework signatures for the Shizuku process. The script compiles the Java sources and packaged resources, signs the APK and verifies it. It writes `FoldTaskbarKeeper.apk` to the project root. A new checkout generates its own signing key and password file in `private/`. Keep both for updates. A locally signed build cannot update the GitHub release in place.

The pixel artwork is already included. To regenerate it, install Pillow and NumPy and run `python pixel_art.py`. The UI uses [Jersey 10](bridge/res/raw/jersey_license.txt); the title uses [Cinzel](tools/lettering/cinzel.txt) and [Uncial Antiqua](tools/lettering/uncialantiqua.txt). Each font is distributed under the SIL Open Font License 1.1.
