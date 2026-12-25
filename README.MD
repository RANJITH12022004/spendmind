# SpendMind 2.1

A native Android personal-finance ledger built around Indian bank and card SMS. Transactions, account history and analytics stay local; the app has no Internet permission or online account requirement.

## What it does

- **Unified ledger:** bank accounts, credit cards and manual cash/wallet entries; merchant, category, period and account filters.
- **SMS import:** full inbox scan and live alerts with source-message tracing, deduplication and manual review when amounts or categories are uncertain.
- **Accounts:** reported balance snapshots, subsequent estimates, transfer matching and separate credit-card outstanding/available credit.
- **Spending intelligence:** category and merchant habits, actionable roast cards, budgets and savings goals. Investment contributions, insurance, fuel, repayments and cash movement are handled separately where identified.
- **Native UI:** restrained monochrome interface with a licensed Doto display font; no WebView or cloud analytics.

```text
Bank SMS -> parser -> SQLite ledger -> category/account review -> native UI and insights
```

## Build and verify

Requires JDK 17, Android SDK 35 and Build Tools 35.0.0.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

On Windows, use `gradlew.bat`. The debug APK is `app/build/outputs/apk/debug/app-debug.apk`.

**Verification:** [25 automated tests](https://github.com/RANJITH12022004/spendmind/actions/runs/51809691069) and an [Android emulator integration run](https://github.com/RANJITH12022004/spendmind/actions/runs/51810835394) using 28 synthetic SMS across six banks. Re-importing the inbox twice added no duplicate transactions, while genuine repeat payments stayed separate. The emulator also exercised live category prompts and negative balances.

Install on Android 7+ and grant SMS permissions for automatic tracking. Notification permission enables review alerts. Check import counts, confirm unclear categories and compare reported balances to your source SMS before relying on them.

## Limitations

This is a local development build, not a live bank connection or a portfolio valuation service. Missing or changed bank messages can reduce completeness. The parser uses deterministic rules; it does not silently resolve unclear records. An APK signed with a different key cannot update another signing identity in place; preserve existing data before testing.

SMS permissions are subject to distribution policies; the project is intended for local testing, not a claim of Play Store approval.

Built by Ranjith Kumar Dasari.
