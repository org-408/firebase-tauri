---
upstream:
  - "@capacitor-firebase/analytics"
  - "@capacitor-firebase/crashlytics"
  - "@capacitor-firebase/messaging"
---

# Porting an upstream release

This repository ports the three packages above to Tauri 2. The rule of the port: **keep the upstream API and native
code, and replace only the bridge**. Names, arguments, results, events, error messages and codes are upstream's.

The pins have already moved when you start (`scripts/sync-upstream.mjs`): the three `devDependencies` in the root
`package.json`, `package-lock.json`, the Firebase SDK versions in `ios/Package.swift` and `android/build.gradle.kts`,
and, on a new major of a peer, the peer ranges. Everything else is still on the old release. A release may move only
some of the three packages: change only what follows from the ones that moved.

Read `docs/TECH-NOTES.md` (what differs from upstream, and why) and `docs/WORKFLOW.md` §2 and §6 before you start.

## Reading the upstream difference

The published npm packages are the source. They have **no TypeScript sources** (no `src/`), so compare the old and new
release of these (unpack them outside the repository, and run nothing inside them):

| In the package | What to read it for |
| --- | --- |
| `dist/esm/definitions.d.ts` | The API: methods, events, option and result types, doc comments |
| `dist/esm/definitions.js` | The values of the enums |
| `dist/esm/web.js`, `web.d.ts` | The web behaviour |
| `dist/esm/index.js` | How the plugin is registered |
| `ios/Sources/**` | The Swift code |
| `android/src/main/**` | The Java code and the manifest |
| `Package.swift`, `android/build.gradle` | Native dependencies |
| `package.json` | Peer dependencies |
| `README.md` | Behaviour and setup notes |

Skip the bundles (`dist/plugin*.js`), `*.map` and `dist/docs.json` (generated). When a hunk alone does not tell what
changed, read the whole old and new file. `dist/`, `ios/` and `android/` files that only moved or were reformatted
need nothing here.

## Where each upstream file lives

`<name>` is `analytics`, `crashlytics` or `messaging`; `<Name>` is `Analytics`, `Crashlytics` or `Messaging`. All paths
are under `crates/tauri-plugin-firebase-<name>/`.

