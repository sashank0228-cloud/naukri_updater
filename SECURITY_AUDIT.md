# Security Audit — Naukri Auto Updater

**Audited on:** 2026-06-12  
**Audited by:** Claude (Sonnet 4.6)  
**App:** com.example.naukriupdater  
**Target SDK:** 34 (Android 14)  
**Min SDK:** 21 (Android 5.0)

---

## Summary

All data stays 100% on-device. No external connections beyond naukri.com over HTTPS.
No credentials, personal data, or usage patterns are transmitted anywhere.

---

## Guardrails — All Verified ✅

| # | Guardrail | File | Detail |
|---|---|---|---|
| 1 | **No ADB backup** | `AndroidManifest.xml` | `allowBackup="false"` — prevents anyone with USB+ADB from extracting app data without root |
| 2 | **No local file access** | `MainActivity.kt`, `NaukriUpdateService.kt` | `allowFileAccess=false` — WebView cannot read files from device storage |
| 3 | **No content URI access** | `MainActivity.kt`, `NaukriUpdateService.kt` | `allowContentAccess=false` — blocks `content://` URI reads from WebView |
| 4 | **No mixed HTTP/HTTPS** | `MainActivity.kt`, `NaukriUpdateService.kt` | `MIXED_CONTENT_NEVER_ALLOW` — HTTPS pages cannot load insecure HTTP sub-resources |
| 5 | **Safe Browsing enabled** | `MainActivity.kt`, `NaukriUpdateService.kt` | `safeBrowsingEnabled=true` — Google malware/phishing detection active in WebView |
| 6 | **SSL certificate enforcement** | `MainActivity.kt`, `NaukriUpdateService.kt` | `onReceivedSslError` calls `handler.cancel()` — invalid/expired SSL certs abort the session, never proceed |
| 7 | **App redirect blocking** | `MainActivity.kt`, `NaukriUpdateService.kt` | `shouldOverrideUrlLoading` blocks all non-`https` schemes (`intent://`, `naukri://`, etc.) and all non-naukri.com domains |
| 8 | **JavascriptInterface URL guard** | `MainActivity.kt`, `NaukriUpdateService.kt` | Bridge validates `webView.url` contains `naukri.com` before processing any JS callback — malicious redirected pages cannot call back into the app |
| 9 | **No logcat leaks** | `content.js` | All `console.log` removed — automation activity is not readable by other apps via logcat |
| 10 | **Cleartext HTTP blocked** | `res/xml/network_security_config.xml` | `cleartextTrafficPermitted="false"` for naukri.com and all other domains app-wide |
| 11 | **Accessibility service scoped** | `res/xml/accessibility_service_config.xml` | `packageNames="com.naukri.recruiter,com.naukri"` — service only receives events from Naukri packages, never from other apps |
| 12 | **AlarmReceiver not externally triggerable** | `AndroidManifest.xml` | `android:exported="false"` — no other app can send an intent to trigger the alarm receiver |
| 13 | **PendingIntent immutable** | `ScheduleHelper.kt` | `FLAG_IMMUTABLE` — prevents other apps from modifying the pending intent (required on Android 12+) |
| 14 | **Consent gate on every injection** | `MainActivity.kt`, `NaukriUpdateService.kt` | Script only runs if `consent_given=true` in SharedPreferences — automation never runs without explicit user consent |

---

## Permissions Declared

| Permission | Why needed |
|---|---|
| `INTERNET` | Load naukri.com in WebView |
| `RECEIVE_BOOT_COMPLETED` | Reschedule 8 AM alarm after phone restart |
| `FOREGROUND_SERVICE` | Run background update service |
| `FOREGROUND_SERVICE_DATA_SYNC` | Required on Android 14+ for foreground services that sync data |
| `POST_NOTIFICATIONS` | Show "Profile updated" notification |
| `SCHEDULE_EXACT_ALARM` | Schedule precise 8 AM daily trigger |

**No permissions requested:** Camera, Microphone, Location, Contacts, Storage, SMS, Call Logs.

---

## Data Flow

```
User taps button / 8 AM alarm fires
        ↓
WebView loads https://www.naukri.com/mnjuser/profile  (HTTPS only)
        ↓
content.js injected — runs entirely in the browser sandbox
        ↓
Script clicks Edit → appends a space to name field → clicks Save
        ↓
Naukri marks profile as "recently updated"
        ↓
Service stops itself — no data retained, no network calls made elsewhere
```

**Nothing is stored beyond:**
- `consent_given` (boolean) in SharedPreferences
- `schedule_enabled` (boolean) in SharedPreferences
- Naukri session cookies (managed by Android's WebView CookieManager, same as any browser)

---

## What the App Does NOT Do

- Does not read, store, or transmit your Naukri password or credentials
- Does not access contacts, camera, microphone, location, or files
- Does not send any data to third-party servers
- Does not run any analytics or tracking SDK
- Does not install any additional software
- Does not modify any profile data other than triggering a save on the name field (trailing space)
- Accessibility service does not read screen content — only clicks buttons in the Naukri app

---

## Known Limitations

- If Naukri changes their CSS class names, the edit/save selectors in `content.js` may need updating
- The background service WebView requires an active Naukri login session (cookies) — if session expires, it will show a "login required" notification instead of updating
- `SCHEDULE_EXACT_ALARM` permission may require user grant on some Android 12+ devices via Settings → Special App Access → Alarms & Reminders
