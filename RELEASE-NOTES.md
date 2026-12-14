# Camera Live Search 1.9 — Android preview

Created by Suresh Kumar Varadachari.

Type the text you want to find, or take/load a ticket or product photo and select its text. Point the live camera at a board, shelf, or sign: matching text receives a box, and short beeps repeat while a match remains visible.

- Portrait text entry and full-screen camera with portrait/landscape switching.
- Zoom slider, flashlight, focus, capture with overlays, gallery, and Android image sharing.
- Spacing and punctuation tolerance; close spellings for letter-only names.
- Strict numeric matching: 1037 matches 10-37 or 1 037, but never accepts 1307.
- A second contrast-enhanced numeric pass improves recognition on colored flight boards, requiring exact agreement at two image scales.
- On-device text recognition with no Internet permission, account, server, or analytics.

## Install

Download `CameraLiveSearch-1.9.apk` and open it on an Android 9 or newer device. Android may require you to allow installation from the browser or file manager you use. This is a development-signed preview, not a Play Store release.

The camera starts near 0.5× where the device supports it; otherwise it uses the closest supported minimum.

## Validation and limits

20 JVM tests and 17 physical Pixel 9a instrumentation tests passed. Android lint completed with no errors. See TEST-RESULTS.md for the observed checks and limits.

Recognition still depends on readable text, lighting, focus, distance, reflections, and camera movement. Benefits for older adults describe the design goal, not a completed user study.

The optional LinkedIn kit includes AI-generated illustrative promos for an airport board, an older American couple finding Tide among other brands at Walmart, and a visible parked-car plate. No retailer or phone-maker endorsement is implied.