| Upstream | Here |
| --- | --- |
| `dist/esm/definitions.d.ts` (and `.js`) | `guest-js/definitions.ts`: upstream's text. Apply the hunks, write `declare enum` as `enum`, and keep the local substitutes for `@capacitor/*` imports |
| `dist/esm/web.js` (and `web.d.ts`) | `guest-js/web.ts`: apply the hunks in TypeScript; only the imports differ |
| `dist/esm/index.js` | `guest-js/index.ts`, `guest-js/commands.ts` |
| (Capacitor core: `WebPlugin`, `CapacitorException`) | `guest-js/web-plugin.ts`, `guest-js/bridge.ts`. Extend them only when upstream uses more of Capacitor |
| `ios/Sources/*/Firebase<Name>Plugin.swift` | `ios/Sources/tauri-plugin-firebase-<name>/Firebase<Name>Plugin.swift` |
| `ios/Sources/*/Firebase<Name>.swift`, `…Helper.swift`, `…Config.swift` | The file of the same name |
| `ios/Sources/*/Classes/**`, `Enums/**`, `Protocols/**` | Not separate files here: option checks and error messages are in the plugin method, result objects are built where they are resolved or in the implementation |
| (Capacitor's iOS `AppDelegate` notifications and notification router) | messaging: `AppDelegateHooks.swift` and the plugin's notification center delegate |
| `android/src/main/java/**/Firebase<Name>*.java`, `MessagingService.java`, `JavaScriptException.java` | `android/src/main/java/com/org408/tauri/firebase/<name>/`, same file names |
| `android/…/classes/**`, `interfaces/**` | As in Swift: folded into the plugin and implementation. The few callback interfaces needed are files of the package |
| `android/src/main/AndroidManifest.xml` | `android/src/main/AndroidManifest.xml` (class names are this package's) |
| `Package.swift` | `ios/Package.swift` |
| `android/build.gradle` | `android/build.gradle.kts` |
| (Capacitor's bridge) | `src/*.rs`, `build.rs`, `permissions/` |

Files that exist only here (`PluginCall`, `JSObject`, `JSArray`, `NotificationIntentCatcher.java`,
`ios_binaries.rs`) are not replaced by upstream files. Each crate has its own copy of `PluginCall` and friends.

## What replaces Capacitor in the native and TypeScript code

| Capacitor | Here |
| --- | --- |
| `CAPPluginCall` / Android `PluginCall` | `PluginCall`, a wrapper of Tauri's `Invoke`. Add the getter to it when upstream uses a new one, with Capacitor's behaviour (type checks included) |
| `CAPPlugin`, `CAPBridgedPlugin` (identifier, method list) | A `Plugin` subclass and the `@_cdecl("init_plugin_firebase_<name>")` entry |
| `@CapacitorPlugin` / `@PluginMethod public void x(PluginCall call)` | `@TauriPlugin` / `@Command public void x(Invoke invoke)` with `new PluginCall(invoke)` |
| `@objc func x(_ call: CAPPluginCall)` | `@objc public func x(_ invoke: Invoke)` with `PluginCall(invoke)` |
| `JSObject`, `JSArray` | The crate's own (`JSObject` is `[String: Any]` in Swift) |
| `notifyListeners(event, data, retainUntilConsumed)` | The plugin's own method of that name, which sends to the channels the page registered |
| `getConfig()` | `plugins.firebase-<name>` in `tauri.conf.json` (`Config` in `src/lib.rs`; `parseConfig` in Swift) |
| `load()`, `handleOnNewIntent`, permission aliases and callbacks | `load(webview)`, `onNewIntent`, Tauri's `@Permission` and `requestPermissions` |
| `registerPlugin(…, { web })` | `invoke` of the plugin's commands, and the web stand-in off iOS and Android |

`@Command` must be directly above `public void`, and `@objc public func` with `_ invoke: Invoke` is only for methods of
the plugin: `__tests__/apiParity.test.ts` reads them with exactly those patterns.

Code that serves Capacitor's bridge and has no Tauri counterpart (another Capacitor plugin, the Capacitor view
controller and so on) is left out; say so in `docs/TECH-NOTES.md`.

Upstream may assume a newer iOS or Android minimum than the port's (iOS 15, `minSdk` 24). Guard newer APIs
(`#available`, `Build.VERSION.SDK_INT`) rather than raising the minimum.

## Adding, removing or renaming a method

In every place, in the order of `definitions.d.ts`:

1. `guest-js/definitions.ts`
2. `guest-js/commands.ts` (`COMMANDS`: method → snake_case command, the way Rust's `heck` does it; see
   `scripts/api.mjs`)
3. `guest-js/web.ts`
4. `build.rs` (`COMMANDS`; in messaging the two listener commands stay last)
5. `src/commands.rs` (`commands!`)
6. `permissions/default.toml`
7. `ios/Sources/…Plugin.swift` (and the implementation file)
8. `android/…Plugin.java` (and the implementation file)
9. The number of commands in the test at the end of `src/lib.rs`
10. The number of methods in `packages` at the top of `__tests__/apiParity.test.ts` (`addListener` counts once per
    event)

`permissions/autogenerated/` and `permissions/schemas/` are written by `build.rs`, and `dist-js/` by `npm run build`:
run `cargo check --workspace` and `npm run build` rather than editing them (`npm-verify` runs before the cargo steps
of the checks, and needs both). Delete the `permissions/autogenerated/commands/<command>.toml` of a removed command.
`src/mobile.rs` and `src/desktop.rs` pass any method and usually need nothing.

Also add a check of the new method to `examples/firebase-tester/src/main.ts` (`plugin` for what needs no Firebase
project, `firebase` for what calls the SDK), and update or add a case in `__tests__/bridge.test.ts` when what the page
sees changes.

## A new argument or result field

Rust passes the page's JSON through, so there is nothing to change in Rust. Change `definitions.ts`, `web.ts`, the
Swift and Java that read or build it, with the same checks and error messages as upstream.

## A new event

- `definitions.ts` (the `addListener` overload, the event and listener types) and the method count in `apiParity`
- messaging: the event's name and the `notifyListeners` call in the Swift and Java plugin (and in the service or
  app delegate hooks that raise it), `web.ts`, and the list of events in the doc comment of `register_listener`
  (`src/commands.rs`)
- analytics or crashlytics getting its first listener needs the whole plumbing as messaging has it: `index.ts`,
  `register_listener` / `remove_listener` in `build.rs`, `commands.rs`, `mobile.rs`, the permissions, the Swift and Java
  plugins, and `listeners: true` in `apiParity`

## Native dependencies

- Follow what upstream's `android/build.gradle` and `Package.swift` declare for the plugin's own work: a library or
  product added, removed or moved goes into `android/build.gradle.kts` (`dependencies`) and `ios/Package.swift`
  (package and target `dependencies`). `sync-upstream.mjs` moves only the three Firebase SDK versions.
- Do not copy the Capacitor build layout (`:capacitor-android`, the Capacitor Swift package, AGP, `compileSdk`, Java
  version, test dependencies, `swift-tools-version`) unless the ported code cannot build without it, and then say so.
- All three crates pin the same Firebase iOS SDK version (`docs/TECH-NOTES.md` §8).
- analytics on iOS links binary xcframeworks by name (`XCFRAMEWORKS` in `ios_binaries.rs`). A new or renamed one only
  shows when an app is linked: `tester-ios` is the check that does it.
- A new peer dependency of the web stand-in goes into that crate's `package.json` (`peerDependencies`,
  `peerDependenciesMeta`) as upstream has it, and into the root `devDependencies` if the build needs it.
