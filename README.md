<p align="center">
  <img src="Keeper.png" alt="" width="104">
</p>
<h1 align="center">Fold Taskbar Keeper</h1>
<p align="center">
  Use a third-party launcher on your Galaxy Z Fold and keep Samsung’s native taskbar.
</p>
<p align="center">
  <a href="https://github.com/CasketPizza/FoldTaskbarKeeper/releases/latest/download/FoldTaskbarKeeper.apk"><strong>Download APK</strong></a>
  · <a href="#optional-shizuku-mode">Shizuku mode</a>
  · <a href="https://github.com/CasketPizza/FoldTaskbarKeeper/releases/latest">Release notes and checksum</a>
  · <a href="#build-from-source">Build from source</a>
</p>

Fold Taskbar Keeper is designed for the **Samsung Galaxy Z Fold series**. Choosing a third-party launcher as the default home app can disable Samsung’s taskbar. Keeper leaves **One UI Home as the default** and opens your preferred launcher when the home screen appears. Samsung still supplies the taskbar, its favorites and Recents.

Standard mode needs only Android Accessibility. **Optional Shizuku mode** can detect Home sooner and reduce the brief flash of One UI Home. Neither mode requires root.

## Set up

1. Install your preferred launcher. In **Settings → Apps → Choose default apps → Home app**, select **One UI Home**.
2. Unfold your phone and turn on **Settings → Display → Taskbar**.
3. Install [FoldTaskbarKeeper.apk](https://github.com/CasketPizza/FoldTaskbarKeeper/releases/latest/download/FoldTaskbarKeeper.apk) and open it.
4. Tap **Accessibility → Installed apps → Fold Taskbar Keeper** and enable the service. Return to Keeper to see the controls.
5. Choose your preferred launcher in Keeper, then press **Home**.

<p align="center">
  <img src="KeeperSetup.png" width="38%" alt="First-run instructions and Accessibility button">
  <img src="KeeperPixelPanel.png" width="38%" alt="Keeper controls with the blue sapphire next to active Shizuku mode">
</p>

## Optional Shizuku mode

1. Start [Shizuku](https://shizuku.rikka.app/) v13 or newer in ADB mode as the main Android user. You can use wireless debugging.
2. Leave Keeper’s Accessibility service enabled. Turn on **Shizuku mode** beside the blue sapphire and approve the request.
3. Check for **Shizuku active**. If Shizuku stops, Keeper falls back to Accessibility. Restart Shizuku after reboot to restore acceleration.

The [Shizuku helper](bridge/TaskWatch.java) listens for task focus changes. After unlock, it checks whether the same One UI Home task is visible and focused twice, 180 ms apart. This lets you resume an app without an automatic jump to your launcher. If your launcher opens and immediately closes, Keeper can retry once after confirming One UI Home is back in front.

The helper does not forward or store other apps’ names or task contents. Keeper still uses Accessibility to open your launcher, handle the transition and count arrivals.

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

## License

Keeper’s original code and artwork are available under the [MIT License](LICENSE). Third-party components and fonts retain their own licenses.
