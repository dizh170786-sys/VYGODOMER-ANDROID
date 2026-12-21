# FREE / PRO Monetization Plan

Status: approved product direction; technical plan only. No monetization code or UI has been changed.

## 1. Product model

- **FREE**: all currently agreed core calculator features remain available. A small banner ad may be shown at the bottom of the main screen.
- **PRO**: the same app without advertising.
- No interstitial, full-screen, pop-up, or rewarded ads.
- Ads must never cover product cards, the calculation result, history controls, input fields, or action buttons.
- Do not add feature restrictions to FREE without a separate product decision.

## 2. Current app integration points

The app is a native Android `Activity` with programmatically built `LinearLayout` views (not Jetpack Compose).

- Main screen hierarchy is built in `MainActivity.buildScreen()`.
- The lower action controls are built in `buildBottomBar()` and assigned to `bottomBar`.
- The main work area uses weighted height; history and action controls occupy fixed-height regions.
- Existing preferences use `getSharedPreferences("vygodomer_history", ...)`.

Planned UI insertion point: a dedicated, compact ad container immediately **below** the existing bottom action bar. It must be a separate view, not an overlay. The banner container is omitted entirely for PRO users.

Because the app targets small phones, the banner must:
- use an adaptive anchored banner size, constrained to the available screen width;
- have a subtle background matching the active light/dark palette;
- reserve only the height required by the banner;
- disappear while the software keyboard is visible, then return after the keyboard closes;
- never change the existing product-card keyboard positioning behaviour;
- avoid layout jumps when an ad fails to load (show no empty placeholder).

The ad view must not be placed inside the product-card scroll area, result card, history panel, or action-button row.

## 3. Suggested code structure

Keep monetization isolated from calculator logic:

- `MonetizationManager`: creates/loads the banner only for FREE, and releases it with the Activity lifecycle.
- `EntitlementRepository`: exposes a simple state such as `FREE` or `PRO`.
- `BillingRepository`: later connects to Google Play Billing and refreshes purchase state.
- `AdConsentManager`: handles required consent/privacy choices before requesting ads where applicable.

The calculator functions must not depend on the advertising SDK or billing SDK. If either SDK is unavailable or fails, comparison, discount calculation, history, chart, and saving must continue to work.

## 4. PRO entitlement and purchase handling

Preferred initial implementation, if the app is distributed through Google Play: a one-time lifetime PRO unlock. The product ID can be finalized before implementation; no price or product ID is approved yet.

Rules:
- Google Play Billing is the purchase source of truth.
- Query existing purchases on app start and when the app resumes.
- Acknowledge a verified purchase as required by Google Play.
- Keep a local cached entitlement only for fast UI display; do not treat a user-editable preference as proof of purchase.
- Restore purchases after reinstall or on another device using the same Google account.
- If billing is temporarily unavailable, do not erase a previously verified entitlement; retry verification when possible.
- A user who has not purchased PRO remains FREE.

If distribution is outside Google Play, select and document a compatible purchase/verification provider before implementing payment logic. Do not silently substitute an unverified local PRO switch.

## 5. Advertising and privacy

- Use Google Mobile Ads SDK only after the app's distribution and policy requirements have been checked.
- Use Google-provided test ad units during development and testing; never click live ads during testing.
- Request ads only after required consent/privacy handling has completed.
- Keep ad requests limited to the single small banner. No interstitials or rewarded formats.
- Do not send product names, prices, calculations, history entries, or other calculator content to the ad network.
- Provide the required privacy policy and store disclosures before public release.
- If ads cannot load, hide the banner and leave the calculator fully usable.

## 6. Device and performance requirements

The app must remain usable on low-memory Android devices, including the Redmi 9A class of device.

- Initialize advertising after the first screen is displayed, not before calculator UI construction.
- Avoid multiple banner instances and duplicate requests after tab/theme/language rebuilds.
- Destroy/release ad resources with the Activity lifecycle.
- Do not keep a hidden ad view alive while PRO is active.
- Verify keyboard behaviour, scrolling, theme changes, tab changes, rotation/recreation, and app resume on a real device.

## 7. Implementation stages

1. Confirm distribution channel and the PRO purchase type/product ID.
2. Add the entitlement abstraction and a development-only FREE/PRO test path that cannot be mistaken for a real purchase.
3. Add consent/privacy handling and the banner container using test ad units.
4. Connect Google Play Billing and verified PRO entitlement if Google Play is selected.
5. Test FREE and PRO states on a real low-memory Android phone.
6. Replace test ad units only after policy, consent, privacy-policy, and store setup are complete.

## 8. Explicitly out of scope for this plan

- No code changes to `MainActivity.kt` or Gradle dependencies.
- No changes to the agreed emerald design, icons, product cards, history, or keyboard behaviour.
- No live ad requests, real purchases, payment credentials, or release signing.
- No final price, subscription term, or public release date has been selected.