- A new setup step for the app (a Gradle plugin, a capability, a manifest entry) goes into the README.

## Versions

All packages share one version. Raise it when anything a user of the plugins gets changes (code or native
dependencies); if nothing of upstream's change reaches this port, leave it. While the version is `0.x.y`
(`docs/WORKFLOW.md` §2):

- a breaking change (a method, event, option or field removed or renamed, a changed type or meaning, a newly required
  option, a raised minimum OS, a new major of a Firebase SDK) raises `x` and sets `y` to 0;
- additions and fixes raise `y`.

A new upstream major alone does not decide this: judge by what changes for a Tauri app.

Every place that carries the version:

- `Cargo.toml` (`workspace.package.version`)
- `package.json` (root `version`)
- `crates/tauri-plugin-firebase-{analytics,crashlytics,messaging}/package.json` (`version`)
- `examples/firebase-tester/package.json` (the pins of the three `…-api` packages)
- `Cargo.lock` (the three plugin entries)
- `examples/firebase-tester/src-tauri/Cargo.lock` (the three plugin entries; `tester-ios` builds with it)
- `package-lock.json` (`npm install --package-lock-only --ignore-scripts`)
- `README.md` (the `Status:` line and the `tag = "v…"` lines under Install)

`apiParity` checks that the version in `Cargo.toml`, the root `package.json` and the crates' `package.json` agree. The example app's own version stays. Do not create a tag.

## The upstream version in comments and docs

For each package that moved, replace the old upstream version where it names what this port is (not in the history in
`docs/TECH-NOTES.md`):

- the `Derived from @capacitor-firebase/<name> X.Y.Z` header of the derived files (`guest-js/`, Swift, Java)
- the comments beside the dependencies in `ios/Package.swift` and `android/build.gradle.kts`
- the doc comment of `src/lib.rs`
- the crate's `README.md`, the table in the root `README.md`, and `NOTICE`

Then run `npm run build`, so that `dist-js/` follows.

## README, TECH-NOTES, ROADMAP

- `README.md` and the crate's `README.md`: what a user sees (events, web behaviour, setup, differences from the
  Capacitor plugin, known limits).
- `docs/TECH-NOTES.md` §1: a short paragraph for this follow-up (upstream and port versions, date, what was taken
  over, what was not and why, what was not run). Update the mapping table and the later sections where what they
  describe changed.
- `docs/ROADMAP.md`: a line under "Done"; anything left out under "Not done (candidates)". Do not tick "Before
  publishing".

State only what was checked. The checks compile the code and, on an iOS Simulator, start the example app and run its
`plugin` checks (argument validation, `UNIMPLEMENTED` answers, listeners). They do not call the Firebase SDK (the
`firebase` checks are skipped without a Firebase test project) and run nothing on Android, so write that new behaviour
there has not been run.

## Checking

`bash scripts/port-checks.sh` runs the checks. When `tester-ios` fails, its output names the failed checks of
`examples/firebase-tester/src/main.ts`, or shows where the app crashed. Format TypeScript with `npx prettier --write` and Rust with
`cargo fmt --all`.
