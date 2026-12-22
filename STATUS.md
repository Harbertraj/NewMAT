# NewMAT: original prompt vs. this code
Checked by reading the code. Not compiled or run.

| Step | Status | Gaps |
|---|---|---|
| 0 Android CLI and skills | Not done | |
| 1 Tech stack | Partial | No Hilt, Navigation Compose, DataStore, ViewModel or repository layer |
| 2 Shop master | Mostly | Location is free text, not validated; duplicates checked by name only |
| 3 Calendar and daily sheet | Mostly | Copy Previous saves first, edit afterwards |
| 4 Calculator | Done | |
| 5 Daily checklist | Done | |
| 6 Wallet | Changed on request | Daily wallet; no manual adjustment or usage, no transaction table |
| 7 Search, filters, totals | Done | |
| 8 Wallet screen | Partial | No per-shop screen (use search) |
| 9 UI | Partial | Top tabs, not bottom navigation; no undo; calendar weekdays English only |
| 10 Backup and restore | Done | |
| 11 Database | Partial | No DailySheet entity or migrations |
| 12 Tests | Minimal | Logic tests only; no database or UI tests |
| 13-14 Build and delivery | Not verified | No gradlew scripts, lint or APK; GitHub Actions builds the APK |
