---
name: design-audit
description: Audit Android Compose screens for usability, accessibility and hidden features. Use when asked to audit or review a screen.
---

1. Read every composable and dialog; list each user action and how a first-time user would find it.
2. Flag hidden actions: unlabeled icons or emoji, tappable cards with no cue, features inside unrelated tabs, colour-only meaning.
3. Check 48dp touch targets, contrast, content descriptions, large font, both languages, empty, loading and error states.
4. Report a table: screen, problem, evidence (file and line), severity, fix. Separate seen-in-code from seen-on-device.
Do not edit code during an audit.

## Checks specific to NewMAT
- The home screen shows the amount still to collect without scrolling.
- Every long-press or swipe action also has a visible button.
- A redesign keeps every figure the screen showed before (Cash, GPay, Earnings, old, less, workers).
- Totals under a list stay low so the list keeps the screen.
