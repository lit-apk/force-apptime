# Force AppTime

An Android app that enforces per-app daily usage limits.

For each tracked app, once today's usage exceeds its limit, a full-screen
"Time Exceeded" page pops on top of that app: Back is intercepted, so the
only way out is Home/Recents - and reopening the app re-blocks it. A
management page lets you pick which apps to limit, set/adjust/remove each
limit (with second precision), and see today's usage per app.

## How it works

```
UsageMonitorService (foreground service, poll in seconds)
        │
        ▼
UsageTracker ── UsageStatsManager stats + live UsageEvents
        │      (counts the currently-open app in real time)
        ▼
TimeLimitEnforcer ── exceeded? ──▶ BlockActivity (blocking page)
        │
        └── usage < limit ──▶ nothing (stay quiet)
```

- Usage and limits are stored in **seconds**; legacy millisecond limits
  migrate automatically on first read.
- The service is kept alive by three layers: `START_STICKY` (system restart
  after process death), `BootReceiver` (after reboot), and restart alarms
  scheduled in `onTaskRemoved` (fire even after the OEM's task remover kills
  the process on swipe-away). On MIUI/HyperOS, also enable Autostart and
  lock the app in Recents as the setup hints suggest.
- The exceeded alert is posted once per limit transition
  (`setOnlyAlertOnce` + a set-change guard), not on every poll.
- `BlockActivity` is launched from the background legally because the app
  holds `SYSTEM_ALERT_WINDOW`, which exempts it from background
  activity-launch restrictions.
- Two behavior flags are wired for future settings (both default false):
  - `TimeLimitEnforcer.statusNotificationEnabled` - periodic usage ticker notification
  - `BlockActivity.extendHintEnabled` - "extend today's limit" hint + button on the block page
- `UsageMonitorService.restartOnTaskRemoved` (default true, also reserved as a future
  setting) switches whether the service restarts itself after the app is removed
  from Recents.

## Setup steps (guided by "Continue Setup")

The main screen walks through everything that must be granted once:

1. **Device admin** - enables the app as a device administrator
2. **Usage access** - "Permit usage access" for Force AppTime only
   (lets it read system-wide usage; the limited apps need nothing)
3. **Notifications** (Android 13+)
4. **Battery: no restrictions** - exempts the app so the monitor is not
   killed in the background (on Xiaomi/Redmi/POCO: Battery saver -> No restrictions)
5. **Open new windows while running in the background** (Xiaomi/MIUI only) -
   MIUI/HyperOS gates background-launched activities behind its own per-app
   switch; on MIUI both this and the overlay permission are required
6. **Autostart** (Xiaomi/MIUI only, checked while the task-removal restart
   mode is on) - allows the restart alarms to relaunch the monitor; verified
   via the ROM's own hidden `OP_AUTO_START` AppOps constant, with a
   one-time acknowledgement fallback for ROMs that hide it
7. **Display over other apps** - required for the blocking page (on MIUI
   alongside step 5)

## Manage Limits page

- Search box filters by app name or package
- **Add** starts limiting an app, **DEL** removes it
- **Adjust** opens a dialog: preset chips (15m...8h) plus free-form input
  such as `1h 30m 45s`, `1h30m45s`, `1.5h`, `45s`, or a bare number
  (interpreted as minutes); minimum is 5s (the enforcement interval)
- Tapping a row shows that app's usage today (+ limit/remaining when tracked)

## Building

```
./gradlew assembleDebug        # APK at app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # unit tests
```

Requires an Android SDK (see `local.properties`) and a JDK (11+).

## Project layout

```
app/src/main/java/top/lighilit/force_apptime/
├── MainActivity.kt          setup wizard + status
├── AdminActivity.kt        Manage Limits page
├── BlockActivity.kt        full-screen "Time Exceeded" page
├── UsageMonitorService.kt  foreground service, 5s enforcement poll
├── UsageTracker.kt         limits storage + usage stats/events queries
├── TimeLimitEnforcer.kt    enforcement decisions + notifications
├── TimeUtil.kt             seconds parsing/formatting
├── BackgroundAccess.kt     battery-unrestricted request (Xiaomi-aware)
├── DeviceAdminReceiver.kt  device admin lifecycle
├── BootReceiver.kt         restarts monitoring after reboot
└── RestartReceiver.kt      restarts monitoring after task removal
```

minSdk 30 / targetSdk 36, Kotlin, plain Views (no UI framework), follows
system dark mode.
