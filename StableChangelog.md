**v6.1.4**
- **New Features**
  - Home Screen Double-Tap: Add a customizable double-tap gesture on the Pixel Launcher home screen with subtle vibration feedback (credits: PixelXpertNext)
  - Desktop Windowing: Add an option to hide the top app handle bar in desktop/windowed mode (credits: PixelXpertNext)
  - Recents "Clear All" Button: Redesign the button to match Pixel's native pill style, add an equal-width layout option, and show a warning if Pixel Launcher Enhanced is installed to avoid duplicate buttons (adapted from Pixel Launcher Enhanced / DrDisagree)

- **App & UI Improvements**
  - Reorganize settings into cleaner categories (Display, Power & flashlight, Sound & notifications, and Gestures & buttons) and remove obsolete Icon Packs (credits: PixelXpertNext)
  - Fix in-app language selection and add a "System default" option (credits: PixelXpertNext)
  - Polish the color picker dialog with better hex validation, clearer swatch borders, a reset button, and fix a bug where some custom colors could save as transparent

- **Performance & Smoothness**
  - Reduce lag and stutter when pulling down the Quick Settings panel
  - Speed up Always-On Display (AOD) and status bar notification icon updates, and prevent slowdown after module reloads

- **Status Bar & Quick Settings Fixes**
  - Fix Quick Settings tile title and subtitle text scaling (credits: PixelXpertNext)
  - Keep status bar height consistent in landscape, preserve stock rounded-corner padding when padding sliders are at default, and improve tablet, camera cutout, and right-to-left (RTL) layout handling
  - Fix layout glitches in double-row status bar mode, ongoing activity chips, and the "Hide Cutout" option
  - Make VoLTE and VoWiFi icons more reliable, and improve clock & network speed text shadow/outline effects and speed updates
  - Improve Always-On Display (AOD) notification icon limit spacing so custom icon counts don't clip or shrink unexpectedly

- **Other Fixes**
  - Fix a system freeze that could happen when using screen-off flashlight shortcuts (credits: PixelXpertNext)
  - Fix a crash when using the advanced power menu (credits: PixelXpertNext)
  - Fix navbar cursor keys getting stuck on screen and make sure they hide on the lock screen (credits: PixelXpertNext)
  - Fix status bar touch gestures not registering properly on newer Android builds (credits: PixelXpertNext)
  - Expand Hook Auditor checks to cover status bar, Quick Settings header, AOD, and screen height tweaks  
  
**v6.1.3**
- Defer power-key screen wake until single, long, or double-press gestures resolve to prevent screen flashes on screen-off remaps (credits: PixelXpertNext)
- Prevent remapped power button gestures from locking an already unlocked screen using `getMaxMultiPressCount` and `beganFromNonInteractive` (credits: PixelXpertNext)
- Fix Sleep on Flat Surface (`FaceDownDetector`) activation and add configurable standby timeout slider (credits: PixelXpertNext)
- Ensure first-pass status bar icon container measurement and immediate AOD relayout on bind

