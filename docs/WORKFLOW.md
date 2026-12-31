# Workflow (branches, PRs, versions)

This repository follows the org-408 conventions (`org-408/purchases-tauri`, `org-408/tauri-ai-cli`). Only what is specific
here is written down.

## 1. Branches and pull requests

- `develop` is the integration branch (the default). Work on `feature/T<n>-<description>` branched from `develop`, and
  open a PR to `develop`. One task = one branch = one PR. `T<n>` is the GitHub issue number.
- Merge with a merge commit (`gh pr merge <n> --merge`).
- There is no `main`. A release is a tag `v<version>`.
- The PR body follows [`.github/pull_request_template.md`](../.github/pull_request_template.md). Write it in English: this
  is a public repository.
- Commit messages: Conventional Commits (`feat:`, `fix:`, `docs:`, `chore:`).

## 2. Versions

- `vX.Y.Z`; `v0.x.y` until the API is considered stable. Breaking changes bump x, fixes and additions bump y.
- One version for everything: `Cargo.toml` (`workspace.package.version`), the root `package.json`, and the
  `crates/*/package.json` (and the example app's pins of them). The `apiParity` test checks they agree.
- When a change that raises the version reaches `develop`, the session that merged it runs `scripts/tag.sh` on this
  machine: it tags the head of `origin/develop` (the merge commit) `v<version>` (annotated), and stops if the versions
  disagree. `.github/workflows/auto-tag.yml` did this until 2026-12-16; GitHub Actions is no longer used (its metered
  billing was stopped), and the file is kept but no longer runs on push.

## 3. Publishing

- Names: crates.io `tauri-plugin-firebase-analytics`,
  `tauri-plugin-firebase-crashlytics`, `tauri-plugin-firebase-messaging`; npm `tauri-plugin-firebase-analytics-api`,
  `tauri-plugin-firebase-crashlytics-api`, `tauri-plugin-firebase-messaging-api` (the official-plugin naming scheme, without
  claiming to be official).
- First published as 0.2.3 (2026-12-27, #63).
- A version made by the automated port (§6) is published without a person (decided 2026-12-31): after the tag,
  org-408/writer-server starts `release.yml` with `publish=true` and mails the result. When it fails, the reason and how
  to run it again are also on the pull request.
- To publish a version raised by hand (only after the maintainers confirm: a published version cannot be removed or
  replaced):
  1. Before tagging, on this machine: `cargo publish --workspace --dry-run`. It builds what is packaged; the release
     workflow does not build.
  2. After tagging, a dry run: `gh workflow run release.yml -R org-408/firebase-tauri -f tag=v<version>`
  3. Publish: the same command with `-f publish=true`. What is already published is skipped, so a run that failed halfway
     can be run again.
- `.github/workflows/release.yml` uses Trusted Publishing: no stored tokens, no passkey per package. It runs no tests: what
  stopped on 2026-12-16 is CI, and publishing is not CI. The same file is in admob-tauri, purchases-tauri and
  firebase-tauri: change them together.
- **The registries still need a one-time setup (not done as of 2026-12-31).** npm drops a setup that has not published
  within 2 days, so do it when the next version comes out. Until then an automated run stops where it asks crates.io
  for a token, before anything is published; after the setup, run step 3. Everywhere: owner `org-408`, repository
  `firebase-tauri`, workflow `release.yml`, no environment.
  - npm (each of the three packages): Settings → Trusted publishing. Under Allowed actions also choose `npm publish` (the
    default allows only staged publishing, and the run would fail). It asks for the maintainer's passkey.
  - crates.io (each of the three crates): Settings → Trusted Publishing.
  - Rewrite this item once a version has been published this way. To publish before the setup: check out the tag, then
    `cargo publish -p <crate>` and `npm publish -w <package>` (one passkey approval per npm package).
- `LICENSE` and `NOTICE` are copied into every crate: change them together.

## 4. Using it from an app

[README](../README.md#install). `dist-js/` is committed so a git dependency works; CI fails if it is stale.

## 5. Verification (before merging)

- `cargo fmt --all --check`, `cargo clippy --workspace --all-targets -- -D warnings`, `cargo test --workspace`
- `npm run verify` (format, build, types, tests including `apiParity`)
- Swift or Java changed: `cargo check --workspace --target aarch64-apple-ios-sim`, and for Android
  `cargo check --workspace --target aarch64-linux-android` then `gradle -p crates/<crate>/android compileDebugJavaWithJavac`
- `bash scripts/port-checks.sh` runs all of the above, `cargo-package` (the crates build as packaged) and
  `tester-ios`: it builds `examples/firebase-tester`, starts it on
  an iOS Simulator made for the run and fails when one of its `plugin` checks fails. The `firebase` checks are skipped
  there (no Firebase project).
- Behaviour changed: run `examples/firebase-tester` on an iOS simulator and an Android emulator with a Firebase **test**
  project (never a production project).

## 6. Following upstream

Upstream is `capawesome-team/capacitor-firebase`; the ported packages are `@capacitor-firebase/analytics`,
`crashlytics` and `messaging`, pinned exactly in the root `package.json`.

1. Every day at 9:00 JST, org-408/writer-server (`apps/web/lib/upstream-follow.ts`, with the org-408-dep-keeper GitHub
   App) checks out `develop` and runs `scripts/follow-upstream.sh`, which runs `scripts/sync-upstream.mjs`. When a
   release is newer it pushes a branch that moves the pins and the Firebase iOS and Android SDK versions (read from the
   new release's `Package.swift` and `build.gradle`) and opens a PR with the upstream source diff in its body
   (`scripts/open-upstream-pr.mjs`). When the PR cannot be created, it opens an issue with the same title and a link to
   open it by hand. No CI runs on the PR. Run it by hand with
   `scripts/follow-upstream.sh` (`--check` says what it would push and open, and does neither). Until 2026-12-16 this
   was `.github/workflows/follow-upstream.yml` (kept, but no longer scheduled).
2. From 2026-12-24 the pull request is ported and released without a person. org-408/writer-server
   (`apps/web/lib/upstream-port/`) looks for it every hour, runs the port on a Mac (Xcode Cloud, org-408/kit-port-host), and
   judges the result (the rules of org-408/dep-keeper and a reviewing AI). If nothing stops it, it pushes the port with a
   `Port-Job:` line and the `local-ci` mark, merges it into `develop`, runs `scripts/tag.sh` and publishes the version to crates.io and npm (§3). A release with nothing to
   port leaves our version as it is: the pull request is merged and no tag is made.
   It stops, leaves the pull request open, comments the reason and sends a mail when a check fails, a rule or the reviewer
   objects, or `develop` moved meanwhile. Then port or finish it by hand as below. A pull request with a commit by anyone
   but the bot is never touched: push to the branch to take it over.
   Run the local CI (`/ci-local`) on the branch before merging by hand.
3. By hand: if a method was added or removed upstream, `apiParity` fails. Port it: copy `definitions.ts`, add the command on every
   layer (`build.rs`, `src/commands.rs`, `guest-js/commands.ts`, `permissions/default.toml`, Swift, Java), then bump the
   version.
4. If only native code changed, apply the same diff to the Swift and Java here (the files are derived from upstream with
   only the Capacitor classes replaced; `docs/TECH-NOTES.md` §1 lists them).
5. Run `node scripts/sync-upstream.mjs --check` by hand to see what is pending.
6. For the automated port (its runner is `scripts/port.mjs` of org-408/dep-keeper): [`scripts/port-upstream.md`](../scripts/port-upstream.md)
   is what it is told about this repository (keep it in step with the layout), and `bash scripts/port-checks.sh` runs the
   checks a port must pass, one `PORT_CHECK` line per step. It also works by hand on a Mac.

### Other dependencies

Everything else (npm and Cargo, including `examples/firebase-tester`) is updated by org-408/dep-keeper
([`targets.json`](https://github.com/org-408/dep-keeper/blob/main/targets.json)), every day at 4:00 JST: it opens the
pull request, runs the checks and merges it into `develop`. Dependabot does not open pull requests here (its
configuration was removed on 2026-12-27 because it did the same work twice); its security alerts stay on, and
dep-keeper reads them. dep-keeper leaves alone `@capacitor-firebase/*` (above) and the majors of `firebase` and
`@capacitor/core`, which must move with the upstream packages (their peerDependencies).
