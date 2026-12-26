# Backup password Implementation Plan

> **For agentic workers:** built natively in one session with superpowers:test-driven-development. Steps use checkbox syntax.

**Goal:** Export can lock the backup file with a password; Import and first-run Restore can open it.

**Architecture:** `SealedBackup` (`:data`) turns the plain ledger text into a locked file and back. `RestoreDriver` gains a
password step, so both restore screens share it. `BuildLedgerExportUseCase` seals when it is given a password.

**Tech Stack:** Kotlin Multiplatform, `javax.crypto`, CommonCrypto, kotlinx.serialization. No new library.

**Spec:** `docs/superpowers/specs/2026-12-26-backup-password-design.md` (kept on the owner's machine)

## Global Constraints

- PBKDF2-HMAC-SHA256, 600,000 rounds, 16-byte salt; AES-256-CBC, 16-byte IV; HMAC-SHA256 checked before decrypting.
- Files with rounds outside 100,000 to 2,000,000 are refused before any work.
- The outer file says `format: 10`. `LedgerBackup.FORMAT` stays 9.
- Password 8 characters or more. Never stored, never logged, never in saved state.
- Uncommitted on local `main`. No commit steps.

## Review Focus

1. A Thai, Burmese or accented password typed in another Unicode form: still opens the file.
2. Android's PBKDF2 against iPhone's for a password outside ASCII: same key.
3. A wrong password, then the right one: the second try works without choosing the file again.
4. Cancel on the password sheet: the file is let go and nothing changed.
5. Two quick taps on Save while the file is being locked: one file.

### Task 1: The locked file

**Files:** Create `data/src/commonMain/.../domain/backup/SealedBackup.kt`, `BackupCipher.kt`, `androidMain/.../BackupCipher.android.kt`,
`iosMain/.../BackupCipher.ios.kt`. Test `data/src/commonTest/.../domain/backup/SealedBackupTest.kt`, `BackupCipherTest.kt`.

**Produces:** `SealedBackup.seal(plain: String, password: String, rounds: Int = ROUNDS): String`, `SealedBackup.of(text: String): SealedLedger?`
(null for a file with no lock; throws `BackupUnreadable`), `SealedLedger.open(password: String): String?` (null for a wrong password or a changed file),
`SealedBackup.MIN_PASSWORD = 8`.

- [ ] Known answers for PBKDF2, HMAC and AES-CBC fail, then pass
- [ ] A file made outside the app opens; round trip; wrong password; every changed field; silly rounds; older reader says newer version
- [ ] `./gradlew :data:testAndroidHostTest :data:iosSimulatorArm64Test`

### Task 2: The password step in RestoreDriver

**Files:** Modify `RestoreDriver.kt`, `RestoreDriverTest.kt`.

**Produces:** `RestoreStep.NeedsPassword(val refused: Boolean)`, `suspend fun RestoreDriver.unlock(password: String)`,
constructor `RestoreDriver(archive, work: CoroutineDispatcher = Dispatchers.Default)`.

- [ ] Locked file asks; wrong password asks again; right one previews and imports; cancel lets go; plain file never asks

### Task 3: Import and first-run Restore

**Files:** Create `core/ui/.../ui/sky/SkyPasswordField.kt`, `core/ui/.../ui/BackupPasswordSheet.kt`. Modify `LedgerBackupViewModel.kt`,
`LedgerBackupView.kt`, `SettingsGraph.kt`, `OnboardingViewModel.kt`, `OnboardingView.kt`, `PtutApp.kt`, `SettingsCopy.kt`, and both view model tests.

**Produces:** `LedgerBackupUiState.password: PasswordAsk?`, `LedgerBackupViewModel.unlock(password)`, `OnboardingViewModel.passwordAsk`, `OnboardingViewModel.unlockRestore(password)`.

- [ ] View model tests fail, then pass; both screens show the sheet

### Task 4: Export

**Files:** Modify `BuildLedgerExportUseCase.kt` (`invoke(password: String?)`, no default), `LedgerBackupViewModel.export(password: String?)`,
`LedgerBackupView.kt`, `SettingsCopy.kt`, `PRIVACY.md`, `docs/l10n/my-settings.md`, `docs/l10n/th-settings.md`, and their tests.

- [ ] A password locks what is written; null writes plain; two taps write once
- [ ] Export screen: Save is off until both fields match; skipping goes through its own sheet

### Task 5: Verify

- [ ] `./gradlew testAndroidHostTest iosSimulatorArm64Test spotlessCheck verifySourceRules verifyNativeNames verifyNoAccountNumbers`
- [ ] Android device: a Thai password, the time to lock, export then import
