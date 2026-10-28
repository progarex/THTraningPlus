# Tip Jar ("Support the developer")

The app is free. **Settings › Support the developer** (the first Settings option) lets users leave optional tips through
Google Play. Tips are **consumable one-time products**: they unlock nothing, and users can buy the same tier as often
as they like.

## Where the code lives

| File | Purpose |
| --- | --- |
| `apps/android/gradle/libs.versions.toml` | `play-billing = "9.1.0"` → `com.android.billingclient:billing` |
| `apps/android/settings.gradle.kts` | `include(":feature:support")` |
| `apps/android/feature/support/build.gradle.kts` | Module dependencies (billing, Compose, lifecycle) |
| `feature/support/.../TipProducts.kt` | `TipTier` product IDs, `TipOffer`, connection/failure/event models |
| `feature/support/.../BillingManager.kt` | `TipBilling` interface, `BillingManager` (BillingClient lifecycle, product query, checkout, `consumeAsync`), `PendingTipStore`, `TipJarStartup` |
| `feature/support/.../TipJarViewModel.kt` | UI state (`TipJarUiState`) and actions |
| `feature/support/.../TipJarScreen.kt` | Compose screen, loading/unavailable states, thank-you dialog, EN/ES texts |
| `feature/support/src/test/.../TipJarViewModelTest.kt` | Unit tests using a fake `TipBilling` |
| `feature/workouts/.../OpenTrainingApp.kt` | Settings button `settings-support` and the `support` route |
| `app/.../MainActivity.kt` | `TipJarStartup.reconcileIfNeeded(this)` on cold start |
| `app/src/androidTest/.../TipJarUiTest.kt` | Device test for Settings order, equal widths and navigation |

The `com.android.vending.BILLING` permission is merged automatically from the billing library.

## How a tip works

1. The screen connects `BillingClient`, with automatic service reconnection plus up to 3 retries with backoff. If Google
   Play is missing, outdated or blocked, it shows an "unavailable" card with **Try again**.
2. It queries `tip_coffee`, `tip_meal` and `tip_generous`, then shows the localized price from Google Play on each card,
   e.g. `$1.99 · Buy me a coffee`.
3. Tapping a card launches the Google Play checkout.
4. `PURCHASED` → `consumeAsync()`. The purchase is **never acknowledged**: consuming both acknowledges it and makes the
   tier buyable again. After consumption the thank-you dialog appears.
5. `PENDING` (e.g. cash or bank transfer) → the screen shows a pending note. The purchase is consumed and thanked once
   it is confirmed, when the screen resumes or on the next app start.
6. Cancelled → a neutral snackbar. Failures (declined, network, unavailable product) → a friendly, localized snackbar.
   Nothing crashes.

Google Play refunds purchases that aren't acknowledged or consumed within **3 days**. To prevent that, any purchase
left unfinished (pending, or a consume that failed) sets a local flag. On the next cold start `TipJarStartup`
consumes it in the background. Without the flag, the app makes no Google Play call at startup.

No server verification is used, because tips unlock no content or entitlement.

## Google Play Console setup

1. Make sure a **payments (merchant) profile** is linked: *Settings › Payments profile*.
2. Upload a build that contains the billing library to any testing track (internal testing is enough). In-app products
   can't be created until such a build exists.
3. Go to *Monetize with Play › Products › One-time products* and create three products. The IDs must match
   `TipTier` and can never be changed or reused:

   | Product ID | Name (EN / ES) | Suggested price |
   | --- | --- | --- |
   | `tip_coffee` | Buy me a coffee / Invítame un café | 1.99 USD / 1.99 EUR |
   | `tip_meal` | Buy me a meal / Invítame a comer | 4.99 USD / 4.99 EUR |
   | `tip_generous` | Generous tip / Propina generosa | 14.99 USD / 14.99 EUR |

   Set the price once and let Play Console convert it for other countries, or set prices per country. Add a
   *purchase option* (buy) and **activate** each product.

   Product images are in [`assets/store/tip-products/`](../assets/store/tip-products/): `tip_coffee.png` (coffee),
   `tip_meal.png` (meal), and `tip_generous.png` (heart). Upload the matching image to each product.
   Each is a text-free, unbranded 1024×1024, 32-bit RGBA PNG under 8 MB.

4. The store listing will show "Contains in-app purchases". In **Data safety**, declare *Financial info › Purchase
   history* as collected by Google Play if required. The app itself doesn't store any payment data.

The IDs are currency-neutral, so each country sees its own local price. To add a tier, add an entry to `TipTier` and
create the matching product.

## Testing

- Add tester accounts under *Settings › License testing*. Testers can pay with the test cards ("always approves",
  "always declines", "slow card" for pending purchases) without being charged.
- Install the app from the testing track opt-in link (or sideload a build with the same `applicationId` and version
  code ≤ the uploaded one) on a device signed in with a tester account.
- Check that you can tip the same tier twice, cancel, get declined (snackbar), complete a slow-card pending purchase
  (pending note, then thanks), and use airplane mode (unavailable card, then **Try again**).
- Emulators without the Play Store show the "unavailable" state. That is the expected behaviour and is covered by
  `TipJarUiTest`.
- `./gradlew :feature:support:testDebugUnitTest` runs the ViewModel and mapping tests.
