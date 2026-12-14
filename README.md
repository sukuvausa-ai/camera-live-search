# Camera Live Search

A native Android app: type text or read it from a ticket/product photo, then point the live camera at a shelf or sign. Matching words receive boxes and repeated beeps while they remain visible.

Created by **Suresh Kumar Varadachari**. Designed to reduce the effort of finding specific text on crowded boards and shelves, with older adults in mind.

**[Download Android APK 1.9](https://github.com/sukuvausa-ai/camera-live-search/releases/download/v1.9/CameraLiveSearch-1.9.apk)** · **[Release notes](https://github.com/sukuvausa-ai/camera-live-search/releases/tag/v1.9)** · **[Promotional images and LinkedIn copy](marketing/linkedin-kit.md)**

## Install and use

Android 9 or newer. Install the APK from the release link above. This is a development-signed Android preview, not a Play Store release.

1. On launch, a short splash screen shows the new viewfinder/search logo, **Camera Live Search**, and **Suresh Kumar Varadachari**. The same logo is used for the launcher icon.
2. The portrait main menu shows the **app logo** and **Camera Live Search**, followed by the **text box**, **Search**, **Photo search**, and a **gallery icon**. The live camera is off. The logo/title hide while the keyboard is open to leave space for entry; the menu can scroll on smaller screens.
3. Enter a product name, place, or flight number and tap **Search**. Allow camera access when prompted.
4. The camera fills the display, starting at **0.5×** when supported, or the closest supported limit. The tested Pixel 9a reports a minimum of **0.55×**, which is used by default. The **zoom seekbar** shows the current magnification. Tap the preview to focus; pinching also zooms.
5. Use the **rotation icon** beside the seekbar to toggle only the camera between portrait and landscape. The **flashlight icon** turns the rear light on/off where supported. Its appearance reflects the actual torch state.
6. The bottom-center **Back arrow**, or Android Back, releases the camera and returns to portrait text entry with your text preserved. Android Back on the main menu asks **Exit** or **Cancel**. Leaving the app releases the camera and light; returning to active search resumes it. Rotation resets to wide zoom; image review and ordinary background/resume preserve your camera zoom.

## Capture, gallery, and share

- Tap the **capture icon** to save the displayed camera view with its current zoom and visible match boxes. The controls are excluded. A small footer contains the logo, **Camera Live Search**, and **Suresh Kumar Varadachari**.
- The saved image opens in a viewer. **Pinch** to zoom, **drag** to pan, and **double tap** to zoom/reset. The viewer's Back arrow or Android Back returns to the camera/menu that opened it.
- The **gallery icon** is available in the camera and main menu. Open **Last capture**, or **Choose picture** to use Android's photo picker. Existing selected pictures are viewed without changing their original pixels.
- Tap the viewer's **Share icon** to open Android's share sheet. Choose an installed social or messaging app and finish sharing there. The caption contains only the app name and your name; no download URL or automatic posting is added. Captured images also retain the branding footer if a receiving app omits the caption.
- On Android 10+, captures appear in **Pictures/Camera Live Search**. Android 9 stores them privately in the app, accessible through Last capture and Share. Capture uses the preview's pixel dimensions, rather than the camera sensor's maximum photo resolution.

For a flight ticket or product photo:

1. Tap **Photo search**, then **Take photo** or **Load photo**.
2. Photograph the ticket/product or choose an existing image.
3. Choose the recognized flight number, product name, or other text. Flight-number candidates appear first. You can edit the selection.
4. Tap **Find in camera** to start live matching for that text.

The photo supplies readable text; the app does not identify a product by packaging appearance or look up booking details. Existing photos are left unchanged. A newly captured private reference file is deleted after reading or cancellation. Recognized text choices survive activity recreation; an interrupted image-reading operation may need to be repeated.

## Matching and sound

- Case, accents, punctuation, and spacing are ignored: **San Diego**, **sandiego**, and **SAN-DIEGO** are equivalent, as are **AA123** and **AA 123**.
- Equivalent matches get mint boxes. Letter-only searches can also show close spellings and OCR mistakes in amber boxes labeled **Similar**. For example, **San Digo** can find **San Diego**.
- **Number searches preserve every digit and its order.** Searching **1037** matches **1037**, **10-37**, **10 37**, **1-037**, or **1 037**. It rejects **1307**, **1038**, missing digits, and extra digits. This strict normalized matching also applies to alphanumeric identifiers such as flight numbers: **AA1037** matches **AA 10-37**, but not **AA1307** or **AA10370**.
- Numeric searches can re-examine nearby OCR candidates as cropped, contrast-enhanced images from the live preview. This helps with light text on colored boards, where the first pass can misread a digit. Two different image scales must independently read the exact requested identifier before a refined box is accepted. It does not replace wrong digits in OCR text or relax numeric matching. Hold steady briefly for this second pass.
- Letter-only queries of 3–5 normalized characters allow one inserted, missing, substituted, or adjacent swapped letter; 6–10 allow two changes; longer queries allow three. One- or two-character queries require equivalent normalized text. Queries containing any digit never use spelling tolerance.
- Matching compares whole OCR elements or adjacent elements on one line. It uses readable Latin-script text and digits, rather than product appearance or semantic meaning.
- Short beeps repeat while fresh camera results contain a match, including a Similar match, with at least 700 ms between beeps. No-match frames do not beep. Beeping stops when matches disappear, results stop arriving, you press Back, or the app leaves the foreground.
- Sound uses Android's notification audio stream and respects its volume, silent mode, and system sound restrictions. The app does not change system volume.
- Recognition processes up to approximately four frames per second. Old boxes expire after 750 ms if results stop arriving. Move closer, focus, and hold steady when text is small, blurry, angled, or reflective.
- The secondary numeric pass runs in the background, processes at most three cropped candidates at a time, and is invalidated when zoom or layout changes. Its confirmed boxes are merged with the latest primary result for up to 900 ms. Live preview images used for refinement stay in memory and are not saved.

## Privacy

The bundled ML Kit model works on the device, including on first launch. There is no Internet or network-state permission, microphone access, video recording, server, account, or analytics. Only camera access is requested; existing images are read through Android's selected-image grant. Live frames remain in memory unless you press Capture. Saving a capture is an explicit user action; sharing happens only through Android's chooser. No broad photo-library permission is requested.

Reference images are decoded in memory, capped at 2048 pixels on their longest side. Captured reference photos use private temporary cache files, deleted after reading or cancellation; an interrupted process can leave a temporary file until Android clears the cache or the app is removed. The external camera/photo-provider and sharing apps have their own behavior. Search text is retained in activity state; the last capture's URI is stored locally for Gallery.

## Build and verify

Use JDK 17+, Android SDK 36, and the included Gradle wrapper. Set the SDK path in your own `local.properties`, or open this directory in Android Studio and let it configure your SDK location.

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
```

```powershell
adb -s DEVICE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s DEVICE_SERIAL install -t -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s DEVICE_SERIAL shell am instrument -w com.textfinder.app.test/androidx.test.runner.AndroidJUnitRunner
```

The existing application ID is retained so this updates the previous Text Finder installation. See [TEST-RESULTS.md](TEST-RESULTS.md) for observed verification.

Recognition uses Google's [bundled Text Recognition v2](https://developers.google.com/ml-kit/vision/text-recognition/v2/android). CameraX's [ML Kit Analyzer](https://developer.android.com/media/camera/camerax/mlkitanalyzer) maps recognition results to the camera preview.

Overlay captures use [PreviewView.getBitmap](https://developer.android.com/reference/androidx/camera/view/PreviewView#getBitmap()) to preserve the displayed preview dimensions and transformations. Sharing uses Android's [image-sharing intents](https://developer.android.com/training/sharing/send).
