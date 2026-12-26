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

- Does your app collect or share any of the required user data types? **No**
- Is all of the user data collected by your app encrypted in transit? Not applicable (no data collected).
- Data deletion request: not applicable.
- Reason this is accurate: no INTERNET permission, no analytics/ads/crash libraries; files are only read/written through the system file picker.

## Other declarations

- Ads: **No** · App access: **no login, all features available** · Target audience: **13+ / everyone** (no child-directed content)
- Category: **Tools** (or Lifestyle) · Contact email: your own (required, shown publicly)
- Content rating questionnaire: all answers "No" (no violence, user-generated sharing, location, purchases).
