# SpendMind 2.0

An Android-native, private financial ledger for Indian bank and card SMS. No online account, bank credentials, remote model or network connection is required. Each financial message is retained locally for traceability. This is a clean 2.0 rebuild; the original v1 sources and APK remain on `main` until the development branch is reviewed.

## What changed

* **Reliable imports:** a complete, repeatable inbox scan (no 500-message cap), multipart incoming SMS, sender-aware bank identification, rupee/INR/comma parsing, masked bank/card accounts, UPI/NEFT/IMPS/RTGS/card/ATM channels, original reference and balances. OTPs and promotions are ignored; failed and pending alerts are traced, not counted as settled transactions. Uncertain directions/amounts are reviewed rather than guessed.
* **Review inbox:** unclear incoming transactions show an in-app dialog when SpendMind is open, and a privacy-preserving Android notification when it is in the background. Notifications open the transaction/category form; full historical scans do not spam notifications. Confirm category, merchant, direction and account; optionally learn a merchant category locally.
* **Unified ledger:** separate per-bank masked accounts, credit cards and manually added cash/wallet accounts. Filter by account, period, merchant, category and payment channel. Each transaction opens its original SMS; repeated alerts with the same strong reference are linked without double-counting. Strong matching between owned accounts uses the same reference, amount and opposing directions. Ambiguous transfer matches require confirmation.
* **Balances:** bank-reported and manual snapshots, estimates from subsequent known-direction records, separate credit-card outstanding and reported available credit. Missing or stale snapshots are clearly labelled. This is not live bank connectivity: it cannot guarantee complete account balances when SMS alerts are missing.
* **Insights:** category and channel breakdowns, income sources, budgets and savings goals, deterministic roast cards and redacted PNG sharing. No raw SMS, account digits or exact amounts appear in share cards.
* **Design:** a lightweight native interface with four tabs, readable typography and system dialogs. No WebView, internet permission, cloud backup or analytics SDK.

## Build

Install Android Studio, JDK 17, Android SDK 35 and Build Tools 35.0.0. Open this repository as a Gradle project and run:

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

On Windows use `gradlew.bat`. The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. A signed production release must use the owner's release key. A separately debug-signed APK may require uninstalling v1 if it was signed with another key (the user accepted a clean 2.0 dataset).

## Test on a phone

1. Install on Android 7+ (API 24+). Open and enable SMS permissions; grant notification permission for category alerts.
2. Import history. Check scan counts, review uncertain messages and verify a few source traces against your SMS app.
3. Add/rename accounts as needed, verify their latest reported balance, and set manual balances only when known.
4. Confirm one unclear transaction; choose its category and account, and test that repeated import does not add another transaction.
5. Send a test bank-format SMS on a test device, foreground and background; confirm the category prompt and notification deep link.
6. Match both sides of a self-transfer and verify analytics exclude it; confirm a refund stays separate from income.
7. Open Insights to generate and share a roast image, check the recipient preview excludes private financial details.

The parser uses deterministic heuristics. Banks can change their SMS format, and Android delivery/notification policies vary. The app intentionally keeps ambiguous financial alerts for manual review. SMS permissions have restricted distribution requirements on Google Play; this development build is intended for local/sideloaded testing, not a claim of Play Store approval.

## v2.1 development
- Native black/white/red interface with Doto (SIL Open Font License); original SpendMind visual identity, not affiliated with Nothing.
- Account, card, savings, investment, and cash movements are separated from consumption. Insurance/fuel and common Indian merchant categories use local rules. Investment figures are recorded contributions/withdrawals, not market value or profit.
- Behavior-based roasts use confirmed discretionary spending, merchant frequency and budgets, with a specific corrective action.
- Inbox import matches the provider row ID and one-to-one live delivery copies; v2 schema migration preserves existing records. Earlier historical duplicates are not silently deleted.
- No Internet permission or external analysis. Use only synthetic data in public demonstrations.