**v6.1.2**
- Fix notification icon limit on Always-On Display (AOD) and status bar, including overflow and scaling on Compose AOD containers (credits: PixelXpertNext)
- Fix duplicate VoLTE icons, prioritize VoWiFi when active, and enlarge VoLTE/VoWiFi icons to match Material 3 Expressive sizing (#27)
- Decouple ongoing activity chip from Compose clock and place it on the notifications row in double-row status bar mode (credits: PixelXpertNext)
- Fix right status bar clock placement and tighten Compose clock row spacing in double-row mode (credits: PixelXpertNext)
- Apply landscape Quick Settings header padding on Compose shade header
- Extend live Quick Settings layout refresh to Compose SceneContainer and Xposed hot reloads
- Make Xposed modpacks survive hot reloads and live-apply preferences without restarting SystemUI (credits: PixelXpertNext)
- Unify screen gestures and ambient tap hooks across legacy view hierarchy and Compose SceneContainer
- Restore SystemUiProxy binder recovery and prevent swallowed touches or input lag in Custom Navigation Gestures on Android 15+
- Restore secure-content screenshot capture on Android 16 QPR2 / Android 17 (credits: PixelXpertNext)
- Move CallVibrator to FrameworkModPack and remove obsolete Telecom server hooks (credits: PixelXpertNext)
- Fix Volume tile long-click action and update AlertSlider SystemUIDialog compatibility (credits: PixelXpertNext)
- Fix TaskbarActivator support for forced taskbar
- Add Android 16 QPR3 beta to build filters (credits: PixelXpertNext)
- Remove obsolete depth effect wallpaper and lock screen clock area custom text mods, along with unused MLKit, GMS, and PyTorch dependencies (credits: PixelXpertNext)

**v6.1.1**
- Refresh Quick Settings layout live on preference changes without restarting SystemUI
- Add customizable layout order for Quick Settings (reorder brightness slider, tiles, and media player)
- Add option to place media player on top of Quick Settings tiles
- Add brightness slider to compact Quick Settings (QQS) with smooth shade expansion transition
- Clip QQS brightness slider under translucent notifications when scrolling shade
- Wrap slot lambdas as ComposableLambda to harden Compose compatibility on modern Android builds
- Make tapping the battery icon in QS/QQS redirect to the Battery Usage page
- Make cursor navigation icons match navbar pill color dynamically across light and dark themes
- Clean up obsolete translation and CI workflows

**v6.1.0**
- Complete 100% Kotlin & Jetpack Compose app rewrite with LibXposed API 102 (credits: PixelXpertNext)
- Add cursor navigation keys in the navigation bar while the keyboard is open
- Add customizable Quick Settings footer build number with dynamic string formatting
- Restore legacy double-row status bar layout, bottom-row clock, text shadow, and custom colors
- Restore default status bar height in landscape orientation
- Add live gesture navigation overlay indicators when configuring gesture sweetspots
- Add keyboard space toggle under gesture navigation to collapse IME navigation bar
- Update auto-brightness, VoLTE, and VoWiFi icons to Material Symbols style
- Refresh Quick Settings brightness slider layout instantly without SystemUI restart
- Enable tap actions on Compose shade header clock and date
- Restrict post-boot restarts only to unhooked processes
- Clean up legacy KernelSU scopes and unused hook code(Remove kernelsu manager from lsposed pixelxpert scope)

**v6.0.4**
- Added a dedicated auto-brightness toggle button next to the Quick Settings brightness slider
- Separated status bar padding into independent portrait and landscape sliders with camera cutout protection
- Fixed pulldown transition glitches on the brightness slider and kept it full-width in landscape
- Streamlined module installer with automatic root setup and preserved settings on dirty flash
- Restored post-boot restart to ensure hooks load reliably on Android 17 QPR2 beta

**v6.0.3**
- feat(SystemUI): add bottom QS brightness slider and brightness slider in compact Quick Settings (QQS) (credit: PixelXpertNext)
- feat(SystemUI): integrate native High Brightness Flashlight with gesture support
- feat(qs): upgrade Caffeine tile with live countdown timer and native LineageOS wakelocks
- fix(CustomNavGestures): fix Pixel Launcher and navbar crashing/restarting on first swipe after boot
- fix(CustomNavGestures): restore custom navigation gestures (such as swipe up for screenshot) on Android 15+
- fix(SystemUtils): ensure user's original dark theme preference is properly restored after toggling
- fix(KeyguardMods): prevent duplicate hooks on lock screen carrier text
- refactor(installer): install PixelXpert directly as a user app during module flashing with downgrade support
- fix(installer): ensure seamless migration when updating from existing system app installs
- fix(magisk): optimize root permission granting scripts for KernelSU and APatch
- service.sh: drop post-boot restart of SystemUI, Launcher, and Dialer (fixed upstream in LSPosed v2.2.1)

**v6.0.2**
- fix(UpdateFragment): allow switching from stable to canary when canary has lower version code
- fix(EasyUnlock): securely disable Auto-Confirm PIN during FBE (Direct Boot)
- refactor(EasyUnlock): replace thread logic with native LockPatternUtils bypass
- feat(KeyGuardPinScrambler): fix Shuffle PIN for Compose Keyguard on Android 17
- fix(NotificationExpander): fix Notification Default Expansion on CP3A/CP41
- fix(StatusbarGestures): fix Quick QS panel pulldown gesture on CP3A/CP41
- fix(StatusIconTuner): fix hiding status bar icons
- fix(StatusbarMods): resolve Network Traffic mid-right visibility issue
- fix(StatusbarMods): support Android 17 Compose clock repositioning and formatting

**v6.0.1**
- feat(qs): add Caffeine quick settings tile for screen timeout
- fix(BatteryDataProvider): handle signature change of calculateChargingSpeed in Android 17 QPR
- fix(KeyguardMods): correct ReflectionConsumer type for multi-method hooks
- fix(NetworkTraffic): prevent handler freeze and massive speed spikes
- fix(NetworkTraffic): initialize totalTxBytes in update() to prevent a bogus upload speed on first tick after attach
- fix(ScreenOffKeys): fix double-tap power gesture conflict with system Wallet/Camera settings
- service.sh: restart Pixel Launcher and Google Dialer on boot to fix unhooked LSPosed mods

**v6.0.0**
- feat(AdbWifiPortPin): pin wireless ADB to a static port via internal TCP forwarder
- fix(ScreenGestures): use GO_TO_SLEEP_REASON_POWER_BUTTON to force immediate lock on double tap to sleep
- fix(StatusbarMods): implement Android 17 ClockInteractor hook to support custom clock formats and Gregorian date formatting ($G)
- fix(StatusbarMods): use system clock seconds setting from SysUI Tuner if show seconds is enabled on Compose clock
- feat(StatusbarMods): add slider preference for double-row clock start offset (0–40 dp)
- fix(StatusbarMods): restore ongoing activity chip to bottom notification row
- dialer: RecordingMessage: suppress call-recording and call-notes announcements via targeted resources and TTS
- magisk: enforce sepolicy whitelist and strip unsupported rules on KernelSU/APatch
- service.sh: restart SystemUI after boot complete to allow LSPosed to hook reliably
- {MagiskModBase,app}: add support for newer Android Canary and Beta build number formats
- fix(xposed): make runningMods thread-safe and guard preference dispatching
- fix(ScreenGestures): fix lockscreen double tap to sleep gesture support on Android 17 QPR1+
- fix(flashlight, gestures): resolve background camera restrictions and power wake detection
