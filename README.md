# Arrival Desk Capture 0.5 — live profile delivery lab

Keep the installed v0.4 (different debug package ID). Existing ML Kit/OCR-B/Grid/Grid flat/ZXing, CameraX controls, MRZ review, portrait crop and quality telemetry remain. The capture grouping and communication layer changed, not recognition algorithms or scheduling. Lab-only HTTP and synthetic documents remain mandatory.

## Build using Android Studio
Open this directory (containing settings.gradle.kts and app/). Configure JDK 17, Gradle 8.9 and Android SDK 35/build-tools 35.0.0. Sync Gradle; run :app:testDebugUnitTest and :app:assembleDebug. Install debug APK on an authorized test Android device. The debug package is com.arrivaldesk.capture.lab05. This project does not include a Gradle wrapper or compiled APK.

## Build using GitHub Actions (existing workflow)
Extract the Android-only ZIP. In the existing authorized scanner repo, create a branch or backup of working v0.4. Replace the project root with extracted contents, including the hidden .github/workflows/build-apk.yml. Commit and run **Actions → Build Android scanner lab APK → Run workflow**. Select the new branch for manual dispatch if needed. The workflow tests, assembles and verifies the signature; download the **Arrival-Desk-Capture-v0.5-lab-APK** artifact and extract Arrival_Desk_Capture_v0_5_lab.apk. Do not overwrite historical release artifacts or commit local SDK/build output.

## What changed
- Stable random session and draft profile IDs. At most ten distinct registered code payloads per draft; first QR gets qr_raw and additional codes (including other QR codes) are preserved in barcodes.
- Mode/reader changes preserve accepted MRZ/codes/portrait, resetting only ongoing reader agreement. Next clears the draft. Retake portrait clears only the portrait. Capture one synthetic specimen at a time; grouping is explicitly controlled by the operator.
- Same paired/local origin, existing focus/orientation controls, raw draft only on the authenticated state endpoint. No document data in performance CSVs; v05 filenames and version stamps.
- New explicit Send profile to PC / remote publish. Mrz.parse validates current MRZ again before snapshot. Profile JSON schema 1.1 plus optional native-resolution JPEG crop (longest edge <=1920).
- One bounded pending immutable snapshot. PC GET /api/profile, optional GET /api/profile-portrait?id=ID, POST /api/profile-ack. ACK releases pending payload and is idempotent for the last acknowledged ID. No Next while awaiting ACK.
- Reconnect same phone activity with current draft and same ID if server closes before transfer completes; press Send again. PC same-tab queue deduplicates same ID/payload. Closing/backgrounding the Android activity clears its drafts; closing/reloading PC tab clears queue. No durable recovery from process/browser loss. No real data, cloud storage or production security sign-off.

## First test
Pair Wi-Fi or USB tethering with the address/code shown on the phone, open phone page in PC browser, use Auto and scan synthetic MRZ/QR/barcode. Choose Portrait if testing fictional portrait, verify same draft retains results, Send complete profile once, wait for ACK and then Next. Test both cameras, focus controls, two separate profiles, network interruption, and actual dimensions of JPEG. The PC copy/export supports synthetic records only.

## Validation
Source has been prepared with additional JUnit tests for profile outbox and authenticated HTTP endpoints. Android compilation and device testing are NOT yet verified in this environment; execute the GitHub build workflow or Android Studio before field testing. The v0.4 historical lab data is retained under lab/ and does not certify v0.5.
