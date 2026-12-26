# Technical notes

What was decided in the port, where it differs from the Capacitor plugins, and what is not verified. The method is the same
as in [`purchases-tauri`](https://github.com/org-408/purchases-tauri): keep the upstream API and native code, and replace
only the bridge.

## 1. What was ported from where

Upstream: `capawesome-team/capacitor-firebase` tags `@capacitor-firebase/analytics@8.6.0`,
`@capacitor-firebase/crashlytics@8.6.0` and `@capacitor-firebase/messaging@8.6.0` (commit `b6b63f20` for the first two; messaging
was ported on 2026-11-28 from the published 8.6.0 package), Apache-2.0.
8.7.0 followed in v0.1.2: its behaviour fixes were applied here (`setConsent` without `type`/`status`, `logEvent` parameters,
`setSessionTimeoutDuration` in seconds on Android, `setCustomKey` / `recordException` values, the `criticalAlert` log line). Its
restructuring into option and result classes was not taken over. On a Pixel 6a (41/41) and an iPhone (40/40) the tester passed,
including the new checks (2026-12-11). Not observed: the session timeout the SDK ends up with, and the recorded keys in the
Firebase console.
9.0.0 followed in v0.2.0 (2026-12-23), ported from the published packages (diff of 8.7.0 and 9.0.0). Taken over: Analytics
`setConsent` with one option per consent type (`ConsentType` is gone; unknown-on-mobile types are checked but not passed
on; the messages `At least one consent type must be provided.` and `The consent status must be GRANTED or DENIED.`),
Crashlytics `columnNumber` on a stack frame, the strict type check of `setCustomKey` values (Android strings; iOS all types,
with `value is invalid.`), the Web implementation of `log` / `recordException` (`firebase/crashlytics`, now an optional peer
like `firebase` in the other two), Messaging `isAvailable`, `register`, `unregister`, `completeNotification` and the
`registered` / `unregistered` events (Android `onRegistered` / `onUnregistered` of `MessagingService`; iOS the
`MessagingDelegate` methods), `deleteToken` / `subscribeToTopic` / `unsubscribeFromTopic` that now wait for the SDK on Android,
the `id` (`gcm.message_id`) of a silent push's `notificationReceived`, and the holding of its `fetchCompletionHandler` until
`completeNotification` (or 25 s; see `AppDelegateHooks`), and the new "not implemented" / "not available" messages.
**Not taken over** (they belong to Capacitor's bridge): the App Check plugin's `installProviderFactory` call, and the iOS screen
class fallback to the `CAPBridgeViewController` (a Tauri app has no such class; without `screenClassOverride` the SDK's own
class is used as before). The `#available(iOS 15.0, *)` check of `logTransaction` stays. Not run on a device or simulator.

| This repository (`crates/tauri-plugin-firebase-<name>/`) | Upstream (`packages/<name>/`)        | How                                                                                                      |
| -------------------------------------------------------- | ------------------------------------ | -------------------------------------------------------------------------------------------------------- |
| `guest-js/definitions.ts`                                | `src/definitions.ts`                 | **Unchanged** apart from a notice line and formatting (`apiParity` compares the method list with the published package)                          |
| `guest-js/web.ts`                                        | `src/web.ts`                         | Only the imports change (`WebPlugin` is `web-plugin.ts`, a copy of the part of Capacitor's it uses)      |
| `guest-js/index.ts`                                      | `src/index.ts`                       | `registerPlugin` becomes the Tauri commands (`invoke`); the web stand-in is loaded lazily as upstream    |
| `ios/Sources/*/Firebase<Name>*.swift`                    | `ios/Sources/*/*.swift`              | `CAPPluginCall` becomes `PluginCall` (a wrapper of Tauri's `Invoke`); `CAPPlugin` becomes `Plugin`       |
| `android/src/main/java/**`                               | `android/src/main/java/**`           | Same: `PluginCall`, `JSObject`, `JSArray` are small classes of the same behaviour on Tauri's `Invoke`    |
| `ios/Package.swift`, `android/build.gradle.kts`          | `Package.swift`, `android/build.gradle` | Tauri's package layout; the Firebase SDK versions are upstream's (`apiParity` and `follow-upstream` keep them) |
| `src/*.rs`, `build.rs`, `permissions/`                   | (Capacitor's bridge)                 | One Tauri command per method; its body only passes the call to the Swift / Java method of the same name  |

Files derived from upstream carry the upstream's copyright; see [NOTICE](../NOTICE). The installed Capacitor
packages in `node_modules` are the reference for the tests, so the repository does not vendor upstream sources.

## 2. Errors

Capacitor rejects with an `Error` that has the plugin's message and, for "not implemented" and "not available", `code`
`UNIMPLEMENTED` / `UNAVAILABLE`. Swift and Java reject through Tauri's own `reject(message, code)`; the Rust side passes
`{ code, message }` to the page, and `bridge.ts` turns it into `TauriFirebaseException`, an `Error` with `code`. These two
plugins never send `data`, so the marked-result detour that `purchases-tauri` needed (Tauri's Rust side keeps only `code` and
`message` of a rejection) is not needed here.

## 3. Callbacks and events

Analytics and Crashlytics have no listeners. Messaging has four events (`tokenReceived`, `notificationReceived`,
`notificationActionPerformed`, `apnsTokenReceived`). Capacitor's `addListener` becomes Tauri's `addPluginListener`: the page's
callback is a Tauri `Channel`; the Swift / Java plugin keeps the channels and sends each event to them. Details:

- The commands are `register_listener` and `remove_listener` (Tauri's names, which `addPluginListener` calls). Rust passes the
  channel on as a typed `Channel` argument (the generic "pass the page's JSON through" does not carry a channel).
- On the native side they are called `registerEventListener` / `removeEventListener`. Tauri's own `registerListener` is
  internal to its Swift `Plugin` class and cannot be replaced from a plugin, and the plugin needs its own list of channels
  to hold events back (next point). Android uses the same names for symmetry.
- `retainUntilConsumed`: Capacitor keeps an event that arrives while nobody listens, and delivers it to the first listener.
  A token or a message often comes before the page has registered, so the plugin does the same.
- `removeAllListeners` lives in TypeScript (it unregisters the channels this page registered).

## 4. Where it runs

Rust injects `window.__TAURI_FIREBASE_ANALYTICS__ = { platform }` (`..._CRASHLYTICS__` and `..._MESSAGING__`). On `ios` and `android` the
TypeScript calls the native plugin; elsewhere (Tauri desktop, a plain browser, an app that did not register the plugin) the
Capacitor packages' web stand-in answers, as Capacitor's `registerPlugin(..., { web })` does. For Analytics and Messaging that
is the Firebase JS SDK (`firebase` is an optional peer dependency; the app must call `initializeApp`; Messaging also needs
the service worker and VAPID key as upstream); for Crashlytics `log` and `recordException` use `firebase/crashlytics` (in preview), the other methods reject with `UNIMPLEMENTED`.

## 5. Return values

Tauri returns "nothing" as `null`; methods that resolve `void` upstream resolve `undefined` here. No method resolves `null`.

## 6. Crashlytics: automatic crash collection in a Tauri app (not verified on a device)

From the Firebase SDKs' behaviour; **not yet verified in a running app** (see ROADMAP):

- Swift / Objective-C / Java / Kotlin crashes: collected once Firebase is initialised, as in any native app.
- **Rust panics and other native (C/C++) crashes on Android:** Crashlytics reports native crashes only with the NDK add-on
  (`com.google.firebase:firebase-crashlytics-ndk`, and `nativeSymbolUploadEnabled` in the `firebaseCrashlytics` Gradle
  block for symbols). The Capacitor plugin does not include it, and neither does this port. An app that wants Rust panics
  reported on Android should add it to its own Gradle dependencies.
- **Rust panics on iOS:** a panic that aborts the process raises `SIGABRT`, which the Crashlytics signal handler catches.
- WebView renderer crashes do not terminate the app, so they are not crashes for Crashlytics. JavaScript errors are never
  collected automatically (in Capacitor either): call `recordException()`.

## 7. Advertising ID

- Android: `firebase-analytics` brings the `AD_ID` permission through manifest merging, as with the Capacitor plugin.
  Nothing here removes it.
- iOS: upstream 8.6.0's `Package.swift` uses SwiftPM *traits* (`Analytics` default: includes IDFA support;
  `AnalyticsWithoutAdIdSupport`). Traits need `swift-tools-version: 6.1`, which Tauri's iOS build does not use yet, so this
  port links `FirebaseAnalytics` (the default trait's product). The IDFA is read only when the app has ATT consent. The
  `AnalyticsWithoutAdIdSupport` choice is on the ROADMAP.
- Coexistence with an AdMob plugin (for example `admob-tauri`): this repository adds only the Firebase SDK and does not touch
  the advertising ID or the manifest beyond what `firebase-analytics` merges. **Not verified** together with an AdMob plugin
  in one app; the app that uses both should check the build (duplicate symbols on iOS, merged manifest on Android).

## 8. Several plugins, one Firebase SDK

On iOS each Tauri plugin is a static library that includes its Swift package dependencies, so all plugins contain
`FirebaseCore`. The linker takes duplicate symbols from the first library, so the plugins must pin the same Firebase iOS
SDK version. `apiParity` checks the `Package.swift` files against upstream, which pins one version for both.

## 9. iOS: Firebase Analytics' binary frameworks

`FirebaseAnalytics`, `GoogleAppMeasurement`, `GoogleAppMeasurementIdentitySupport` and `GoogleAdsOnDeviceConversion` are binary
xcframeworks in the Firebase iOS SDK. swift-rs (which builds a Tauri plugin's Swift package) downloads them but links nothing from
them, so an app using the plugin failed to link (`Undefined symbols … FIRConsentStatus`, found 2026-11-21 building
`examples/firebase-tester`). `crates/tauri-plugin-firebase-analytics/ios_binaries.rs` (included by `build.rs`) takes the slice for
the target out of each xcframework (`lipo -thin`), and links it with `+bundle,+whole-archive`, so it is inside the static
library the app's Xcode project links (whole-archive for the Objective-C categories). The system libraries are linked too
(`sqlite3`, `z`, `c++`, StoreKit, AdSupport, …). The list of xcframeworks is what the `FirebaseAnalytics` product needs today; a new
one in a Firebase release shows up as a link error in the example app (the iOS CI job links it). `FirebaseCrashlytics` has no binary target.

### Xcode version

Verified with **Xcode 27.0**. With Xcode 26.6 (the newest on GitHub's macOS runners, 2026-11-20) the Analytics plugin does not build:
swift-rs calls `swift build --sdk <iOS SDK>`, and Xcode 26's SwiftPM then resolves the Firebase binary frameworks for macOS
(`'Cocoa/Cocoa.h' file not found` in `FirebaseAnalytics-umbrella.h`). Crashlytics has no binary targets and is checked in CI. Supporting
Xcode 26 for Analytics is on the ROADMAP.

### Objective-C categories the app's linker drops

Whole-archive only puts every object into the plugin's static library; the app's Xcode project (which Tauri generates without `-ObjC`)
still pulls an archive member only when something refers to it. GoogleUtilities' `NSData(GULGzip)` is a category with no
referenced symbol, so it was dropped and Analytics crashed on the first event upload: `+[NSData gul_dataByGzippingData:error:]:
unrecognized selector` (found 2026-11-21 with the first run against a Firebase test project; with no Firebase config it never
showed). `src/lib.rs` refers to `GULNSDataZlibErrorDomain`, a symbol of the same object, which keeps it. After the fix all 18
Firebase checks of `examples/firebase-tester` pass on the iOS Simulator (Xcode 27.0).

Every plugin's `src/lib.rs` has this reference, not only Analytics': FirebaseCore's heartbeat (`Data.zipped()`) calls the same
category, and Messaging and Installations (which Crashlytics uses) send it. An app with Messaging alone aborted once after its
start on an iPhone (2026-12-26, v0.2.0). It does not happen on every start, so check the linked binary, not only that the app
runs: `nm <app binary> | grep 'NSData(GULGzip)'`. The Rust statics are private to each crate and only refer to the symbol, so
several plugins in one app do not collide.

### Verification status (2026-11-21)

All 18 Firebase checks of `examples/firebase-tester` pass against a Firebase test project on the iOS Simulator (Xcode 27.0, iOS 27)
and on an Android emulator (API 36, arm64), next to the 25 plugin checks (no Firebase project needed). **Verified in the Firebase console (Android):** a native crash from `crash()` shows up in Crashlytics as `java.lang.RuntimeException - tester crash`, with
the plugin's frame `FirebaseCrashlytics.java:19`. `crash()` on Android had no effect at first (Tauri catches what a command throws); it now
throws from the main thread's message loop and the app dies with `FATAL EXCEPTION: main` (2026-11-21).
**Not verified:** a crash on iOS reaching the console (needs the dSYM upload step in the README), Analytics events in the console, a physical device.

## 10. Messaging (FCM, push notifications)

Ported 2026-11-28 (Issue #16) from `@capacitor-firebase/messaging` 8.6.0, which was the latest release, so the other two ports
did not have to move first. What differs from upstream, all of it on the native side because a Tauri app has no Capacitor
`AppDelegate` and no `NotificationRouter`:

| Upstream (Capacitor)                                                        | Here                                                                                                                  |
| --------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------- |
| iOS `capacitorDidRegisterForRemoteNotifications` (posted by Capacitor's AppDelegate) | `AppDelegateHooks.swift` wraps `application:didRegisterForRemoteNotificationsWithDeviceToken:` of the app's delegate class; the wrapper calls the original first, hands the token to `Messaging.apnsToken` and emits `apnsTokenReceived` |
| iOS `didReceiveRemoteNotification` notification (silent push)               | The same wrapper for `application:didReceiveRemoteNotification:fetchCompletionHandler:`; with no original method it answers `.noData` |
| iOS `bridge.notificationRouter.pushNotificationHandler = self`              | The plugin is the `UNUserNotificationCenter` delegate, installed one run-loop turn after all plugins loaded; it forwards `willPresent` (the options are the union of both) and `didReceive` to the delegate that was there before |
| iOS `getConfig().getArray("presentationOptions")`                           | `plugins.firebase-messaging.presentationOptions` in `tauri.conf.json` (`Builder::<R, Config>`; the Swift side reads the same JSON with `parseConfig`) |
| Android `staticBridge` and `bridge.getPlugin("FirebaseMessaging")`          | A static `instance`, set in `load`; the service (`MessagingService`, declared in the plugin's manifest) finds the plugin through it, and queues tokens and messages that come before `load`, as upstream |
| Android `@CapacitorPlugin(permissions = ...)`, `requestPermissionForAlias` | `@TauriPlugin(permissions = @Permission(...))` with the alias `receive`; Tauri's own `checkPermissions` / `requestPermissions` do the work (below Android 13 the answer is `granted`, as upstream) |
| Android `handleOnNewIntent`                                                 | `Plugin.onNewIntent`                                                                                                  |
| `WebColor.parseColor` (Capacitor util)                                      | A copy of its rule: `#RRGGBBAA` has the alpha last                                                                     |

Possible gaps (not checked against upstream's behaviour): `notificationActionPerformed` for a tap that **starts** the app on Android is reported from the launch intent in `load` (see below); and `notificationActionPerformed` for iOS reaches the page only if this plugin's delegate is
still the notification center's delegate.

### Verification status (messaging)

Verified 2026-11-28 with `examples/firebase-tester` against the Firebase test project, on the iOS Simulator (Xcode 27.0, iOS 27) and an
Android emulator (API 36, arm64): all 37 checks pass on both (25 plugin and 12 messaging checks, of which 7 call the Firebase SDK):
`isSupported`, `checkPermissions` (`prompt`), `getToken` (an FCM token), `subscribeToTopic`, `unsubscribeFromTopic`,
`getDeliveredNotifications`, `removeAllDeliveredNotifications`, `listChannels` (Android), `addListener` and its `remove`, and the
argument and `UNIMPLEMENTED` answers. Both platforms delivered `tokenReceived` to a listener registered after the event
happened (the retain rule), and iOS also `apnsTokenReceived` (the app-delegate wrapper works in the simulator).
A first run found a bug: with no `plugins.firebase-messaging` in `tauri.conf.json` Tauri passes `null` and the plugin refused to
start (`invalid type: null, expected struct Config`); the config is now an `Option`.

**Push delivery, Android (2026-11-28):** one test message sent from the Firebase console (Messaging, a notification campaign, "send test message" to the
emulator's FCM token only) reached the app in the foreground as `notificationReceived` with `title`, `body`, `id` and `tag`, on the Android emulator.

**Background and tap, Android (2026-11-28):** with the app in the background (a second console test message, to the emulator only), the system showed the
notification and no `notificationReceived` was sent (a notification message does not reach `onMessageReceived` then, as in any FCM app). Tapping it
brought the app forward and `notificationActionPerformed` reached the page with `actionId: "tap"`, the message `id` and the payload `data`
(`from`, `collapse_key`, `google.*`; `title` and `body` are not in it, because that path reads the intent's extras, as upstream does).
The tap worked with the app alive in the background.

**Tap that starts the app, Android (2026-11-28, Pixel 6a):** `onNewIntent` is not called for the launch intent, so `load` reads
`activity.getIntent()` (`google.message_id` in its extras) once per message id. Checked with the app swiped out of the recent
apps, a console test message to that device only: the notification was shown, the tap started the app, the event was retained
until the page's listener existed and then reached it (`actionId: "tap"`, message `id`, `data`). **Process killed, task kept, Android (2026-11-30, Pixel 6a):** when only the process was killed (`am kill`) and the task stayed,
the notification restores that task and Android calls `onNewIntent` before Tauri has loaded the plugin (`PluginManager` iterates the
plugins loaded so far), while `getIntent()` is the task's old root intent. That tap was not reported. Fixed: a `ContentProvider`
(`NotificationIntentCatcher`, merged into the app's manifest, so it exists before any activity) registers
`ActivityLifecycleCallbacks`; every `ComponentActivity` gets `addOnNewIntentListener(FirebaseMessagingPlugin::captureIntent)`, which
queues the intent until `load` and drains it there. An activity restored after process death (`savedInstanceState != null`) is marked, and
its stale launch intent is not replayed. Checked on the Pixel: the new tap was reported once and the old one was not replayed.
`createChannel` / `deleteChannel` with real arguments were checked there too (`listChannels` shows the channel, then not).

**iOS Simulator (2026-11-29, iPhone 17, iOS 27):** `requestPermissions()` showed the system prompt; a payload sent with `xcrun simctl push`
while the app was open reached the page as `notificationReceived` (banner shown), and tapping the banner gave `notificationActionPerformed`
(`actionId: "tap"`, `id`, `data`), so the `UNUserNotificationCenter` delegate and its two callbacks work. The Simulator has no APNs token:
`getToken()` (and the topic methods that need it) fail with `No APNS token specified before fetching FCM Token`; that is the Simulator,
not the plugin. A debug build opened by Xcode or run on the Simulator needs `GoogleService-Info.plist` inside `gen/apple/<name>_iOS/` (it is
a source folder of the generated project; run `xcodegen generate` after adding it), and the Xcode run script needs `npm` on its PATH
(Xcode does not read the shell's; Volta users prepend `$HOME/.volta/bin`). The webview takes about a minute to show on first launch.

**Physical iPhone (2026-11-30):** the APNs token and the FCM token arrived; a message sent to the FCM HTTP v1 API reached the phone through
APNs; with the app open it gave `notificationReceived` (no banner, which is the iOS default for the foreground), and tapping it from the
background gave `notificationActionPerformed` (`actionId: "tap"`). Pitfalls found on the way:
- The APNs key in Firebase must be a real APNs key. A "Sign in with Apple" key uploads without complaint, but FCM then answers
  `THIRD_PARTY_AUTH_ERROR` / `InvalidProviderToken` and nothing arrives. Create the key with only "Apple Push Notifications service" ticked.
- The console's "Send test message" shows no error, so a failed delivery looks like silence. Call
  `POST https://fcm.googleapis.com/v1/projects/<id>/messages:send` instead (the Google OAuth 2.0 Playground, scope
  `https://www.googleapis.com/auth/firebase.messaging`, with the account that owns the project; wait for the token exchange to finish
  before sending, or the call gets a 403) and the real error is in the answer.
- `aps-environment` (entitlements) and `DEVELOPMENT_TEAM` must be set in `project.yml` (`properties` of the entitlements), or xcodegen
  empties the entitlements and no APNs token is issued.
- The tester's "Use Firebase" button reloads the page, which empties the `events` list; press "Show token + events" after the push.

**Tap after the app was swiped away, iPhone (2026-12-02):** the first build did not report it (`events` had no notification entry): iOS
hands the launching tap only to a `UNUserNotificationCenter` delegate that is set before the launch finishes, and the plugin set it
in a `DispatchQueue.main.async` block. It is now set synchronously in `init` when that runs on the main thread (and again in the async
block). With that build, a message sent through FCM v1 to the iPhone with the app swiped away: the tap started the app and
`notificationActionPerformed` (`actionId: "tap"`) was in `events`.

**Replacing a notification and calling from a remote page (2026-12-02):**
- Android (Pixel 6a): two FCM v1 messages with `android.notification.tag: "room-1"` and the app in the background left one notification
  (`tag=room-1`, text of the second) in `dumpsys notification`. iPhone: two messages with `apns.headers.apns-collapse-id: "room-1"` left one
  notification, with the text of the second. (`thread-id` only groups; use `apns-collapse-id` to replace.)
- Remote origin (Android, Pixel 6a): the tester page served over HTTP (`adb reverse`, `http://localhost:8765`) and loaded in the Tauri
  window, with `examples/firebase-tester/src-tauri/capabilities/remote.json` (`remote.urls` plus the plugins' `default` permissions):
  `isSupported`, `checkPermissions`, `getToken` (142 characters), `subscribeToTopic`, `listChannels`, `getDeliveredNotifications`,
  `addListener` / `remove` all worked from that origin. An app command with no permission for the remote origin (`save_report`) was
  refused (`not allowed`), so the capability is what lets the plugin through. A LAN address (`http://192.168.x.x`) was refused by Android
  itself (`ERR_LOCAL_NETWORK_PERMISSION_MISSING`), which is not the plugin; production uses `https`.
- Remote origin (iPhone, iOS 26): the same page served from a Mac on the LAN (`http://172.22.x.x:8765`; the server log shows the iPhone fetching
  `/?firebase=1`) and opened from the app. All 37 checks passed there, including `getToken` (142 characters) and `checkPermissions`
  (`granted`). iOS needed, for plain `http` on the LAN only (the example's `src-tauri/Info.ios.plist`): `NSAppTransportSecurity` /
  `NSAllowsLocalNetworking` and `NSLocalNetworkUsageDescription` (iOS asks for local-network permission). An `https` site needs neither.

**Not verified:** calling the plugins from an `https` remote page (both checks above used `http`; the plugin does not depend on the scheme);
silent pushes (the silent-push path of the app-delegate wrapper; not needed when every push is a visible notification); coexistence with
`tauri-plugin-notification` (the delegate chaining); the web stand-in; Android below 13; the production APNs key slot.
