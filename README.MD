# SpendMind

Personal finance tracking from Indian bank and card SMS, with local transaction history, spending insights and category review on Android.

**Latest development:** [SpendMind 2.1 — native Android rebuild](https://github.com/RANJITH12022004/spendmind/tree/rox/prd-development) · [Android build](https://github.com/RANJITH12022004/spendmind/actions/runs/51809691069) · [Emulator verification and screenshots](https://github.com/RANJITH12022004/spendmind/actions/runs/51810835394)

## Current branches

- **`main` (v1):** original Java / SQLite implementation with a WebView dashboard, bank-SMS parsing, transaction editing, category rules, budgets and savings goals.
- **`rox/prd-development` (v2.1):** native Android UI, unified bank and card ledger, source-message tracing, balance snapshots, transfer matching, editable transaction review, merchant categorization and actionable spending-habit cards. Savings, investments, card repayments and cash movement are accounted for separately from ordinary spending.

The latest branch passed 25 automated unit tests and an Android emulator run using 28 synthetic financial SMS across six banks. Two full inbox re-imports did not add duplicates; genuinely repeated payments remained distinct.

## How it works

```text
Bank SMS -> local parser -> transaction review -> SQLite ledger -> on-device insights
```

The application does not connect directly to bank accounts. Accuracy depends on the available alerts and recognized formats; uncertain entries require manual review. Investment contributions are not live portfolio values.

## Try the app

- **Current native build:** follow the Gradle build instructions in the [development branch](https://github.com/RANJITH12022004/spendmind/tree/rox/prd-development).
- **Original v1 APK:** [Spend Mind.apk](./Spend%20Mind.apk) is checked in on this branch. The v1 source files are retained as an earlier snapshot rather than a complete Gradle project.

The app requires Android SMS permission for automatic tracking. A debug APK may use a different signing key from another installed build; do not uninstall a version containing data you need just to test it. This is a personal development project with local/sideloaded testing, not a claim of Google Play approval.

Built by Ranjith Kumar Dasari.
