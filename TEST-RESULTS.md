# Observed verification

Tested December 13, 2026, with a Google Pixel 9a. App: **Camera Live Search**, development APK `CameraLiveSearch-1.9.apk`.

| Check | Result |
| --- | --- |
| APK and instrumentation builds | Passed |
| JVM matching and feedback tests | 20 passed, 0 failed |
| Physical-device instrumentation | 17 passed, 0 failed |
| Android lint | Passed with no errors; warnings include tool updates, portrait entry orientation, English-only strings, and backup metadata |

The seventeen text-matching tests cover space/punctuation/case equivalence, San Diego/sandiego, close word spellings and OCR errors, strict numeric/alphanumeric identifiers, blank queries, accent normalization, overlap prevention, short-query limits, and rejection of dissimilar cities. Numeric cases verify all requested forms of 1037, split OCR elements, rejection of 1307 and other reordered/changed/missing/extra digits, and exact flight identifiers. Three feedback tests verify repeating beeps at a minimum interval of 700 ms while matches remain present, silence on no-match frames, reacquisition timing, and reset for a new search.

The seventeen instrumentation tests cover:

1. Real bundled OCR on a generated fixture containing Tide, flight numbers, and SAN DIEGO. Equivalent flight numbers match without accepting longer flight numbers; letter-only close city spellings can still produce Similar matches.
2. A blank frame producing no matches.
3. Box rendering at OCR coordinates and stale-box expiry.
4. Physical camera OCR frames, stopping in the background, resuming, and activity recreation.
5. Portrait main menu displaying the app logo and Camera Live Search name with Search, Photo search, and gallery; no camera preview or running camera; and preserved input after recreation.
6. Search opening an edge-to-edge camera with Back, flashlight, rotate, capture, and gallery icons; bottom-center Back placement; recreation; and return to entry with the camera released.
7. The seekbar changing real camera zoom and synchronizing with camera zoom-state updates. The default is the minimum supported ratio closest to 0.5×. The Pixel reports a minimum of 0.5500778×, a maximum of 8×, and an observed default of 0.5500778×, shown as 0.55×.
8. Switching only the full-screen camera between portrait and landscape, remembering its orientation, and returning to portrait entry through both Back paths.
9. Photo search showing Take photo and Load photo, decoding a generated ticket reference, selecting AA 123 from its recognized text, starting live camera search, and deleting the temporary file afterward.
10. The splash screen displaying the original logo and Suresh Kumar Varadachari, then automatically opening the entry screen. A saved [splash preview](docs/splash-screen.png) was rendered on the device.
11. Main-menu Android Back opening an exit confirmation, Cancel retaining the text/menu, and Exit finishing the activity.
12. The flashlight icon turning the physical Pixel torch on and back off.
13. Capture at 2× preserving the preview dimensions and visible overlay pixels in a saved JPEG, adding the branding footer, and opening the image viewer. Double-tap zoom and drag panning change the displayed image transform. The share intent contains the JPEG URI, read permission, and exactly the app name and author's name. The share button launches Android's chooser, intercepted by the test so nothing is posted. Back returns to the camera with 2× zoom preserved. The test deletes its own captured MediaStore image afterward.
14. Gallery launching Android's image-selection contract, receiving a generated test image, opening the viewer rather than OCR search, and returning to the main menu with text preserved. The external picker is replaced with a test response for this check.
15. Real bundled OCR on rows containing 1037, 10-37, 10 37, 1-037, 1 037, 1307, 1038, and 103. Each of the five equivalent query formats finds only the first five rows, with no Similar classification or boxes on incorrect numbers.
16. Regression from the user's actual live flight-board frame. The original full-frame OCR read the Cape Air 1037 row as 1097. The cropped contrast pass independently reads 1037 at two scales and maps the resulting box back to that row. [Corrected frame](docs/live-board-fixed.png). The input fixture lives only in the instrumentation APK, not the user APK.
17. Numeric refinement on actual images of 1307, 1038, and 1097, verifying that searching 1037 does not turn these wrong numbers into matches.

Output: [device-test-output.txt](device-test-output.txt). Build and JVM reports are under `app/build/reports`.

[The overlay image](docs/ocr-overlay-test.png) is real OCR drawn over a generated fixture, rather than a live airport photograph.

Real shelves and airport boards still need trials across different lighting, reflections, fonts, distances, and motion. The external reference-camera shutter, system photo-picker UI, and completion of sharing within individual social apps need a manual trial. Nothing was sent to a third party during testing. Feedback timing is tested as application logic; actual beep audibility depends on the phone's notification volume and sound restrictions. System volume and silent-mode settings are left unchanged.
