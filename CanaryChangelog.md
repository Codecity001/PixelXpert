**canary-552**
- Dialer: Silence Call Notes and call recording announcements via AudioCaptureDisclaimerController with an R8-proof multi-DEX resolver and silent WAV substitution, while retaining legacy fallback (#36)
- Hook Auditor: Add DialerInspector to report resolved Google Dialer hook targets (#36)
- Translations: Sync shared translations across 28 locales (credits: PXN) and switch in-app translation link to the PixelXpertFork Crowdin project

**canary-551**
- PackageManager: Add option to bypass Android Developer Verification checks and 24-hour sideloading wait periods
- PackageManager: Add option to bypass Android 16+ in-call scam protection blocking sideloading and accessibility grants during phone calls
- PackageManager: Add option to skip Google Play Protect's pre-install scan prompt ("Install without scanning")
- PackageManager / UI: Unify all five Package Manager options as switches with a Material 3 dialog to choose between 5-minute auto-off and Persistent modes
- Hook Auditor: Add Framework audit targets for PackageInstallerSession, VerifyingSession, and Permission APEX EnhancedConfirmationService
  
**canary-550**
- UDFPSManager: Fix background blur hiding and StateFlowImpl compatibility on Android 18 (#34)
- UDFPSManager: Track all DeviceEntryIconViews and hide BackgroundBlurDrawable (#34, credits: PXN)
- ScreenOffKeys: Preserve stock Wallet double-tap when power double-press is Default, resolve 4-arg launchAssistAction explicitly, read media_vol_steps via SystemProperties, and remove stale Wallet button remap entry (#34, credits: PXN)
- KeyguardMods: Override lockscreen_behind_scrim_alpha instead of WallpaperManager.getWallpaperDimAmount (#34, credits: PXN)
- EasyUnlock: Use 1-arg showPrimaryBouncer with fallback and drop legacy path (#34, credits: PXN)
- QSTileGrid: Trigger SystemUI reload on landscape QQS rows preference update (#34, credits: PXN)
- BatteryDataProvider: Fix wattage overflow and unit conversion in charging speed calculation (#34, credits: PXN)
- CustomNavGestures: Use SystemUiProxy.onBackEvent with legacy fallback (#34, credits: PXN)
- HomeDoubleTap: Hook WorkspaceTouchListener.onDoubleTapEvent directly while preserving haptic feedback (#34, credits: PXN)
- TaskbarActivator: Remove duplicate taskBarMode preference read (#34, credits: PXN)
- PXSettingsLauncher: Use UntitledPreferenceCategory and public Preference APIs (#34, credits: PXN)
- PhoneWindowManager: Pass DEFAULT_DISPLAY to backKeyPress (#34, credits: PXN)
- Hook Auditor: Add Android 18 Lockscreen/UDFPS checks and update HomeDoubleTap audit target (#34)

**canary-549**
- feat(ui): add animated PixelXpert splash icon and Settings hero header
- Tap 7 times on PixelXpertIcon in settings page for HookAuditor
-   fix(statusbar): prevent stale landscape padding on portrait Compose QS header
  
**canary-548**
- fix(FeatureFlagsMods): opt in to BAL for clipboard smart actions

**canary-547**
  - fix(KeyGuardPinScrambler): shuffle Compose PIN pad before first composition
  
**canary-546**
- App: Store color preferences as ARGB integers, fix 6-digit hex parsing, polish the Compose color picker dialog (validation, bordered swatch grid, reset button), and remove the unused colorpicker library (#33)
- StatusbarMods: Harden VoLTE/VoWiFi icon routing on Compose status bars, fix icon holder reflection, and serialize telephony callbacks on the main thread (#33)
- StatusbarMods: Cache AOD notification icon-limit reflection, gate overflow/width scaling behind custom AOD limits, and exclude horizontal padding from scaled width (#33)
- StatusbarMods: Fix Compose shade header padding ABI (`$changed`/`$default`), prevent hot-reload state and listener leaks, unify/cache clock & network traffic text effects, and fix NetworkTraffic double updates (#33)
- StatusbarMods / StatusbarSize: Reconcile landscape status bar height, preserve stock default padding (including rounded corners), fix RTL/tablet cutout & orientation handling, and fix multi-row, ongoing activity chip, and hide-cutout layout edge cases (#33)
- Hook Auditor: Add missing fork-only status bar, shade header, AOD, and framework (`getStatusBarHeightForRotation`) checks (#33)  
  
**canary-545**
- QSTileGrid: Fix QS tile label and secondary label size scaling (credits: PXN)

**canary-544**
- SystemUI: Reduce QS panel expand lag in StatusbarMods and QSBrightnessSlider (#29)
- App: Fix in-app language selection and add System default option (credits: PXN)
- ScreenOffKeys: Fix system_server deadlock by caching flashlight preference in SystemUtils (credits: PXN)
- PowerMenu: Fix NullPointerException on zero-argument proxy method calls (credits: PXN)
- ClearAllButton: Use native OverviewActionsView pill styling, add fixed-width option, and warn when Pixel Launcher Enhanced is installed (adapted from PLE / DrDisagree)
- Launcher: Add configurable home screen double-tap gesture with haptic feedback 
- CursorControlKeys: Prevent stuck overlay views and hide on keyguard (credits: PXN)

**canary-543**
- App UI: Reorganize preference menus into Display, Power & flashlight, Sound & notifications, and Gestures & buttons, and remove Icon Packs(credits: PXN)
- SystemUI: Allow hiding desktop-windowing app handle pill(credits: PXN)

**canary-542**
- StatusbarGestures: Forward handed-off SceneWindowRootView touch events to mGestureDetector(credits: PXN)

**canary-541**
- ScreenOffKeys: Defer power-key wake until single/long/double press gesture resolves to prevent screen flashes on screen-off remaps(credits: PXN)
- ScreenOffKeys: Use PowerKeyRule#getMaxMultiPressCount and beganFromNonInteractive to prevent locking unlocked screen on power gestures(credits: PXN)
- FaceUpScreenSleep: Fix FaceDownDetector activation and add configurable flat surface standby timeout slider(credits: PXN)
- StatusbarMods: Ensure first-pass statusbar measurement and immediate AOD relayout on bind

**canary-540**
- StatusbarMods: Fix AOD notification icon limit overflow and scaling (follow-up to canary-539)
- MagiskModBase: Fix up QPR3 beta build filter

**canary-539**
- StatusbarMods: Enlarge VoLTE and VoWiFi statusbar icons to match M3 Expressive Icon size and improve legibility
- StatusbarMods: Fix duplicate VoLTE icons and prioritize VoWiFi when active (#27)
- KeyguardMods: Remove lockscreen clock area custom text(credits: PXN)
- StatusbarMods: Fix notification icon limit on AOD via NotificationIconContainerViewBinder hook(credits: PXN)
- MagiskModBase: Add QPR3 beta to build filters(credits: PXN)
- TaskbarActivator: Fix support for forced taskbar
- VolumeTile: Fix volume tile long click and update AlertSlider SystemUIDialog compatibility(credits: PXN)
- App: Remove unused MLKit, GMS, and PyTorch dependencies

**canary-538**
- StatusbarMods: Decouple ongoing activity chip from Compose clock and place it on the notifications row in multi-row mode(credits: PXN)
- StatusbarMods: Fix right statusbar clock placement on Compose statusbar(credits: PXN)
- StatusbarMods: Restore notification icon limit via binder hook(credits: PXN)
- StatusbarMods: Tighten Compose clock row spacing in double-row mode
- StatusbarMods: Apply landscape QS header padding on Compose shade header
- QSBrightnessSlider: Extend live QS layout refresh to SceneContainer and hot reload
- SystemUtils: Extract simulateRotationChange helper for live layout refresh
- ScreenGestures: Unify screen gestures and ambient tap hooks in view hierarchy and Compose SceneContainer
- CustomNavGestures: Restore SystemUiProxy binder recovery and gesture flow on A15+
- ScreenshotManager: Restore secure-content capture (A16 QPR2 / A17)(credits: PXN)
- CallVibrator: Move to FrameworkModPack and clean up obsolete Telecom server hooks(credits: PXN)
- Xposed: Make mod packs survive hot reload and live-apply preferences(credits: PXN)
- SystemUI: Remove depth effect wallpaper(credits: PXN)

**canary-537**
- QSBrightnessSlider: Wrap slot lambdas as ComposableLambda when required

**canary-536**
- SystemUI: QSBrightnessSlider: refresh QS layout live without dark mode toggle
- QSBrightnessSlider: Clip QQS brightness slider under translucent notifications 
- CursorControlKeys: Make cursor icons match colour of navbar pill in ever scenario
- SystemUI: QSBrightnessSlider: add reorderable layout for QS brightness, tiles, and media player
- QSBrightnessSlider: Allow media player on top + QQS slider with shade transition fixes
- StatusbarMods: Make tap on battery icon on QS/QQS redirect to battery usage page

**canary-535**

- feat(systemui): allow customizing the Quick Settings footer build number with dynamic formatting
- refactor(systemui): streamline cursor control keys using standard ImageView and InputManager

**canary-534**
- SystemUI: add cursor control keys while the keyboard is open

**canary-533**
- fix(statusbar): restore default status bar height in landscape orientation

**canary-532**
- xposed: remove KSU scopes and associated hook code
- app: migrate Xposed module to libxposed API 102 (credits: PixelXpertNext)
- feat(ui): restore live gesture navigation overlay indicators from legacy app
- fix(statusbar): balance clock and notification spacing in double-row mode
- feat(systemui): refresh brightness slider layout without SystemUI restart

**canary-531**
- feat(statusbar): restore clock colors and add text shadow effect options

**canary-530**
- style(systemui): use outlined auto-brightness icon when off and filled when on

**canary-529**
- style(systemui): update auto-brightness, VoLTE, and VoWiFi icons to Material Symbols style

**canary-528**  
- app: data: Only restart unhooked processes instead of always restarting SysUI, launcher and dialer

**canary-527**  
- 100% Kotlin & Jetpack Compose rewrite with LibXposed API 102 (credits: PixelXpertNext)  
- Fix Android 17 ongoing activity chips and Compose disposal during shade pulldown  
- Restore legacy double-row status bar layout and vertical clock auto-centering  
- Add bottom-row clock layout option with clipping protection  
- Add GestureNavbarManager keyboard space toggle to collapse IME navigation space  
- Quick Settings auto-brightness button and Compose shade header tap actions  
- Restore custom navigation gestures and dark mode schedule on Android 15+  
- Light theme contrast and dynamic glyph color derivation fixes
- Chore(ci)> support direct CanaryChangelog.md curation 
  
**canary-526**  
- feat(QSBrightnessSlider): Add standalone auto-brightness button next to slider with optimized transitions - chore(installer): Streamline user app install and update flow  
  
**canary-525**  
- feat(StatusbarMods): Separate status bar padding into portrait and landscape - Fix stock landscape status bar clipping by setting padding to 2 on Left and 98 on right  
  
**canary-524**  
- Chore: update workflow files  
- QSBrightnessSlider: Keep QS brightness slider full width below tiles and media in landscape  
- service.sh: restore post-boot restart of SystemUI, Launcher, and Dialer  
  
**canary-523**  
- service.sh: drop post-boot restart of SystemUI, Launcher, and Dialer * LSPosed v2.2.1 resolved module information update delays and runtime loading issues, making the forced restart of target apps during boot obsolete.  
- fix(CustomNavGestures): fix launcher crash, navbar restart, and proxy binding on Android 15+  
- fix(SystemUtils): restore dark mode preference after doubleToggleDarkMode  
  
**canary-522**  
- fix(SystemUtils): use threadSleep instead of wait in doubleToggleDarkMode  
  
**canary-521**  
- Credits to Pixelxpert-Next and @Mahmud0808 for this new feature.  
- fix(SystemUI): null-safety guards and live preference refresh for QSBrightnessSlider  
- feat(SystemUI): integrate bottom QS brightness slider + brightness slider in QQS  
  
**canary-520**  
- fix(KeyguardMods): prevent duplicated carrier text hooks  
- feat(systemui): Integrate native High Brightness Flashlight with gesture support  
- fix(ui): route to update tab on new intent and sync navigation bar  
- fix(installer): flag for boot install when migrating from system app  
  
**canary-519**  
- fix(installer): install APK immediately during flash and support downgrades  
  
**canary-518**  
- refactor: migrate module structure to install as user app  
- feat(qs): upgrade Caffeine tile to LineageOS WakeLock & Countdown implementation  
- fix(qs): prevent R8 optimization from stripping Caffeine tile service  
  
**canary-517**  
- fix(magisk): optimize root grant scripts for KernelSU and APatch  
  
**canary-516**  
- refactor(qs): clean up Caffeine tile service and remove redundant fallback logic  
  
**canary-515**  
- fix(UpdateFragment): allow switching from stable to canary when canary has lower version code  
  
**canary-514**  
- Pull EasyUnlock fixes from PixelXpert-Next  
  
**canary-513**  
- feat(KeyGuardPinScrambler): fix Shuffle PIN for Compose Keyguard  
- fix(NotificationExpander): fix Notification Default Expansion on CP3A/CP41  
- fix(StatusbarGestures): fix Quick QS panel pulldown gesture on CP3A/CP41  
- fix(StatusIconTuner): fix hiding status bar icons  
- fix(StatusbarMods): resolve Network Traffic mid-right visibility issue  
- fix(StatusbarMods): support Android 17 Compose clock repositioning and formatting - Physically relocate the clock ComposeView on Android 17 during placeClock()   so center and right clock alignments take effect on Compose status bar. - Suppress AbstractComposeView.disposeComposition() during clock reparenting   via the isMovingClock flag, preventing Compose view disposal and crashes. - Restrict LayoutParams width modifications (WRAP_CONTENT on right,   MATCH_PARENT elsewhere) and disposal guards specifically to the Jetpack clock. - Cache the detected clock ComposeView (mJetpackClockView) to avoid accidentally   matching and moving non-clock views such as the battery ComposeView. - Strictly gate isJetpackClock by checking active hook attachment on   ClockInteractor.getClockTextFormatString(). - Force leading zeros on 24-hour clocks for Android 17 QPR2 (e.g., 0:xx -> 00:xx). - Add null-safety guards in findComposeView() and mStatusbarStartSide hierarchy   listeners to prevent NPEs and avoid confusing clock views with ongoing chips. Adapted from PixelXpert-Next commits: dbc8b20, aa5de64, b0bb57b, d2647f0, 4bfb1d6, 45375ac  
  
**canary-512**  
- fix(BatteryDataProvider): handle signature change of calculateChargingSpeed in Android 17 QPR  
- fix(KeyguardMods): correct ReflectionConsumer type for multi-method hooks  
- fix(NetworkTraffic): initialize totalTxBytes in update() to prevent a bogus upload speed on first tick after attach.  
- fix(NetworkTraffic): prevent handler freeze and massive speed spikes  
  
**canary-511**  
- feat(qs): add Caffeine quick settings tile for screen timeout  
  
**canary-510**  
- [TEMP]fix(MagiskModBase): restart Pixel Launcher on boot to fix unhooked LSPosed mods  
- fix(ScreenOffKeys): fix double-tap power gesture conflict with system Wallet/Camera settings  
  
**canary-509**  
- fix(ScreenOffKeys): support Wallet double-tap gesture & prevent reverting to Camera  
- ADD some features from PixelXpertNext project  
  
**canary-508**  
- fix(StatusbarMods): restore ongoing activity chip to bottom notification row  
  
**canary-507**  
- feat(StatusbarMods): add slider preference for double-row clock start offset  
- dialer: RecordingMessage: suppress call-recording and call-notes announcements via targeted resources and TTS  
- fix(StatusbarMods): do not reposition 'Ongoing Chip' on Compose clock  
- fix(StatusbarMods): use system clock seconds setting from SysUI Tuner if show seconds is enabled  
- fix(StatusbarMods): implement Android 17 ClockInteractor hook to support custom clock formats  
- magisk: enforce sepolicy whitelist and strip rules on KernelSU/APatch  
- service.sh: restart SystemUI after boot complete to allow LSPosed to hook  
  
**canary-506**  
- fix(xposed): make runningMods thread-safe and guard preference dispatching  
- fix(ScreenGestures): fix lockscreen double tap to sleep gesture support on Android 17 QPR1+  
- fix(flashlight, gestures): resolve background camera restrictions and power wake detection  
  
**canary-505**  
- Merge fixes for statubar no cutout featureset from Mygod  
- Fix(xposed): guard WmDisplayCutout reflection to system_server only  
  
**canary-504**  
- Fix(xposed): clean up target scope to fix boot hangs and duplicate hooks - Remove 'android' from META-INF/xposed/scope.list to prevent duplicate   onPackageReady invocations and ModPack instantiation in system_server.  
  
**canary-503**  
- Fix(ui): resolve full reboot execution and false unactivated popup  
- fix(xposed): add system framework to LibXposed scope list  
- Fix(splash): resolve double splash screen post-reboot  
- SettingsActivity: Reset system_restart_pending flag on dialog dismissal  
- Fix(magisk): live patch SELinux policy and improve root grant UID parsing  
- Add support for Android Canary  
  
**canary-502**  
- refactor(dialer)> clean up and streamline RecordingMessage modpack  
- Fix(dialer)> remove Call Notes announcement and prevent countdown hang on Android 17  
  
**canary-501**  
- Fix(systemui)> correct clipboard overlay smart actions hook  
  
**canary-500**  
- Update community links to reflect back to pixelxpert-Fork project * This avoids confusion so that original devs don't get spammed  
- fix NetworkTraffic view disappearing  
- Rebrand to PixelXpert-Fork  
- Manually add sepolicy.rule for magisk installation  
  
**canary-499**  
- Reverted some unintentional changes  
  
**canary-498**  
- fixed compatibility with official LSposed. (For reasons unknown to me, they prefer to block remote activation. So, from now on, no automated activation for you: do it yourself. Do let me know if you managed to understand their mindset)  
  
**canary-497**  
- Fixed PX boot-looping in certain conditions  
  
**canary-496**  
- A17qpr1b4: Fixed icon transparency (I couldn't make a fix, but Gemini could!)  
  
**canary-495**  
- A17QPR1b3: Fixed statusbar gestures  
- A17QPR1b3: Fixed Screen gestures and related system UI crash  
- Added option to hide navigation bar insets (Thanks to eXtreames@Github)  
  
**canary-494**  
- A17b4 - Fixed physical button remap when screen is off  
  
**canary-493**  
- Fixing kill forground app (by pushing nexus launcher to work the way it should)  
  
**canary-492**  
- Temporary workaround for hooks page not able to connect to Xposed service (until they fix it)  
  
**canary-491**  
- testing the new canary buildscript - no module changes  
  
**canary-490**  
- A17b3: fixed auto sleep on face-up mode  
  
**canary-489**  
- Fixed muting the screenshot sound  
- Statusbar long press to switch between app profiles no longer triggers QS  
  
**canary-488**  
- IMPORTANT NOTICE: This build will only run on the newest Lsposed API (Api 101). If you are not running the newest Lsposed module, this canary version will NOT work on your device  
- A17b3: Fixed taskbar  
- Migration to the new lsposed service for module activation  
- (initial) migration to the new LSposed api 100  
  
**canary-487**  
- A17b1: (emergency workaround) Fixed soft reboot when making calls  
  
**canary-486**  
- A16qpr3b2 - Fixed volume tile slider  
- A16qpr3b2 - Fixed quick qs pull-up  
- A16qpr3b1 - Fixed a bug in taskbar  
  
**canary-485**  
- A16qpr3b1 - Fixed taskbar in recents mode  
  
**canary-484**  
- Improved notification collapse/expand buttons + fixed colors  
  
**canary-483**  
- A16QPR3b1 - Adopted the new flashlight tile to PX  
  
**canary-482**  
- A16QPR3b1 - fixed volume tile long press  
  
**canary-481**  
- A16QPR3b1 - fixed easyUnlock  
- A16QPR3b1 - fixed module not recognizing qpr3  
  
**canary-480**  
- A16QPR3b1 - fixed network traffic on statusbar  
- A16QPR3b1 - fixed notification expand/collapse buttons  
- A16QPR3b1 - fixed sysui crash on flashlight change  
- A16QPR3b1 - fixed back gesture detection  
  
**canary-479**  
- A16QRP2: Fixed navigation pill mods  
  
**canary-478**  
- A16QPR2b3: Fixed System crash while long-pressing the qs clock  
  
**canary-477**  
- A16QPR2b3: Fixed muting the screenshot sound  
- A16QPR2b3: Fixed depth effect on wallpaper  
  
**canary-476**  
- A16QPR2b3: Fixed hiding the mobile roaming indicator  
- Portable hotspot: added option to bypass limitations in unsupported regions  
  
**canary-475**  
- A16QPR2b3: Fixed taskbar in recent mode  
  
**canary-474**  
- [Phone & Dialer] Added option to force-enable VoLTE/NR in unsupported regions  
  
**canary-473**  
- A16QPR2b3: fixed hiding the privacy chips  
- A16QPR2b3: fixed volume tile  
- A16QPR2b3: fixed leveled FlashlightTile and related system crashes  
  
**canary-472**  
- A16QPR2b3: fixed fingerprint icon colors on lockscreen  
  
**canary-471**  
- A16QPR2b2: fixed navigation gestures  
  
**canary-470**  
- A16qpr2b2: Fixed navigation gestures  
  
**canary-469**  
- FlashlightTile icon now shows the current level  
  
**canary-468**  
- VolumeTile: volume icon now shows the value  
  
**canary-467**  
- Volume tile now supports BT audio  
  
**canary-466**  
- A16QPR2b1: fixed screenshot from secure content  
  
**canary-465**  
- A16QPR2b1: fixed taskbar and removed deprecated features  
- A16QPR2b1: leaving themed icon generation to the built-in mechanism  
- A16QPR2b1: fixed notification icon logcat errors  
- Fixed a boot time error  
  
**canary-464**  
- A16qpr1b3: Fixed taskbar height option  
- A16qpr1b3: Fixed battery data provider  
  
**canary-463**  
- Fixed an internal error  
  
**canary-462**  
- Fixed framework modpacks not loading in 461  
  
**canary-461**  
- Show FAB for pending actions when necessary  
  
**canary-460**  
- Fixed hiding lockscreen customization pill  
  
**canary-459**  
- A16QPR1: fixed the broken custom navigation gestures  
  
**canary-458**  
- slider tiles: bugfix  
  
**canary-457**  
- updated volume/flash tiles to modern tiles  
  
**canary-456**  
- 16qpr1b2: Fixed statusbar notification icons  
- 16qpr1b2: fixed power longpress  
- Fixed ongoing activity chip's location  
  
**canary-455**  
- Themed icon generator is added back (Theming section)  
- Added auto optimization feature after system updates  
  
**canary-454**  
- Fixed flashlight fade effect when level customization is disabled  
  
**canary-453**  
- Fixed double tap to wake  
  
**canary-452**  
- A16QPR1b1: Incompatible options were removed  
- Media volume tile now is adjusted through longpress  
- Added option to adjust flashlight with longpress on the tile  
  
**canary-451**  
- A16qpr1b1: wallpaper depth effect now works with all clock styles  
  
**canary-450**  
- A16qpr1b1: Fixed wallpaper depth effect bugs  
  
**canary-449**  
- A16qpr1b1: Fixed depth effect on lockscreen wallpaper  
  
**canary-448**  
- Fixed Statusbar Mods, excluding battery icon  
- A16qpr1b1: Fixed heads-up notification timer  
- Fixed showing security input on device wake  
- Fixed notification expand/collapse button placement and color  
- Fixed systemui crash on certain preferences  
  
**canary-447**  
- CAUTION: STARING THIS CANARY RELEASE, ANDROID VERSIONS PRIOR TO 16-QPR1 ARE NOT SUPPORTED ANYMORE. IF YOU ARE ON OLDER ANDROID VERSIONS, USE OLDER CANARY VERSIONS OR APPROPRIATE STABLE VERSIONS  
- A16qpr1b1: Fixed keyguard text appearance  
- A16qpr1b1: 1. Fixed quick settings quick pull down/up 2. Fixed statusbar longpress profile switch  
- A16qpr1b1: Fixed double tap to sleep  
- Update minimum SDK to API 36 (Android 16)  
- A16qpr1b1: 1. dropped support for vertical tile layout 2. dropped support for QQS tile count 3. dropped support for QS haptic feedback mod 4. fixed tile column/row/label mods  
- A16qpr1b1: Fixed notification expand buttons  
  
**canary-446**  
- A15+: lockscreen flashlight shortcut now follows the global flashlight brightness value  
- Added option to enable flashlight on/off fade effect  
  
**canary-445**  
- A16b4: Fixed "kill foreground app" feature  
  
**canary-444**  
- A16b4: Fixed lockscreen text  
  
**canary-443**  
- A16b4: fixed taskbar mods  
  
**canary-442**  
- App menu now matches the upcoming Google style  
- A16b4: Fixed forced themed icons  
  
**canary-441**  
- Added option to show "All apps" button on the taskbar, show/hide taskbar on home page, and show recent icons on the default taskbar (Thanks to matejdro@Github)  
- Add support for KernelSU Next  
  
**canary-440**  
- A16b3: Fixed launcher mods  
  
**canary-439**  
- Fixed crash caused by range slider preference  
  
**canary-438**  
- App UI updated to match the upcoming Google style  
- A16b3: QS light theme: fixed footer  
- A16b3: fixed heads-up notifications  
  
**canary-437**  
- A15QPR2 + A16: Fixed re-ordering mod for 3-button navbar  
  
**canary-436**  
- Added option to choose which system icons to show on statusbar / QS / lockscreen  
- A15QPR2 + A16: Fixed swipe up to FC  
  
**canary-435**  
- Fixed app crash in certain situations  
  
**canary-434**  
- A16: Fixed taskbar in recents mode  
  
**canary-433**  
- A16: Fixed launcher themed icons getting re-themed  
  
**canary-432**  
- A16: Fixed auto-generated themed icons  
  
**canary-431**  
- Themed icons toggle doesn't require manual reset anymore (Thanks to DrDisagree)  
- advanced power menu improved  
  
**canary-430**  
- advanced power menu  
  
**canary-429**  
- A16b1: Fixed keyguard mods  
  
**canary-428**  
- A15QPR2 + A16b1: Fixed taskbar in recents mode  
  
**canary-427**  
- A15QPR2b3: compatible  
  
**canary-426**  
- QS sliding tiles internal redesign  
  
**canary-425**  
- Fixed a flashlight tile appearance bug  
  
**canary-424**  
- improved dashed circle battery drawable colors  
- Fixed in-call vibration mods  
  
**canary-423**  
- QS Tile vertical layout: fixed the scroll bug  
  
**canary-422**  
- Fixed systemUI crash with certain battery icon setups  
  
**canary-421**  
- improved hiding the privacy icons  
  
**canary-420**  
- Battery icons: bugfix  
  
**canary-419**  
- Battery Icons now support charging limits of A15 and later  
  
**canary-418**  
- Fixed fingerprint icon transparency, broken since canary 41x  
  
**canary-417**  
- A15QPR1 stable: fixed disabling screenshot sound  
  
**canary-416**  
- Taskbar in normal mode now shows all apps button  
  
**canary-415**  
- QS Light theme: fixed icon colors during/after longpress  
  
**canary-414**  
- A15QPR2 & A16: Fixed hiding privacy indicators  
  
**canary-413**  
- A15QPR2 & A16: Fixed hiding privacy indicators  
- Fixed random preferences shown on the app  
  
**canary-412**  
- A15QPR2B2: Fixed recents taskbar  
- Fixed light theme since canary 411  
  
**canary-411**  
- UI updates  
  
**canary-410**  
- Fixed 'sleep on flat surface' unintentional sleeps  
  
**canary-409**  
- Improved the 'sleep on flat surface' feature  
  
**canary-408**  
- Added option to sleep when put on flat surface (Misc)  
  
**canary-407**  
- Added option to show volume level percentage while adjusting them  
- A15: Fixed taskbar in landscape mode  
  
**canary-406**  
- Added search to icons page  
- Improved the iconpack apply logic  
  
**canary-405**  
- Added option (theming section) to modify system icons via "Icon Pack"s. Most of the credit goes to @DHD2280 and @Mahmud0808.  
  
**canary-404**  
- A15QPR2b1: Fixed navigation bar mods  
  
**canary-403**  
- A15QPR2b1: Fixed screenshot mods  
  
**canary-402**  
- A15QPR2b1: Fixed systemUI crash  
  
**canary-401**  
- Fixed taskbar not getting disabled on tablets  
- Improved installation process on KSU  
  
**canary-400**  
- A15QPR1B3: fixed taskbar  
  
**canary-399**  
- A15QPR1B3: basic compatibility  
  
**canary-398**  
- Pytorch AI model: fixed model not working on canary releases  
  
**canary-397**  
- Pytorch AI model: bugfix  
  
**canary-396**  
- Improved the AI model download process  
  
**canary-395**  
- Added a second AI model to wallpaper depth effect  
  
**canary-394**  
- Battery bar: fixed charging animation opacity  
- A15: Fixed increased brightness slider margins  
  
**canary-393**  
- Added charging animation option to the battery bar (Thanks to: OnePlus Customizer dev: @DHD2280)  
  
**canary-392**  
- PX App UI redesign - bugfix  
  
**canary-391**  
- PX App UI redesign (by DrDisagree)  
  
**canary-390**  
- Wallpaper depth effect: remade (no change in use experience in expected)  
  
**canary-389**  
- Fixed wallpaper depth effect - broken in last canary  
  
**canary-388**  
- Build optimization  
  
**canary-387**  
- Improved app startup duration  
  
**canary-386**  
- A15QPR1B2: Compatibility with new settings app  
  
**canary-385**  
- A15QPR1B2: Wallpaper depth effect bugfix  
  
**canary-384**  
- A15QPR1B2: Fixed wallpaper depth effect  
  
**canary-383**  
- Minor bugfix  
  
**canary-382**  
- A15QPR1B2: Fixed lockscreen shortcuts transparency  
  
**canary-381**  
- A15QPR1B2: Fixed Lockscreen mods - bottom shortcut transparency will probably be a "wont fix"  
- A15QPR1B2: Fixed screenshot mods  
- A15: fixed app profile switch tile  
  
**canary-380**  
- A15QPR1B1: Fixed taskbar in recents mode  
- A15QPR1B1: Fixed navigation bar mods  
  
**canary-379**  
- Added support for Hijri calendar (thanks to @forabi)  
  
**canary-378**  
- VoLTE - VoWifi: Fixed random icon showup when not even enabled  
  
**canary-377**  
- VoLTE - VoWiFi icon update (again)  
  
**canary-376**  
- VoLTE - VoWiFi icon update  
  
**canary-375**  
- A15b4: Fixed QS light theme  
- A15b4: Fixed QS column count not getting applied  
- A15b4: Fixed additional statusbar icons causing system crash  
  
**canary-374**  
- Added option to control torch level via volume keys  
  
**canary-373**  
- monochrome icon generator: bugfix  
- Keygyard wallpaper dim now respects bedtime mode  
  
**canary-372**  
- Wallpaper depth effect: fixed unwanted transparency on main subject  
- Fixed keyguard wallpaper dim  
  
**canary-371**  
- A15beta3: Fixed transparent fingerprint color  
  
**canary-370**  
- A15beta3: screenshot error when sound is disabled  
- A15beta3: fixed forced monochrome icons bug  
  
**canary-369**  
- A15beta3: fixed forced monochrome icons  
  
**canary-368**  
- A15beta3: fixed a bootloop caused by statusbar mods  
- A15beta3: fixed QS light theme  
- A15beta3: fixed multi row statusbar - system icons  
  
**canary-367**  
- physical buttons remap: bugfix  
  
**canary-366**  
- A14QPR2+: Fixed statusbar system icons multi row  
- physical button gestures improved  
- physical button gestures: bug fix  
  
**canary-365**  
- physical button gestures: improvement and bug fix  
  
**canary-364**  
- Fixed notification icon count limit. The setting might (... will) not work on older android versions anymore  
  
**canary-363**  
- Added option to remap physical buttons to custom actions  
  
**canary-362**  
- Adaptive brightness shortcut placement improved  
  
**canary-361**  
- Added option to add adaptive brightness shortcut to QS panel  
- Depth wallpaper effect: compatibility with custom lockscreen dim values  
  
**canary-360**  
- Double tap to sleep: fixed QS getting randomly stuck on the screen  
- Double tap to sleep: fixed QS getting stuck on the screen  
  
**canary-359**  
- A15B2: Fixed transparent fingerprint icon  
- Volume tile: fixed slide resulting in mute  
  
**canary-358**  
- A15B2: Fixed flashlight and volume sliding tiles  
  
**canary-357**  
- A15B2: Fixed various color issues  
- A15B2: Fixed battery icon styles  
- A15B2: Fixed notification icon container  
  
**canary-356**  
- Now supporting for KernelSU  
  
**canary-355**  
- Removed spam from Chinese Traditional translation  
  
**canary-354**  
- Added option to enable wallpaper depth effect on AOD  
  
**canary-353**  
- Depth wallpaper improvements  
- Added option to fix wifi hotspot in certain conditions  
  
**canary-352**  
- Depth wallpaper bug fixes  
  
**canary-351**  
- Added: option to remove PixelXpert shortcut from phone settings  
  
**canary-350**  
- Experimental: unlocked depth wallpaper for Android 13  
  
**canary-349**  
- A15ap31: Fixed forced themed icons on pixel launcher  
  
**canary-348**  
- Depth Wallpaper: bugfixes and performance improvement  
  
**canary-347**  
- Depth wallpaper: fixed screen obstruction during HUN  
  
**canary-346**  
- Depth wallpaper: fixed subject misalignment  
  
**canary-345**  
- Depth wallpaper: bug fixes  
  
**canary-344**  
- Added option to enable depth effect on lockscreen wallpaper  
  
**canary-343**  
- A14ap21: Fixed Easy Unlock  
- A14ap21: Fixed QS panel mods  
  
**canary-342**  
- This release is brought to you by: aaronjamt and DHD2280  
- Added option to indicate power saving on battery bar  
- Added option to completely hide the fingerprint icon from lockscreen  
  
**canary-341**  
- Happy Nowruz!  
- Network monitor: added bit/s to options  
- Refined leveled flashlight tile  
  
**canary-340**  
- A14a21b2 & A15: Fixed system crash when adjusting volume  
  
**canary-339**  
- A14ap21b2: Fixed QS Tile label sizes  
- A14ap21b2: Fixed NotificationExpander  
  
**canary-338**  
- Added March 2024's abnormal build number to support list  
- improved root service operations  
  
**canary-337**  
- Fixed power saving mode not reflecting immediately on battery icon  
  
**canary-336**  
- Fixed app FC when toggling NTP  
  
**canary-335**  
- Added option to enable periodical NTP time sync  
  
**canary-334**  
- Modified Volte/VoWifi icons and fixed padding  
- A14ap21: Improved screenshot sound mute  
  
**canary-333**  
- A14ap21: Fixed hide roaming indicator  
  
**canary-332**  
- Fixed compatibility issues with A14 Feb2024 - hopefully  
- Kill foreground app gesture now goes to home screen  
  
**canary-331**  
- A14ap21: SystemUI crashes  
- A14ap21: Fixed lockscreen mods  
  
**canary-330**  
- Fixed power long press torch not togging flashlight in some situations  
  
**canary-329**  
- Improved colored battery percentage  
  
**canary-328**  
- Added option to show change battery percentage text while charging  
  
**canary-327**  
- Don't scale battery icon if not required / a bit of compatibility with other battery icon mods  
  
**canary-326**  
- Fixed alternative themed icon  
  
**canary-325**  
- [Experiment] Fixed battery icon unwanted resize  
  
**canary-324**  
- Updated all sliders in the app  
  
**canary-323**  
- A14: Fixed lockscreen "toggle" shortcuts not changing colors  
- Behavior change: long-press on power button to toggle torch now turns off the flashlight even if the screen is on  
  
**canary-322**  
- A14 ap11b3: Fixed heads-up notification duration  
  
**canary-321**  
- fixed occasional statusbar layout glitches (agian!)  
  
**canary-320**  
- fixed occasional statusbar layout glitches  
  
**canary-319**  
- battery icon on QS: when charging, click will show charging info dialog  
- Relocated QS charging info to avoid touch conflicts  
  
**canary-318**  
- A14ap11: Fixed heads-up notification duration  
- A14ap11: Fixed keyguard wallpaper dim  
  
**canary-317**  
- Happy 2024 everyone!  
- Fixed heads-up notification icon not shown correctly  
  
**canary-316**  
- Fixed QS footer actions layout margins  
  
**canary-315**  
- A14ap11: Fixed hiding the mobile roaming indicator  
- A14: Improved QS pull up/down  
- Added option to show charging information on QS footer  
- BootLoopProtector: increased bootloop measurement from 40s to 60s  
- A14: Improved QS pull-up/down swipe gesture detection  
  
**canary-314**  
- A14: Added option to close QS with a single swipe  
  
**canary-313**  
- Added option to set notification's default expansion state  
  
**canary-312**  
- A14ap11b2: Fixed lockscreen dts  
  
**canary-311**  
- Added option to force AOD while charging  
- Added option to force AOD while charging  
  
**canary-310**  
- A14ap11b2: Fixed light QS theme  
- Return of Hide Navbar  
- Fixed network monitor opacity not applied correctly  
  
**canary-309**  
- Resolved app startup crashes on certain devices  
- Improved lockscreen carrier text mod  
  
**canary-307**  
- Long-press on settings icon to launch PixelXpert now replaced with an app shortcut in settings page  
- A14: Cloned apps page: added option to remove the clone profile  
- A14: Cloned apps: don't show cloned system apps in the app list  
- Improved transparent fingerprint indicator mod  
- Improved transparent fingerprint indicator mod  
  
**canary-306**  
- Added option to disable the display resolution mod  
- Reduced unnecessary logs  
- A14ap11: QS light theme: fixed white signal icons after airplane mode  
  
**canary-305**  
- A14: Fixed systemUI crash while changing battery styles  
  
**canary-304**  
- A14ap11: Long-press on QS settings icon will not open PX app anymore  
- A14ap11: QS light theme: supporting material3 UI  
- A14: improved transparent fingerprint icon  
  
**canary-303**  
- A14ap11: fixed white signal icons on QS light theme  
  
**canary-302**  
- A14ap11: Fixed statusbar multi-row system icons  
- A14ap11: QS light theme improvement  
  
**canary-301**  
- Fixed pref reset after reboot  
  
**canary-300**  
- A14ap11: Fixed easy unlock  
  
**canary-299**  
- A14ap11: Fixed mute screenshot sound  
- A14ap11: Fixed flashlight tile level indicator  
- A14ap11: Fixed QS settings longpress action  
- A14ap11: Fixed QS light theme  
  
**canary-298**  
- A14ap11: Fixed QS clock/calendar/battery click actions  
- A14ap11: Fixed notification Expand/Collapse buttons  
- A14ap11: Fixed BrightnessSlider causing systemUI crash  
- A14ap11: Fixed volume tile causing systemUI crash  
  
**canary-297**  
- app: fixed unrelated preferences change together
  
**canary-296**  
- fixed canary 295 build fail
  
**canary-295**  
- QS light theme footer shape size correction
  
**canary-294**  
- Recents taskbar now shows suggested apps if there's no recent app to show  
- New language: Arabic (You can contribute to translations on: https://crowdin.com/project/aospmods)  
  
**canary-293**  
- A14: Added option to disable lockscreen customization pill  
  
**canary-292**  
- UI Improvement  
- removed the remaining "reduce keyboard space" option from the app  
- A14QPR1: Fixed taskbar (Note: Activating the taskbar with this release will trigger "tablet mode" on pixel launcher)  
- New language: Hungarian! (translate your language via: https://crowdin.com/project/aospmods)  
  
**canary-291**  
- Added option to disable dismissing the ongoing notifications (A14+)  
- A14: Fixed lockscreen customization button showing up during lockscreen double-tap-torch  
- Moved translations to crowdin  
  
**canary-290**  
- Introducing Pixel Xpert! From the beginning, AOSPMods was designed using AOSP source code, with Pixel phones in mind. But the name was confusing to many people running AOSP based custom roms. So, in favor of more clarity, we've decided to rename to module to Pixel Xpert Also, since we are not maintaining the fonts and overlays which were part of "Full Package", they are now removed from the module permanently.  
  
**canary-289**  
- Fixed in-call vibration while a bluetooth device is connected  
- A14: Fixed QS flashing when switching dark theme while QS light theme is disabled  
  
**canary-288**  
- A14QPR1: Fixed double system icons  
  
**canary-287**  
- Fixed kill foreground app / recents taskbar  
  
**canary-286**  
- Fixed in-call vibration functions  
- Compatibility with Lsposed 1.9.2  
- A14QPR1: Fixed combined signal icons  
- Fixed update notifications not shown properly  
  
**canary-285**  
- Experimental - A14QPR1 compatibility  
- A14QPR1: Experimental - Fixed QS light theme  
- A14QPR1: fixed QQS BrightnessSlider  
- A14QPR1: Fixed Taskbar in recents mode  
- A14QPR1: Fixed kill foreground app  
  
**canary-284**  
- App: AOSPMods settings redesigned  
- Added option to automatically check for updates  
- Fixed wrong app name shown after update  
- App menu revised  
  
**canary-283**  
- Fixed wifi SSID not updating on wifi change  
- Fixed lockscreen clock area text random disappearance  
  
**canary-282**  
- Fixed app loading issues from canary 281  
  
**canary-281**  
- Connected packages: better diagnosis / added options to help with lsposed activation  
- root-required actions restructured: root requirement for AOSPMods app only - KernelSU support  
  
**canary-280**  
- Added menu item to diagnose correct setup  
- Tap to show ambient display improvement  
  
**canary-278**  
- Added options to show ambient display (on tap / pickup) when the screen is off  
  
**canary-277**  
- (Experimental) Compatibility with latest Lsposed canary versions  
  
**canary-276**  
- Changed power menu light theme method  
- A14 lockscreen clocks: improved custom text padding with clock  
- A14B5: Fixed combined signal icons not working on boot  
  
**canary-275**  
- Added search in the app. (Shout out to DrDisagree@Telegram / Mahmud0808@Github)  
  
**canary-274**  
- Fixed unrestricted screenshot for work profile  
  
**canary-273**  
- Fixed QQS BrightnessSlider not loading on some A13 devices  
  
**canary-272**  
- A14: Fixed kill foreground app function - Compatibility with A13 not tested yet  
  
**canary-271**  
- Fixed navigation gestures not working in recent canaries  
- Work/Clone apps: added options to quickly switch between the profiles  
- Performance improvement  
  
**canary-270**  
- Added option to screen-record from restricted content  
- performance improvement  
- now canary versions can also get updated through Magisk built-in updater  
  
**canary-269**  
- Fixed full version canary failing to install  
  
**canary-268**  
- Updated canary upload location to improve the download experience  
- improved module update script  
  
**canary-267**  
- edited string formatter instructions  
- Fixed lockscreen TV remote shortcut for the Google TV app 4.39  
- Fixed update fail notification not shown  
  
**canary-266**  
- Fixed Network statistics output error and code improvement  
  
**canary-265**  
- Network statistics refreshed (Misc->Network statistics options)  
- A14: Fixed app crash when update starts  
  
**canary-264**  
- Fixed taskbar in recents mode not launching certain icons  
- Performance improvement  
- fixed statusbar icons disappear randomly if temperature is shown on statusbar  
  
**canary-263**  
- Added option to auto-hide the taskbar (may not work on your device)  
- No taskbar mods if it's not turned on  
- Added option to separate Ringer/Notification volumes - Will not work on 13QPR2 and earlier  
- Combined unrestricted screenshot settings  
- A14: fixed battery bar / network monitor not hiding from lockscreen  
  
**canary-262**  
- Added temperature to customizable texts  
- Fixed combined signal icons causing system crash on some devices  
  
**canary-261**  
- A14: fixed charging chip background color when Light QS enabled  
- A14: fixed combined signal icons  
  
**canary-260**  
- Battery icons: added optional charging animation  
  
**canary-259**  
- Added option to mute the call recording announcement from Google phone  
- removed separate wifi/cell tile switch if device doesn't support it  
  
**canary-258**  
- Fixed call chip placement if multi-row statusbar enabled  
  
**canary-257**  
- [app] Removed incompatibility warning for A14  
- A14: Fixed show security input on device wake  
- [app] fixed QS section  
- A14 Beta 3+: removed lockscreen shortcuts - probably permanently  
  
**canary-256**  
- A14B3: Fixed forced themed icons behavior  
  
**canary-255**  
- A14B3: Fixed forced themed icons  
  
**canary-254**  
- A14B3: Fixed lockscreen mods - Part 1  
- A14B3: Fixed Statusbar mods  
- A14: Fixed screen-off button mods  
  
**canary-253**  
- lockscreen shortcuts: Added QR code scanner  
- fixed custom lockscreen shortcuts not hiding on AOD  
  
**canary-252**  
- A14 only: App cloning enabled (available under settings/apps/cloned apps) (shout out to Mishaal Rahman for sharing the details)  
  
**canary-251**  
- A14 only: Added option to auto-generate themed icons (shout out to Mishaal Rahman for sharing the details)  
  
**canary-250**  
- Fixed updater, broken since canary-248 (If you are on canary 248 or 249, you will have to update to canary-250+ manually)  
  
**canary-249**  
- Added option to disable the unlock hint animation (Lockscreen)  
- QS light theme optimizations  
  
**canary-248**  
- A14: Fixed QQS BrightnessSlider  
  
**canary-247**  
- A14: Fixed unrestricted screenshot  
- A14: fixed back gesture mods  
  
**canary-246**  
- Added VoWiFi icon to StatusbarMods. Thanks to @huajijam for code contribution  
  
**canary-245**  
- A14: Fixed camera lockscreen shortcut  
- A14: fixed hiding roaming indicators  
- A14: Fixed hiding the privacy indicators  
- A14: Fixed quick QS pulldown  
  
**canary-244**  
- Added portable hotspot mods  
- A14 beta 2: fixed battery icons  
  
**canary-243**  
- A14: Fixed battery icons  
- Added Hindi translation  
  
**canary-242**  
- 13QPR3: QS quick pulldown now responds to swipe down only  
- 13QPR3: Fixed showing security input on device wake  
  
**canary-241**  
- 13QPR3Beta3: Fixed hiding privacy chips  
- 13QPR3: Fixed taskbar size  
- Fixed VoLTE icon appearance glitches  
- Fixed VoLTE icon appearance glitches  
  
**canary-240**  
- 13QPR3: Fixed VoLTE icon appearance  
- Changed keyguard pin shuffle behavior  
- Fixed QS pulldown bug appeared a few canaries ago  
  
**canary-239**  
- Fixed lockscreen carrier text hiding when not supposed to  
- 13QPR3: Fixed hiding ongoing privacy chips  
  
**canary-238**  
- Refreshed UI based on material 3! Shout out to Iconify dev Mahmud0808@Github for "personally" applying iconify UI to AOSPMods  
  
**canary-237**  
- Added option to change app icon to "always themed"  
- 13QPR3: Fixed screenshot mods  
  
**canary-236**  
- 13QPR3: Fixed easy-unlock  
- Fixed QQS brightness slider, broken in canary 235  
- 13QPR1, 13QPR2: Fixed QS Quick pulldown, broken in canary 235  
  
**canary-235**  
- 13QPR3: Fixed QQS brightness slider  
  
**canary-234**  
- 13QPR3: Fixed taskbar  
- 13QPR3: Fixed QS quick pulldown  
- 13QPR3: Fixed statusbar double tap sleep  
- 13QPR3: Fixed double tap actions on lockscreen  
  
**canary-233**  
- 13QPR3: Fixed QS header shortcuts  
- 13QPR3: Fixed light QS theme  
  
**canary-232**  
- Fixed brightness slider's animation  
- Fixed custom battery icon randomly not appearing immediately after restart  
  
**canary-231**  
- Added QQS BrightnessSlider for A13-QPR2  
- Fixed wifi & mobile data tiles not appearing on QS  
  
**canary-230**  
- Vibrations don't rely on "media" vibration settings anymore: Shifted to notification, touch and accessibility vibration settings  
  
**canary-229**  
- gestural navigation: improved back gesture  
- Improved QS light theme tile color application  
  
**canary-228**  
- Screenshot delay reduced substantially  
- Fixed screenshot crash in canary 227  
  
**canary-227**  
- Taskbar no longer triggers tablet UI on pixel launcher (Idea from AndrewCPU@github)  
  
**canary-226**  
- Missing the old "combined signal icons"? don't!  
  
**canary-225**  
- Removed QQS Brightness option on QPR2 roms  
  
**canary-224**  
- Package Manager mods auto-disable after 5 minutes (and upon restart)  
  
**canary-223**  
- Fixed QS panel text color issues when switching dark theme  
  
**canary-222**  
- Fixed hold power flashlight  
  
**canary-221**  
- Fixed long press for torch  
  
**canary-220**  
- (Experimental) Fixed flashlight mods causing crash on some roms.  
  
**canary-219**  
- Added media volume QS tile  
  
**canary-218**  
- fixed possible app crash in certain conditions  
- PackageManager signature check: only for user apps  
  
**canary-217**  
- pixel launcher: dynamically themed AOSPMods icon  
  
**canary-216**  
- Fixed PackageManager mod soft-reboot for new app installs  
  
**canary-215**  
- Added PackageManager mods - options to allow package downgrade/signature bypass  
  
**canary-214**  
- Added Japanese translation  
- QPR2: Fixed click/longclick actions on QS clock/date/battery  
  
**canary-213**  
- Fixed double tap detection for 13 QPR1 that was broken since 212  
  
**canary-212**  
- Fixed fast 2-tap on quick settings while in lockscreen sending device to sleep  
- Fixed batterybar and network monitor still showing on lockscreen  
- QPR2 - Fixed lockscreen camera shortcut  
- QPR2 - Fixed QS light theme  
- QPR2 - Fixed QS settings longpress AOSPMods launcher  
  
**canary-211**  
- QPR2: fixed double statusbar (right side)  
- QPR2: QS quick pulldown  
- QPR2: fixed double tap to sleep  
- QPR2: Fixed double-tap torch compatibility  
  
**canary-210**  
- lockscreen shortcuts: Added Do not disturb  
  
**canary-209**  
- added incompatibility message  
  
**canary-208**  
- Double-tap torch: fixed flash not turning off in some situations  
  
**canary-207**  
- Added option to set longpress actions for lockscreen shortcuts  
  
**canary-206**  
- Added option to set different QS Tile numbers in portrait/landscape  
- Fixed statusbar size reverting to default in rare cases  
  
**canary-205**  
- Added TV remote to lockscreen shortcuts  
  
**canary-204**  
- Fixed(?) statusbar clock position after screen rotate  
  
**canary-203**  
- Add Hebrew translations by zz842  
- Fixed notification icons alignment on some devices  
  
**canary-202**  
- Preferences: migrated clock and network monitor DSB location to notification area multi row option  
  
**canary-201**  
- fixed brightness slider margins when located at bottom  
  
**canary-200**  
- Misc Fixes  
