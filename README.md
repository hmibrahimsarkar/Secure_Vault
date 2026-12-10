<div align="center">

# 🔐 Secure Vault (সিকিউর ভল্ট)

### *Enterprise-Grade, Zero-Knowledge Personal Credential Manager for Android*

**Package ID:** `com.hmibrahim.securevault`

[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-purple?style=for-the-badge&logo=kotlin)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=android)](https://developer.android.com/jetpack/compose)
[![Min SDK](https://img.shields.io/badge/Min_SDK-26_(Android_8.0+)-brightgreen?style=for-the-badge&logo=android)](https://android.com)
[![Encryption](https://img.shields.io/badge/Encryption-AES--256--GCM-red?style=for-the-badge&logo=security)](https://csrc.nist.gov/publications/detail/sp/800-38d/final)
[![PBKDF2](https://img.shields.io/badge/PBKDF2-310%2C000_Iterations-orange?style=for-the-badge)](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue?style=for-the-badge)](LICENSE)
[![CI/CD](https://img.shields.io/badge/CI%2FCD-GitHub_Actions-2088FF?style=for-the-badge&logo=githubactions)](https://github.com)

<p align="center">
  <b>English</b> | <a href="#-বাংলা-পরিচিতি-bangla-overview"><b>বাংলা</b></a>
</p>

---

</div>

## 📖 Overview

**Secure Vault** (`com.hmibrahim.securevault`) is a high-security, privacy-centric personal credential manager engineered with strict **Zero-Knowledge Architecture**. Your vault never touches unencrypted storage or untrusted networks in plaintext. Every single credential entry, note, URL, and tag is sealed client-side inside an authenticated **AES-256-GCM** container with fresh cryptographic salts, nonces, and independent Master and Recovery key wrapping envelopes.

> 🔒 **Zero-Knowledge Principle**: Neither Google, device manufacturers, nor the developer possess your encryption keys. If your master password and emergency recovery key are lost, data is mathematically irrecoverable.

---

## 🏛️ Cryptographic Architecture

The vault implements a multi-tier envelope encryption architecture meeting NIST SP 800-132, NIST SP 800-38D, and OWASP recommendations:

```text
+-----------------------------------------------------------------------------------------+
|                                  ENCRYPTED VAULT PAYLOAD                                |
|  [ Credentials, Usernames, Passwords, URLs, Categories, Notes, Tags, Timestamps, Tombstones ] |
+-----------------------------------------------------------------------------------------+
                                             ▲
                                             |  AES-256-GCM (Fresh 12-byte IV per write)
                                             |  128-bit Authentication Tag
+-----------------------------------------------------------------------------------------+
|                                    VAULT KEY (VK)                                       |
|                       256-bit Cryptographically Random Key                             |
+-----------------------------------------------------------------------------------------+
                  ▲                                    ▲                        ▲
                  |                                    |                        |
         Wrapped by Master KEK                Wrapped by Recovery KEK       Wrapped by PIN KEK
                  |                                    |                        |
        [ Master Password ]                 [ 32-Byte Recovery Key ]          [ 6-Digit PIN ]
                  +                                    +                        +
         PBKDF2-HMAC-SHA256                   PBKDF2-HMAC-SHA256        PBKDF2-HMAC-SHA256
        (310,000 iterations)                 (310,000 iterations)      (310,000 iterations)
                  +                                    +                        +
         16-Byte Random Salt                  16-Byte Random Salt      Android Keystore AES-256
                  ▼                                    ▼             (StrongBox / TEE Wrapper)
         [ Master KEK (256b) ]               [ Recovery KEK (256b) ]            ▼
                                                                       [ Doubly-Wrapped Blob ]
```

---

## ✨ Features Breakdown

### 🛡️ 1. Zero-Knowledge Cryptography
* **AES-256-GCM Authenticated Encryption**: Plaintext data is protected against tampering and bit-flipping attacks.
* **PBKDF2WithHmacSHA256**: 310,000 iterations applied to Master, Recovery, and PIN key derivations.
* **Ephemeral Memory Scrubbing**: All sensitive `ByteArray` and `CharArray` instances are zeroed out immediately after usage via `Arrays.fill(..., 0.toByte())` to prevent RAM heap dump extraction.

### 🔑 2. Dual Recovery Envelope & Emergency Key
* **32-Byte Emergency Recovery Key**: Formatted in readable Base32 chunks (`XXXX-XXXX-XXXX-...`).
* **Proof-of-Storage Challenge**: Setup flow verifies that the user recorded their key by asking for 4 randomly chosen character positions.
* **Zero-Backdoor Password Reset**: If the master password is forgotten, unwrapping VK using the recovery key allows resetting the master password while immediately re-wrapping VK and generating a fresh recovery key.

### 🔢 3. Android Keystore Hardware PIN
* **6-Digit Quick Unlock**: Protected by a double-wrapping scheme (PBKDF2 PIN KEK + Android Keystore hardware AES key).
* **Exponential Lockout Delay**:
  * 1–4 Failed attempts: Inline attempt warning.
  * 5th Failure: 30-second lockout.
  * 6th–9th Failures: Delay doubles exponentially (60s, 120s, up to 15 minutes).
  * 10th Failure: PIN is permanently invalidated and disabled, forcing Master Password unlock.

### ☁️ 4. End-to-End Encrypted Cloud Sync
* **Private Google Drive `appDataFolder`**: Uses Google Drive REST v3 to sync `vault.enc` exclusively inside the hidden application data sandbox.
* **Two-Way Conflict Resolution**: Resolves concurrent multi-device updates by comparing modification timestamps (`updatedAt`), preserving non-conflicting entries, and pruning tombstones after 90 days.
* **Background Worker**: `WorkManager` with exponential backoff and optional **Wi-Fi Only** sync constraint.

### 👆 5. Strong Biometrics & Privacy Protection
* **Class 3 Biometrics**: Native `BiometricPrompt` with `BIOMETRIC_STRONG` support (Fingerprint & 3D Face Unlock).
* **Anti-Screen Capture (`FLAG_SECURE`)**: System-wide protection in release builds against screenshots, video recording, screen mirroring, and recent-apps task preview caching.
* **Configurable Auto-Lock**: Automatically locks vault after 30s, 1m, 2m, 5m, 10m, 15m, 30m of user inactivity.

### ⚡ 6. Password Generator & Security Health Audit
* **Cryptographic Generator**: Configurable length (8–32 characters) with uppercase, lowercase, numbers, symbols, and ambiguous character filtering.
* **Vault Security Scanner**: Proactively flags weak passwords, reused credentials across entries, and stale passwords older than 180 days.

---

## 🌐 বাংলা পরিচিতি (Bangla Overview)

**Secure Vault (সিকিউর ভল্ট)** একটি অত্যাধুনিক এবং সম্পূর্ণ অফলাইন-ফার্স্ট ব্যক্তিগত পাসওয়ার্ড ও ক্রেডেনশিয়াল ম্যানেজার। ব্যবহারকারীর কোনো ব্যক্তিগত ডেটা সার্ভারে বা সাধারণ টেক্সট আকারে সংরক্ষিত থাকে না।

### মূল বৈশিষ্ট্যসমূহ:
1. **মিলিটারি-গ্রেড এনক্রিপশন**: ভল্টের সকল পাসওয়ার্ড **AES-256-GCM** এবং **PBKDF2 (৩,১০,০০০ আইটারেশন)** দ্বারা সুরক্ষিত।
2. **জরুরী রিকভারি কি (Emergency Recovery Key)**: মাস্টার পাসওয়ার্ড ভুলে গেলে ভল্ট পুনরুদ্ধারের জন্য ৩২-বাইটের রিকভারি কি ব্যবস্থা।
3. **হার্ডওয়্যার সুরক্ষিত পিন (PIN Unlock)**: অ্যান্ড্রয়েড কিস্টোর (Keystore) এবং এক্সপোনেনশিয়াল লকআউট সুরক্ষাসহ ৬-সংখ্যার পিন দিয়ে দ্রুত আনলক।
4. **গুগল ড্রাইভ এন্ড-টু-এন্ড এনক্রিপ্টেড সিঙ্ক**: সম্পূর্ণ এনক্রিপ্ট করা ফাইল গুগল ড্রাইভের গোপন অ্যাপ-ডেটা স্পেসে টু-ওয়ে স্মার্ট সিঙ্ক।
5. **বায়োমেট্রিক ও স্ক্রিনশট সুরক্ষা**: ক্লাস-৩ স্ট্রং বায়োমেট্রিক আনলক এবং স্ক্রিনশট ও স্ক্রিন রেকর্ডিং প্রতিরোধে **`FLAG_SECURE`** সক্রিয়।
6. **দ্বিভাষিক ইন্টারফেস**: সম্পূর্ণ অ্যাপটি বাংলা ও ইংরেজি উভয় ভাষায় তাৎক্ষণিক রূপান্তরযোগ্য।

---

## 📂 Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                # Window FLAG_SECURE & Root navigation host
├── cloud/                         # Cloud synchronization layer
│   ├── CloudErrors.kt             # Bilingual mapped network exceptions
│   ├── DriveRepository.kt         # Google Drive v3 REST API client (appDataFolder)
│   ├── GoogleAuthManager.kt       # Credential Manager & Drive authorization
│   ├── SyncEngine.kt              # Two-way merge engine & 90-day tombstone pruning
│   └── SyncWorker.kt              # Android WorkManager background sync
├── crypto/                        # Cryptographic foundation
│   ├── KeystoreWrapper.kt         # Android KeyStore AES-256 hardware provider
│   └── VaultKeyManager.kt         # V2 Envelope encryption, Master/Recovery KEK
├── data/                          # Models, generator & local storage
│   ├── PasswordEntry.kt           # Entry data models & serialization
│   ├── PasswordGenerator.kt       # SecureRandom credential generator
│   └── VaultStorage.kt            # App-private encrypted storage
├── security/                      # Device authentication & recovery
│   ├── BiometricHelper.kt         # Class 3 Strong BiometricPrompt handler
│   ├── PinManager.kt              # 6-digit PIN PBKDF2 + Keystore + exponential lockout
│   └── RecoveryManager.kt         # 32-byte Base32 recovery key & challenge
├── update/                        # Mandatory & official release updater
│   └── AppUpdateManager.kt        # Release downloader & verification flow
├── ui/                            # Jetpack Compose (Material 3) UI
│   ├── components/                # Reusable UI components & dialogs
│   │   ├── ConfirmDialog.kt       # Accessible destructive action confirmation
│   │   ├── ForcedUpdateDialog.kt  # Mandatory update dialog
│   │   └── SyncStatusBadge.kt     # Animated cloud sync indicator
│   ├── screens/                   # High-fidelity screen composables
│   │   ├── AboutAppScreen.kt      # App & developer overview
│   │   ├── DashboardScreen.kt     # Credential list, search & filter
│   │   ├── FaqScreen.kt           # Help & FAQ
│   │   ├── PrivacyPolicyScreen.kt # Zero-knowledge privacy policy
│   │   ├── RecoveryKeyScreen.kt   # Recovery key display & challenge
│   │   ├── SettingsScreen.kt      # Cloud, PIN, Biometrics & Preferences
│   │   ├── TermsOfServiceScreen.kt# Terms of service
│   │   └── UnlockScreen.kt        # Master password, PIN & biometric unlock
│   └── theme/                     # Material 3 ColorScheme & Typography
```

---

## 🚀 Building Release APK

### Requirements
* **Android Studio**: Ladybug (2024.2.1+) or newer
* **JDK**: OpenJDK 17 or Eclipse Temurin 17
* **Android Target / Min SDK**: SDK 36 / Min SDK 26 (Android 8.0 Oreo)

### Build Commands
```bash
# Clone the repository
git clone https://github.com/hmibrahimsarkar/secure_vault.git
cd secure_vault

# Run unit tests
./gradlew test

# Build signed Release APK
./gradlew assembleRelease -PversionName=1.0.0 -PversionCode=1
```

---

## 🤖 Automated CI/CD Release Pipeline

This repository includes an automated GitHub Actions release pipeline (`.github/workflows/android_build.yml`):
* **Release-Only Builds**: Builds **only** signed Release APKs (`assembleRelease`) — no debug APKs are generated or published.
* **Auto-Incrementing Versioning**: Starts at **`V1.0.0`** (`versionCode=1`) and automatically increments the version number (`V1.0.1`, `V1.0.2`, ...) on every subsequent release build.
* **Branded APK Output**: Publishes `SecureVault-V<version>.apk` and `SecureVault.apk` under GitHub Releases.
* **Integrity Verification**: Generates and publishes official **SHA-256** checksums with every release.

---

## 👨‍💻 Developer

* **H.M. Ibrahim Toha Sarkar** — Mobile Security Architect & Kotlin Engineer

---

## ⚠️ Security Notice & Threat Model

* **Master Password Requirement**: Your master password is the cryptographic root of your vault. Use a minimum of 10–16 characters with high entropy.
* **Drive appDataFolder**: While data stored on Google Drive is end-to-end encrypted with your Vault Key, uninstalling the app may trigger Google Drive to purge the application data folder on certain Android OS versions. Always maintain an exported backup copy.

---

<div align="center">
  <sub>Built with ❤️ using native Kotlin & Jetpack Compose. Zero trackers. Zero backdoors. 100% Zero-Knowledge.</sub>
</div>
