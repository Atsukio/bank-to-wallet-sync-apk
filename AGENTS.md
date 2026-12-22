# AGENTS.md

Android app "Bank to Wallet" (package `app.banksync`): reads bank-app notifications (CIMB OCTO MY, Ryt Bank, TNG eWallet, MAE/Maybank2u, ShopeePay in the Shopee app, ...) and adds them as records in BudgetBakers Wallet through its REST API. Sibling of the Chrome extension in `../bank-to-wallet-sync` (same owner, API and category logic). Used by the owner, and heading for Google Play (closed testing first; see `store/LISTING.md`).

Priorities, in order: battery and data (nothing runs unless a notification arrives or an upload is due), never losing or duplicating a transaction (offline queue with retry), then a clean Material 3 UI.

## Data and security rules (read first)

- **Never read, print, log or copy the owner's Wallet API token**, `local.properties`, keystores, `keystore.properties` or any `.env`. The token lives only on the phone, AES-GCM encrypted with a Keystore key (`Settings.kt`).
- Test data is **synthetic only**: made-up merchants, amounts and account numbers. Ask for dummy alerts in the bank's format, never real ones. If the owner shares real transactions, don't repeat or store the values.
- Never call the Wallet API against the owner's account from here, and never drive the owner's phone over adb (it can be connected); use the emulator with demo data.
- Release APK size, test counts and build output are fine to report.

## Where things are

Single module `app/`, Kotlin, Android Views with Material 3 (not Compose), everything in `app/src/main/java/app/banksync/`. Read the doc for the area you're touching; they aren't loaded by default.

| Doc | What's in it |
| --- | --- |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Every source file's role: background path, screens, pure tested objects, resources, tools |
| [docs/BEHAVIOUR.md](docs/BEHAVIOUR.md) | Capture pipeline, categories, edits and races, uploads, app lock |
| [docs/WALLET-API.md](docs/WALLET-API.md) | Wallet REST API notes and limits |
| [docs/research/](docs/research/) | One note per orchestration task (what was asked, what agents found, what was done); no real transaction values |
| [PRIVACY.md](PRIVACY.md) | Public privacy policy; keep it true to the code, updated in the same change |
| [store/LISTING.md](store/LISTING.md) | Play listing, Data safety answers, release notes |

## Build and test (Windows)

