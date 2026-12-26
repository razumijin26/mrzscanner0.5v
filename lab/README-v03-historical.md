# Arrival Desk Capture 0.3 — Android scanner and remote camera laboratory

**Build candidate, not a production release.** Keep your working v0.2 APK. This package is the complete Android source and existing recognition lab, not an installable APK. Debug package `com.arrivaldesk.capture.lab03` installs separately.

## Changes from 0.2

- Tap the phone preview at any time, including while MRZ or portrait recognition is running. Open **Camera controls** for Refocus, Lock, Auto, zoom, exposure compensation, manual distance if supported, and flashlight. Moving the manual focus slider switches the lens to manual mode; Auto restores automatic focus. CameraX reports whether focusing succeeded. Actual focus modes and ranges depend on the selected camera and device.
- **Connect PC** hosts a local browser interface on the phone. The browser shows the rotated, viewport-cropped analysis frame (not a screenshot), guides, the latest raw MRZ region before each reader's preprocessing, recognition status, rejection reason, focus state and quality measures. Click the browser image to focus; control the same scan and camera settings there. OCR text/barcode/portrait results remain in the phone review UI; no automatic OPERA transfer.
- The preview and quality lane is separate from MRZ, barcode and portrait workers. It requests up to 8 JPEG frames per second, 960 pixels on the longest edge, quality 76, and takes the latest available frame only. MRZ region JPEG is up to 1200 pixels on the longest edge, at most 4 fps. Achieved speed depends on camera, CPU and network; this is a bounded target, not a measured FPS claim. Pause stops recognition but not the explicitly paired preview.
- New **Export camera quality CSV** records relative sharpness, brightness, contrast and camera settings; the performance CSV adds categorical rejection reasons. Neither exports images or recognized document fields. Sharpness is contrast-dependent variance of Laplacian at the current region, not an accuracy guarantee. Optional auto-refocus assist is experimental and **off by default**; it does not gate recognition.
- All v0.2 recognition engines remain: adaptive/grid/grid flat/OCR-B/ML Kit MRZ, ML Kit + ZXing QR/barcode, and single-face ML Kit portrait crop. MRZ still needs two matching validated candidates and human verification; names are not protected by checksums. No new engine, claimed recognition accuracy improvement, NFC or guest-record transfer in this change. The v0.2 independent benchmark remains in lab/.

## Build the installable APK in the existing GitHub repository

1. Extract the ZIP. Upload/replace the project-root contents in the existing authorized repository on a new branch or commit. Include the hidden **.github/workflows/build-apk.yml**. Do not upload guest records, private test photos, signing keys, or local.properties. A ZIP uploaded by itself will not build.
2. Merge to main after review or choose the branch from Actions → **Build Android scanner lab APK** → Run workflow.
3. The workflow uses setup-android v4 and explicitly requests platform-tools (not the obsolete SDK tools package), SDK 35/build-tools 35.0.0, JDK 17, Gradle 8.9. It runs unit tests, assembles the debug APK, verifies signature and permissions and uploads **Arrival-Desk-Capture-v0.3-lab-APK**.
4. Download the workflow artifact, extract `Arrival_Desk_Capture_v0_3_lab.apk` and install it on your authorized test device. Keep v0.2 for comparisons.

Android Studio alternative: open this project root; use JDK 17, AGP 8.7.3, Kotlin 2.0.21 and Gradle 8.9. Install SDK 35/build-tools 35.0.0. Run `gradle :app:testDebugUnitTest :app:assembleDebug` or `./build.sh` when Gradle is installed and ANDROID_HOME configured. The debug APK is in app/build/outputs/apk/debug/.

## First connection test: phone and PC

**Only specimen or fictional documents.** This initial local prototype uses HTTP, not TLS. The pairing code prevents casual unauthorized access, but it is not encryption: someone able to intercept traffic may see the data/code. Do not use real guest IDs, passports or portraits, hotel production Wi-Fi, and never bypass an IT restriction. Do not expose port 8787 on the internet. Use an authorized isolated test network. The app adds Android INTERNET permission for the listener; this is not a production privacy/security certification.

