# SpeedMath Engineering Rules (`AGENTS.md`)

Follow these architectural rules on every change:

1. **Strict `:domain` / `:app` Separation:**
   - `:domain` (`kotlin("jvm")`) must contain **zero `android.*` imports**.
   - All question generation, `BigDecimal` grading, worked-solution explainers, adaptive promotion/demotion/placement, recall weighting, and streak math live in `:domain` with thorough JVM unit tests.
   - Never compare floating-point numbers (`Float`/`Double`) for answer grading equality; use `BigDecimal` or exact integers.

2. **Pluggable Module Contract:**
   - Every training module implements `com.speedmath.domain.modules.MathModule` and registers in `ModuleRegistry`.
   - Never hardcode module-specific branches in the session flow UI (`SessionViewModel` / `SessionScreens`) or the Room schema.

3. **Data Integrity & Room Migrations:**
   - **Never** enable `fallbackToDestructiveMigration()` on `SpeedMathDatabase`.
   - Increment `SpeedMathDatabase` version, keep `exportSchema = true`, add a versioned `Migration(x, y)` in `SpeedMathDatabase.ALL_MIGRATIONS`, and add a migration test in `DatabaseAndBackupTest`.
   - Keep `BackupBundle` schema backward-compatible when adding fields.

4. **Offline-First & Signing:**
   - Never add `android.permission.INTERNET`, analytics, ads, or network calls.
   - Preserve `keystore/speedmath-release.jks` / `keystore.properties` signing configuration so updates install over prior builds cleanly.

5. **Alarm Reliability:**
   - Use `AlarmManager.setAlarmClock` for daily, snooze, and test alarms.
   - Keep `BootAndTimeReceiver` handling `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, and `TIMEZONE_CHANGED`.
   - Skip ringing if today's daily session is already completed, loop the alarm continuously with no snooze until the user taps Start Routine, block returning Home/Back during an active routine until Summary, and keep the 20-minute abandon reminder.

6. **UI & Design Discipline:**
   - Follow `.agents/skills/taste-skill/skills/taste-skill/references/app-screens.md` adapted to Jetpack Compose (`SpeedMathTheme`): flat surfaces with 1px borders, tabular figures (`tnum`), restrained data accent, high contrast in both Light and Dark themes, custom numeric keypad (never system IME), and zero decorative clutter.

