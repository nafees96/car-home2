# Cape Radio: Google Play launch pack

Not legal advice. Have a South African attorney read the policy, the terms and the content-rights question below before you publish.

## 0. Blocker to solve first: station content and a subscription
Cape Radio plays streams that belong to other people (Kfm is owned by Primedia; Voice of the Cape by the Muslim Broadcasting Corporation). Google Play's Intellectual Property policy says you must have the licences or permissions for the content in your app and listing, and that saying an app is "unofficial" does not fix it. Charging a subscription makes this more sensitive, because you would be earning money from someone else's stream and brand.

Safer routes, in order:
1. Get written permission from each station (or its owner) to carry their stream and use their name and logo. Many community stations say yes. Keep the emails.
2. Make the subscription pay for your own features (no ads, themes, sync, car display extras) and not for access to stations. State that clearly in the listing and the terms (already in the draft terms).
3. Use each station's official app stream or API where one exists, and drop stations that refuse.
4. Do not use a station's name or logo in the store listing, icon or screenshots without permission.
Also check radio and music licensing (for South African broadcasts: SAMRO and SAMPRA) with your attorney.

## 1. Account
- Google Play Console developer account: one-time US$25 registration fee, with identity verification.
- A personal account created after 13 November 2023 must run a closed test with at least 12 testers opted in for 14 continuous days before you can apply for production. An organisation account is exempt, but needs a D-U-N-S number.
- Set up a merchant (payments) profile to sell subscriptions.

## 2. App changes still needed before upload
- Target Android 16 (API 36): Google requires new apps and updates to target API 36 since 31 August 2026 (Cape Radio is on 34 now).
- Upload an Android App Bundle (.aab) signed by Play App Signing. The keystore in this repo has a public password (carhome123) and must never be used for a Play release. Create a private upload key and keep it safe.
- Add Google Play Billing (subscription screen, restore purchases, "Manage subscription" link) and create the subscription product in Play Console.
- Add an in-app About screen with links to the Privacy Policy and Terms, and the support email.
- Remove "Unknown sources" instructions from the app once it is on Play.
- Follow the Android for Cars app quality rules for media apps: test in Android Auto, the desktop head unit and with steering-wheel controls.
- Replace the free directory dependency risk: keep a fallback list of official station stream links.

## 3. Host the policy pages (required)
Play needs a public privacy-policy URL. The pages are in /docs. In the GitHub repo: Settings → Pages → Branch main, folder /docs. The policy will be at https://nafees96.github.io/car-home2/privacy.html (fill in the [BRACKETS] first).

## 4. Play Console forms
- **Data safety**, based on the app as it is now (update it if you add billing, ads or analytics):
  - Collects or shares data: the app itself collects no personal data and has no accounts.
  - Data sent off the device: IP address and basic request details reach third-party servers (station, directory, logo host) as a normal part of streaming. Declare "IP address" under device or other IDs only if Google's form tells you that this counts; an attorney or Google's guidance decides.
  - Encryption in transit: mostly yes, but some stations stream over plain HTTP, so answer carefully.
  - Data deletion: nothing stored by you; local data is deleted on uninstall.
  - If you add Play Billing: purchase history is handled by Google.
- **Content rating:** answer the IARC questionnaire: the app shows user-selectable third-party radio content. Expect a rating for "unrestricted internet content".
- **Target audience:** 13+ or 18+, not children.
- **Ads:** declare "No ads" unless you add them.
- **App access:** no login needed.
- **Subscriptions:** show price and renewal clearly; add the cancel instructions.
- **News / government / health declarations:** not applicable.

## 5. Store listing draft
**Title (max 30):** Cape Radio: Western Cape FM
**Short description (max 80):** Kfm, Voice of the Cape and more Western Cape radio, in your phone and car.
**Full description:**
Cape Radio puts Western Cape radio in one sleek app. Tap a station and listen live, see its logo fill your screen, and save your favourites.

• 91.3 and 94.5 presets, ready to go
• Western Cape stations gathered in one list
• Favourites you can reach in a tap
• Works in Android Auto with a simple browse list and a favourite button
• Reconnects by itself if the signal drops
• No account, no sign-up

Cape Radio is an independent player. Station names, logos and programmes belong to their owners and are not affiliated with or endorsed by Cape Radio. Streaming uses mobile data.

**Graphics needed:** 512×512 icon, 1024×500 feature graphic, 2 to 8 phone screenshots, Android Auto screenshots if available. Do not show a station's logo or name in the graphics without permission.

## 6. Steps in order
1. Solve section 0 (permissions).
2. Create the Play Console account and payments profile.
3. Finish the app changes in section 2.
4. Enable GitHub Pages and fill in the policy and terms.
5. Create the app, upload to a closed test, invite 12+ testers, run 14 days.
6. Fill in the forms (section 4), add the subscription, apply for production.
7. Release, then monitor reviews and any rights-holder complaints.