The launcher needs JDK 17; Gradle runs on JetBrains Java 21 via the daemon toolchain.

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease --no-daemon --console=plain
```

- Results: `app/build/test-results/testDebugUnitTest/*.xml`; APKs in `app/build/outputs/apk/`. Report failures with their output. Don't run `clean`.
- `lintDebug` after UI or manifest changes. Checks for deliberate choices are off in `app/build.gradle.kts`, so what's left in `app/build/reports/lint-results-debug.xml` is worth reading. Decorative images get `android:contentDescription="@null"`.
- **See a UI change:** `.\tools\screenshots.ps1` builds, starts the `Medium_Phone_API_37.0` emulator, opens the app in demo mode and saves the Play screenshots to `store/screenshots/` (light and dark, 1080x2160). Look at them with the image reader; add a step for a new screen. Discard the result (`git checkout -- store/screenshots`) unless the screenshots should change. `.\tools\demo-gif.ps1` records the README's GIF the same way (needs ffmpeg).
- CI (`.github/workflows/ci.yml`) runs the unit tests, lint and a debug build on every push to `main`.
- Only Gradle output counts; VS Code doesn't understand the Android build. After build file changes the owner runs **File › Sync Project with Gradle Files** in Android Studio.

## Toolchain rules (AGP 9)

- AGP 9.4.1, Gradle 9.6.0, **built-in Kotlin**: no `org.jetbrains.kotlin.android`, no `kotlinOptions`/`kotlin { }`; the JVM target follows `compileOptions` (17). No AGP 8 compatibility flags in `gradle.properties`.
- Configuration cache is on: build logic reads files only through Gradle providers.
- Dependencies: Material, `androidx.biometric`, `androidx.swiperefreshlayout` (UI only); JUnit and `org.json` for tests. Ask before adding a library; never add one to the background path.
- Release: R8 with resource shrinking, no keep rules needed. Signed with the upload key described in `keystore.properties` (git-ignored, never opened); without it the debug key, which Play rejects. Play takes the `.aab` from `bundleRelease`.
- **Versioning:** for a release, bump `versionCode`/`versionName` in `app/build.gradle.kts` and add the entry at the top of `Changelog.releases` in plain English for users. Play release notes (≤ 500 characters) live in `store/LISTING.md`.

## Release

Read by the `android-play-release` skill (TeamPotatoes/claude-skills); "the usual" means running it.

| Setting | Here |
| --- | --- |
| Version file | `app/build.gradle.kts` (`versionCode`, `versionName`) |
| Changelog | `app/src/main/java/app/banksync/Changelog.kt` (`Changelog.releases`, newest first; `ChangelogTest` checks it) |
| Play notes | `store/LISTING.md`, the block under "Release notes for X.Y" |
| README | the version badge in `README.md`; `.\tools\demo-gif.ps1` retakes `docs/demo.gif` when Home or the sheet changed |
| Privacy policy and listing | `PRIVACY.md` (with its "last updated" date), `store/LISTING.md` (description and Data safety answers) |
| Screenshots | `.\tools\screenshots.ps1` (emulator only) |
| Build | `.\gradlew.bat testDebugUnitTest lintDebug bundleRelease --no-daemon --console=plain` (JAVA_HOME as above); bundle in `app/build/outputs/bundle/release/` |
| Release commit | `feat: release X.Y <what's in it>`, after the feature commits; no tag |
| Open release | see Status below: while a version is "not on Play yet", new work joins its entry |

## Conventions

- Match the surrounding code: small functions, short comments that say why, KDoc on non-obvious functions, plain English UI text.
- New pure logic goes in a pure object with a JUnit test.
- Schema change: bump the `Store` version, add an `if (old < N)` block in `onUpgrade`, never drop data. New setting: add it to `exportJson`/`importJson`.
- New screen: extend `LockedActivity`, call `applyInsets`, `exported="false"`. Components stay unexported unless a system permission protects them; `PendingIntent`s immutable.
- Colours via theme attributes, `Tone` or `colors.xml`, never hex in Kotlin. Check light and dark.
- Files are LF everywhere (`.gitattributes`; only `.bat` is CRLF). Prefer the Edit tool; script patches go in the scratchpad.
- Keep these docs current in the same commit as a change that makes them wrong, and short: details belong in KDoc. Put new knowledge in the topic doc it belongs to, not here.

## Commit messages

[Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/): `<type>(<scope>): <imperative summary, lower case>`. Scopes: `capture`, `parser`, `upload`, `categories`, `ui`, `settings`, `lock`, `build`. End with the session's `Co-Authored-By` trailer. Don't rewrite history.

**Trunk based:** commit and push straight to `main`. No feature branches, no pull requests.

## Working with the owner

- Take the lead on tooling, refactors, tests and docs, and commit that work. Ask before user-visible product changes, larger features, new app libraries, pushing or releasing; offer to commit product work when a coherent set is ready. Once the owner asks for a push, push to `main`. The owner can hand a decision over ("leave it to you"); that covers the task at hand, not pushing or releasing.
- Agent orchestration is the assistant's call, no need to ask. Subagents (Agent tool) need no opt-in; a Workflow script only when the owner asks or turns ultracode on. Models: Haiku for simple tasks with no reasoning (searches, usages, lookups, web reading); for tasks that need reasoning, Haiku plus the assistant's own review or Sonnet, whichever costs fewer tokens; Opus only when really needed, in which case tell the owner so they can switch the session model.
- After an orchestration task, write its findings to `docs/research/<topic>.md` (task, date, models used, findings, what was done or left open), so the next session needn't redo it. Keep it short and free of real values.
- Prefer keeping guidance in the repo (this file, `docs/`) over assistant memory; memory is for what's private to the owner or confidential.
- End every change report with a short "Ideas" list of next steps.
- They test on their own phone with real banks; screenshots may contain real values (see the data rules).
- Explain Android Studio steps concretely (menu paths, what to click); they're not an Android specialist.

## Status as of 2026-12-16

- On Play: up to 1.9 (versionCode 18, 16 Dec 2026, category guessing). Release history is in `Changelog.kt`. 1.9.1 (versionCode 19, 22 Dec 2026, approval prompts and limit notices dropped) is built and pushed, not uploaded to Play yet. Work after it needs versionCode 20 once it's uploaded; ask before adding to it.
- Play Product Requirements (announced 9 Dec 2026, enforced from 15 Feb 2027): memory P90 in Android vitals, and DEX over 10 MB needs R8. This app's DEX is far below 10 MB and R8 is on; check Android vitals once testers produce data.
- Unverified on a real phone: SPayLater routing and the Shopee duplicate handling (open: a synthetic sample of the Shopee "Payment" activity alert, a copy sent before the SPayLater alert arrives stays in Wallet, older rules without a saved currency need relinking, the Shopee ⋮ menu needs a demo rule in `Demo.kt`, which would change the Play screenshots), dismissing Money+ notifications (including Shopee's group summary), Remove from Wallet (`DELETE` with a body, Wallet's answers), the sheet's upload pause, whether `pairingMode: existing` turns the sent side into a transfer, notification buttons and Change after the app lock, the 9 pm alarm, the disclosure dialog and battery page, app lock rotation, labels on created records, the new copy and discard actions, category guessing (1.9: the `StdCategory` names, label create and remove, the label error wording; see `docs/research/category-guess.md`).
- Planned payments (1.7): the owner's Settings › Planned payments check showed amounts stored positive with `type`, no occurrences listed even just after marking one paid, and `paymentCount` rising on marking paid while `dueDate` stays. Unverified: the date of the record marking paid makes (`paidBy` looks from 3 days before the due day).
- Edit in Wallet works on the owner's phone.
- Waiting on the owner: dummy samples of non-DuitNow transfer alerts; the Play Console forms and 12-tester closed test; decisions on the USD estimate, the note default and a wider duplicate check.
