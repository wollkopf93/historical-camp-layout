# Play Store listing

Texts and pictures are in `metadata/`, one folder per language (`de-DE`, `en-US`), in the layout fastlane expects:

- `title.txt` (max 30 characters), `short_description.txt` (max 80), `full_description.txt` (max 4000)
- `images/phoneScreenshots/` (1080×1920, shown in the order of their names), `images/featureGraphic.png` (1024×500)

The app icon `icon-512.png` (512×512) is set by hand in the Play Console.
Privacy policy URL: https://wollkopf93.github.io/historical-camp-layout/privacy.html

## Uploading

Actions → "Play Store listing" → Run workflow. Without a tick at "publish" Google only checks the texts and pictures and
nothing changes. With it they replace the ones in the Play Console, and Google may put them online after its review.
It uploads no app version. Don't run it while a release is uploading: Google keeps only one open change per account.

## New pictures

```
SCREENSHOT_DIR=/tmp/store ./gradlew :composeApp:jvmTest --tests '*StoreScreenshots*'
python .github/scripts/store_screenshots.py /tmp/store
```

The camps in them are made up (`StoreScreenshots.kt`); the captions are in the script. It needs Pillow.

## Data safety form (Play Console → App content)

These answers belong to the first version with "Devices and groups". Until that one is out, the form stays as it is: no data
collected. Google reviews the form together with the app, and its answers must be true for every version that is still offered,
test tracks included.

- Does your app collect or share any of the required user data types? **Yes**
- Is all of the user data collected by your app encrypted in transit? **Yes** (Firebase and Google sign-in use HTTPS)
- Ways to create an account: **OAuth** (Google)
- Link to delete the account: https://wollkopf93.github.io/historical-camp-layout/privacy.html#delete-account
- Can users have some data deleted without deleting the account? **Yes**: deleting a camp, "Stop sharing", "Delete group"
- Shared with third parties: **No** for every type. Google works on our behalf, and a group sees only what its members share.

| Data type | Collected | Required or optional | Purpose | Why |
|---|---|---|---|---|
| Personal info: Name | yes | optional | app functionality, account management | name from the Google account; names of the people in a camp and of tent owners |
| Personal info: Email address | yes | optional | account management | from the Google account |
| Personal info: User IDs | yes | optional | app functionality, account management | Firebase account id |
| Personal info: Other info | yes | optional | app functionality | whether somebody in a camp is a child |
| App activity: Other user-generated content | yes | optional | app functionality | plans, places, dates, notes, group names |

Nothing is processed only ephemerally. All of it is optional because the app works without signing in.

- The names of people, tents and owners in a camp count as collected although they are encrypted: the key is on the server too, so Google's
  exception for end-to-end encryption doesn't apply. Don't call them end-to-end encrypted anywhere.
- Firebase also sees the IP address and the system version when signing in. Firebase says it uses them for security and never links
  the version to a user; check its [list](https://firebase.google.com/docs/android/play-data-disclosure) again before sending the form.

## Other declarations

- Ads: **No** · Target audience: **13+** (no child-directed content). Decide before the release whether signing in should be for 16
  and older.
- App access: **all features available without special access**, but say that "Devices and groups" needs any Google account.
- Category: **Tools** (or Lifestyle) · Contact email: your own (required, shown publicly)
- Content rating questionnaire: answer it again. Groups let users exchange content (camp names, notes) with people they invited;
  there is no public content and no chat. No violence, location or purchases.

## Before the version with sync is released

1. Every "TO FILL IN" and "NOCH EINTRAGEN" in `docs/privacy.html` and `docs/de/privacy.html` is filled in.
2. Put the privacy policy online, then send the data safety form, then the app, then the store texts.