1. Prefer USB tethering if the PC and phone permit it; otherwise use an approved isolated Wi-Fi network that permits phone/PC communication. A normal USB file-transfer connection is not IP networking. No desktop install required, but network policies can block inbound connections/client-to-client access. Ask IT if access is blocked.
2. Open the 0.3 lab on the phone. Allow Camera. Select **Connect PC**, choose the interface whose IP is reachable from the PC, then accept the sharing warning. The phone displays an exact URL and 12-character code.
3. Enter that URL (including http:// and :8787) in the PC browser. Enter the code. You should see the live camera and phone controls. Use **Start scan**, choose TD3 and the appropriate reader, and align a specimen. The phone must stay in the foreground.
4. While scanning, click the MRZ text in the live view; compare Refocus and Lock, then Auto, adjust zoom/exposure/manual distance if enabled. Do the same on the printed portrait in Portrait mode. Confirm results on the phone; do not confuse a sharpness score with correct reading.
5. Stop sharing on the phone or click Disconnect. Sharing is opt-in, tied to one authorized PC IP, expires after 30 minutes, 2 minutes of inactivity following pairing, or leaving the phone app foreground. No intentional frame saving, caching, cloud relay, or identity payload transfer beyond the test images themselves. Browser/OS capture cannot be prevented by this page. A paired browser only gets the latest JPEG, not a frame history.

Troubleshooting: If the page cannot connect, check the chosen IP and exact URL, foreground state, same approved network, client isolation, tethering permissions and firewall policy. Don't turn network security off. If pairing is rejected, stop/start sharing for a new code. Focus controls disabled/unavailable indicate that the camera is not ready or does not support that option. A lens may not achieve focus at close distance even with manual controls: move it farther back and compare zoom. The browser is a diagnostic aid, not a full-resolution capture feed.

## Comparative device test and improvement loop

Use the **same specimens and conditions** across v0.2, v0.3 and the comparator. At least 5 repetitions per condition to start; larger independent data sets for promotion. Test physical printed passport, photo displayed on another screen, low light, reflective glare, slight tilt, and close/far framing. Test TD1/TD2/TD3, QR/PDF417 and portrait. The browser's MRZ region is valuable for finding clipping or blur; a source photo displayed on a screen can also introduce moiré, glare and loss of detail that refocusing cannot restore. Compare with the same physical specimen.

Record:
- Exact full MRZ matches and wrong candidates (including wrong names), no-result rate, time from Start to candidate, median and p95 scan latency. Inspect QR/barcode payloads and portrait crop manually. Separate physical versus screen-photo results.
- Compare v0.3 with preview off vs on; measure time-to-candidate, success rate, and phone temperature/battery if practical. The preview can consume CPU/bandwidth even though it is not a blocking recognition step.
- Record focus mode, distance, zoom, illumination, device, and performance/quality exports. In the sample CSV template use anonymous specimen IDs only. Don't record real guest data.
- Retain the better baseline unless a new version beats it on a fresh independent holdout without increasing incorrect accepts. The existing `lab/benchmark.py` can test digital MRZ tuning and fresh holdout cases; `lab/README.md` describes this controlled improvement loop. There is no automatic unsupervised training or promotion from unlabeled scans.

## Validation status

- All new and existing Kotlin source and JVM test files were compiled with Kotlin 2.0.21 against Android SDK 35 and real CameraX/ML Kit/ZXing/Tesseract4Android dependency jars. See lab/android-v03-validation.txt for final run.
- 12 JVM tests covering MRZ lengths/checksums, rejection diagnostics, actual ZXing fallback on 24 synthetic barcode cases and one blank negative, bounded CSV, relative image quality, and real loopback HTTP pairing, JPEG transfer, commands, security rejections and lifecycle.
- JavaScript syntax checked with Node. Full real browser interaction could not be tested locally because the Chromium binary was absent. Full Android Gradle resource/manifest merging, APK assembly/signing and phone hardware/connection validation remain unverified. No APK is included; the updated workflow is intended to build one.
- No claim of 100% accuracy, parity with a third-party app, or improvement in speed. Autofocus and manual lens behavior, portrait detection, OCR runtimes, PC compatibility and screen-photo recognition require device testing. The app has not been approved for production guest data.

Dependencies, third-party model provenance and historical test details: see `lab/README-v02-historical.md`, `licenses/` and `lab/results-v02`, `lab/results-v03`, `lab/results-v04`. 
