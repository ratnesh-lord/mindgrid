# Publishing Grid Gym on Google Play

A checklist for the parts only the account owner can do. Everything else is already in the repo: the
signed App Bundle comes from CI, the privacy policy is [PRIVACY.md](../PRIVACY.md), and the listing text
and graphics are in [store/](../store/).

| | |
|---|---|
| App name | Grid Gym: Logic Puzzles |
| Package name (permanent) | `io.github.ratnesh_lord.gridgym` |
| In-app product ID | `grid_gym_plus` (one-time, cosmetic) |
| Privacy policy URL | https://github.com/ratnesh-lord/mindgrid/blob/main/PRIVACY.md |
| Category | Game → Puzzle |
| Upload file | `grid-gym-play.aab` from the [latest release](https://github.com/ratnesh-lord/mindgrid/releases/latest) |

## 1. Developer account

1. Sign up at [play.google.com/console](https://play.google.com/console) as a **personal** account. It costs
   US$25 once and needs an ID check. An organisation account skips the testing rule in step 5 but needs a
   D-U-N-S number.
2. Add a **payments profile** (Setup → Payments profile). Selling Grid Gym Plus needs it.

## 2. Turn on the Play build in CI

Add the two repository secrets from the key files you were sent
(GitHub → repository Settings → Secrets and variables → Actions):

* `UPLOAD_KEYSTORE_PASSWORD`
* `UPLOAD_KEYSTORE_BASE64`

The next push to `main` (or re-running the latest workflow) attaches `grid-gym-play.aab` to the latest
release. If that run fails at *Restore the Play upload key*, its error says which secret to paste again
(on a phone, check that the selection covers the whole password). Stray spaces and line breaks are
ignored. Keep the key files private. If the upload key is ever lost, Play support can reset it.

## 3. Create the app

Play Console → **Create app**: name *Grid Gym: Logic Puzzles*, default language English, **Game**,
**Free**, accept the declarations. On the first upload, keep **Play App Signing** with a
Google-generated app signing key (the default).

## 4. App content (Policy → App content)

| Section | Answer |
|---|---|
| Privacy policy | the URL above |
| App access | All functionality is available without special access |
| Ads | No, the app doesn't contain ads |
| Content rating | Category *Game*. No violence, sexuality, language, drugs, crude humour or gambling. Users can't chat or share content, no location sharing, no unrestricted internet. Digital purchases: **yes**. The usual result is *Everyone* / PEGI 3 |
| Target audience | 13–15, 16–17 and 18+. Leaving out under-13s keeps the app out of the stricter Families programme |
| Data safety | See the answers below |
| Advertising ID | No |
| News, government, financial, health | No / none |

### Data safety answers

The cautious reading, since Google leaves the call to the developer. The game sends nothing itself;
only the optional purchase involves data, and Google Play processes it.

* Does your app collect or share any of the required user data types? **Yes**
* Is all of the user data collected by your app encrypted in transit? **Yes** (it only goes through
  Google Play's encrypted connection)
* Do you provide a way for users to request that their data is deleted? **No**: the developer holds no
  data. Progress lives on the phone and can be wiped with Settings → Reset progress.
* Data types: only **Financial info → Purchase history**, with these answers:
  * Collected: yes. Shared: no.
  * Processed ephemerally: no.
  * Required or optional: required.
  * Purpose: App functionality (it unlocks Plus).
* Every other data type: not collected.

## 5. Closed test (required for new personal accounts)

1. Testing → **Closed testing** → create a track, upload `grid-gym-play.aab`, and add release notes.
2. Testers: create an email list with **at least 12** Google accounts (friends and family with Android
   phones). Each tester must open the opt-in link, accept, and install from Play. Sideloaded APKs don't
   count.
3. Keep at least 12 testers opted in for **14 days in a row**. The clock stalls if the count drops below 12.
4. Ship an update or two during the test (any push to `main` produces a new bundle with a higher version
   code). When you apply for production you're asked what you learned from testing.

Internal testing is useful for your own quick checks, but it doesn't count toward the 14 days.

## 6. The one-time upgrade (Monetize with Play → Products → One-time products)

Create a product (older consoles call these *In-app products*):

* Product ID: **`grid_gym_plus`** (exactly this; IDs can't be reused)
* Name: *Grid Gym Plus*
* Description: *Unlock every colour theme now, plus two exclusive themes. Cosmetic only.*
* One purchase option of type **Buy**, left as the *backwards-compatible* option (the default). The app
  reads that option's price.
* Price: your choice, for example ₹199 or US$2.99. Play converts it for other countries.
* Then **Activate** it.

To test buying without being charged, add your Gmail under Setup → **License testing**. The upgrade card
appears in the app's Settings only when Play offers the product, so it's invisible in sideloaded builds.

## 7. Store listing (Grow → Store presence → Main store listing)

* Text: copy from [store/listing.md](../store/listing.md).
* App icon: `store/icon-512.png`
* Feature graphic: `store/feature-graphic-1024x500.png`
* Phone screenshots: `store/screenshots/*.png` (1080×1920, within Play's 2:1 limit)
* Contact email: required (shown publicly on the listing).

## 8. Production

After 14 days: Dashboard → **Apply for production**, answer the questions about the test, then promote
the closed-test release to Production. Review usually takes a few days.

## Good to know

* **Two app IDs.** The sideload APK from GitHub (`com.mindgrid.app`) and the Play app
  (`io.github.ratnesh_lord.gridgym`) are separate apps, so both can be installed. Progress doesn't move
  between them.
* **Updates.** Every push to `main` builds a new bundle with a higher version code; upload it as a new
  release on whichever track you're using.
* **Public repo.** The source code is public (all rights reserved, no licence). If you'd rather keep it
  private once you sell the upgrade, move PRIVACY.md somewhere public first (the policy URL must stay
  reachable). Private repos also have limited free CI minutes.
* **Requirements already met:** targets Android 16 (API 36), Play Billing Library 9.1, 64-bit native
  libraries, App Bundle format.
