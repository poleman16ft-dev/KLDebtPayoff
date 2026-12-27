# Changelog

## v1.1.6 (versionCode 8) - 2026-12-27
- Each time the app opens it looks on GitHub for a newer version. Not for Google Play installs.
- New setting: download and install automatically (the default), just check and tell me, or off.
- New matching KL crown logo.

## v1.1.5 (versionCode 7) - 2026-12-27
- New look for the crown logo and app icon: the letters, blue color, glow and crown now match across all the KL apps.

## v1.1.4 (versionCode 6) - 2026-12-11
- New app icon: the crown "Debt" logo. The image was only resized to fit the square icon (no cropping or changes), on its own light-grey background.

## v1.1.3 (versionCode 5) - 2026-12-05
- Now targets Android API 36 (required by Google Play for new releases). No visible changes.

## v1.1.2 (versionCode 4) - 2026-12-05
- Banner ad moved to the very bottom of the debt screen, below the Tracker / What-If bar.
- Tracker / What-If bar background is shorter (64dp instead of 80dp); button size unchanged.

## v1.1.1 (versionCode 3) - 2026-12-05
- Banner ad now uses the real AdMob ids (new "KL Debt Payoff" app and "Debt Payoff Banner" unit in the KL Ventures AdMob account).
- Ad serving stays limited until the app is linked to its Google Play listing in AdMob (Apps > Add store).
- Do not tap your own ads. For development use Google's test ids (listed in a comment in `app/build.gradle.kts`).

## v1.1.0 (versionCode 2) - 2026-12-05
- Banner ad (AdMob) at the bottom of every screen, above the tab bar on a debt.
- Uses Google TEST ad ids until the AdMob account is approved. Swap `admobAppId` and `BANNER_AD_UNIT_ID` in `app/build.gradle.kts` before going to production.
- Built as an Android App Bundle (.aab) for Google Play, plus the APK for sideloading.

## v1.0.0 (versionCode 1) - 2026-12-05
First release.

- Debts list with total owed and interest cost per day / month; add several debts.
- **Tracker tab** (live values):
  - Live balance with daily interest accrual (APR/365, compounding daily), auto-refreshing, with timestamp.
  - Log payments, extra payments, new charges, and statement balances (to sync with the real statement).
  - Total paid, extra paid, interest accrued, interest per day, progress bar.
  - Estimated debt-free date, time left and remaining interest at your usual payment.
  - History with delete + Undo.
- **What-If tab** (sandbox, never changes real data):
  - Pre-filled from the tracker; edit balance, APR, payment freely.
  - Extra monthly payment (slider, chips, exact field) and one-time lump sum in any month.
  - Current plan vs with-extras: time, payoff date, total interest, total paid, savings.
  - Balance-over-time chart, side-by-side table of extra amounts, "pay it off in N months" calculator, full schedule.
  - Warns when a payment doesn't cover the interest.
- Deleted debts go to "Recently deleted" and can be restored.
- 21 unit tests on the payoff math and storage.
