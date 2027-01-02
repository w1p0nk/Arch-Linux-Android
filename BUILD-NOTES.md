# BUILD NOTES — Arch Linux Android (Terminal Test)

Last verified notes: 2 January 2027  
Repository: `w1p0nk/Arch-Linux-Android`  
Working directory: `~/Arch-Linux-Android`  
Branch: `main`  
Build variant: **Terminal Test only**

> Treat this file as the project build runbook. Check only facts that may have changed; do not repeatedly rediscover stable paths. Never discard working changes.

## 1. Safety rules

- Never uninstall the installed app or clear its data/rootfs to install an update.
- Every update must retain the same application ID and signing certificate, and increase `versionCode`.
- Do not generate or substitute a signing key.
- Do not run `git reset`, `git clean`, or destructive checkout commands.
- Do not commit or push application-code changes without the user's explicit approval. This notes file was explicitly requested for GitHub.
- Work in one verified stage at a time and wait for the user's output before proceeding.
- Prefer one consolidated diagnostic batch over many small repeated checks.

## 2. App identity and output

- Base application ID: `com.w1p0nk.archlinuxarm64`
- Terminal Test suffix: `.terminaltest`
- Full Terminal Test application ID: `com.w1p0nk.archlinuxarm64.terminaltest`
- Target version at time of writing: `versionCode 27`, `versionName 0.4.0-terminal-test`
- Gradle task: `:app:assembleTerminalTestDebug`
- APK:
  `app/build/outputs/apk/terminalTest/debug/app-terminalTest-debug.apk`

Always inspect `app/build.gradle.kts` to confirm the current version and flavor before building.

## 3. Known build environment

Run commands in Arch Linux desktop / Arch proot:

| Component | Known location |
|---|---|
| Java 17 | `/data/data/com.termux/files/usr/lib/jvm/java-17-openjdk` |
| Gradle 8.9 | `/opt/gradle/gradle-8.9/bin` |
| Android SDK | `/root/Android/Sdk` |
| Build Tools | `/root/Android/Sdk/build-tools/35.0.1` |
| AAPT2 | `/root/Android/Sdk/build-tools/35.0.1/aapt2` |
| AAPT | `/root/Android/Sdk/build-tools/35.0.1/aapt` |
| APK Signer | `/root/Android/Sdk/build-tools/35.0.1/apksigner` |

There is no usable Gradle wrapper in the repository; use the system Gradle path above.

## 4. Signing key — do not change

The installed Terminal Test APK uses this SHA-256 signing certificate fingerprint:

```text
8D:E7:EB:14:76:89:2F:79:E2:BD:C5:A4:EC:69:13:FA:CF:3E:31:CD:A3:F5:AA:DE:A0:16:70:39:F9:CA:00:2A
```

Persistent original keystore:
`/root/.config/.android/debug.keystore`

Gradle's default debug keystore path:
`/data/data/com.termux/files/home/.android/debug.keystore`

The default path is currently a symlink to the persistent original keystore. Verify it before every build:

```bash
TARGET="/data/data/com.termux/files/home/.android/debug.keystore"
KEY="/root/.config/.android/debug.keystore"
ls -l "$TARGET" "$KEY"
readlink "$TARGET"
keytool -list -v -keystore "$TARGET" -alias androiddebugkey | grep SHA256
```

Enter the keystore password only at the interactive prompt; do not put passwords in this public notes file, shell history, source code, or GitHub. **Do not build if the fingerprint differs.**

The previous wrong keystore was preserved as:
`/data/data/com.termux/files/home/.android/debug.keystore.wrong-backup`
Do not delete it without a reason and approval.

The release keystore/configuration is separate. Do not change release signing while building Terminal Test debug.

## 5. Pre-build checks

```bash
cd ~/Arch-Linux-Android

echo "===== GIT ====="
git status --short
git branch --show-current
git log -1 --oneline

echo
echo "===== VERSION / FLAVOR ====="
grep -nE 'applicationId|versionCode|versionName|applicationIdSuffix|versionNameSuffix' app/build.gradle.kts

echo
echo "===== SIGNING KEY ====="
TARGET="/data/data/com.termux/files/home/.android/debug.keystore"
readlink "$TARGET"
keytool -list -v -keystore "$TARGET" -alias androiddebugkey | grep SHA256
```

If Git contains unexpected changes, inspect them; never reset or clean the worktree.

## 6. Build command

```bash
cd ~/Arch-Linux-Android || exit 1

export JAVA_HOME=/data/data/com.termux/files/usr/lib/jvm/java-17-openjdk
export ANDROID_HOME=/root/Android/Sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:/opt/gradle/gradle-8.9/bin:/usr/bin:/bin"

gradle --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$ANDROID_HOME/build-tools/35.0.1/aapt2" \
  :app:assembleTerminalTestDebug
```

### If the XFCE terminal window closes during build

Run the build in the background with persistent log/status files:

```bash
cd ~/Arch-Linux-Android || exit 1
rm -f /tmp/terminaltest-build.log /tmp/terminaltest-build.status

nohup bash -c '
export JAVA_HOME=/data/data/com.termux/files/usr/lib/jvm/java-17-openjdk
export ANDROID_HOME=/root/Android/Sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:/opt/gradle/gradle-8.9/bin:/usr/bin:/bin"
cd "$HOME/Arch-Linux-Android" || exit 1
gradle --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$ANDROID_HOME/build-tools/35.0.1/aapt2" \
  :app:assembleTerminalTestDebug
RESULT=$?
echo "$RESULT" > /tmp/terminaltest-build.status
exit "$RESULT"
' > /tmp/terminaltest-build.log 2>&1 < /dev/null &

echo "Build berjalan di latar belakang. PID: $!"
```

From a new terminal, inspect it:

```bash
if [ -f /tmp/terminaltest-build.status ]; then
  echo "Exit code: $(cat /tmp/terminaltest-build.status)"
else
  echo "Build masih berjalan atau status belum ditulis."
fi
tail -n 50 /tmp/terminaltest-build.log
```

Exit code `0` means Gradle completed successfully. Still verify the APK.

## 7. APK verification — required before installing

```bash
cd ~/Arch-Linux-Android
APK="app/build/outputs/apk/terminalTest/debug/app-terminalTest-debug.apk"

ls -lh "$APK"
stat -c 'Last modified: %y' "$APK"

/root/Android/Sdk/build-tools/35.0.1/aapt dump badging "$APK" | head -n 3
/root/Android/Sdk/build-tools/35.0.1/apksigner verify --print-certs "$APK"
```

Install only if all are true:
1. APK exists and its timestamp is from the latest build.
2. Package is exactly `com.w1p0nk.archlinuxarm64.terminaltest`.
3. Version code is greater than the installed version (target at writing: 27).
4. APK certificate fingerprint exactly matches section 4.
5. Gradle exit code is zero and logs show no build failure.

If any check fails, do not install. Never uninstall or clear app data.

## 8. XZ no-Landlock runtime fix — validated

The original XZ 5.8.5 tried the Landlock syscall `landlock_create_ruleset` (AArch64 syscall 444), which triggered Android seccomp SIGSYS.

A replacement XZ 5.8.5 binary was built with:
`./configure --prefix=/tmp/xz-build --enable-sandbox=no --disable-static`

ELF binary used:
`/tmp/xz-5.8.5/src/xz/.libs/xz`

Binary SHA-256:
`44eccbb033c220d5202214ce3c17666e2d0d86d3fdaaa14058263ffe0f47975f`

It passed desktop and Android-runtime version, compression, archive test, decompression, and byte-comparison tests. Diagnostic tests found no Landlock syscall during compression/decompression.

Runtime resource:
`app/src/main/res/raw/arch_apk_runtime_full`

New runtime archive SHA-256:
`d767552c3c808de7fc8528439c7fba300d12b3b79fa4fca5316c5c20ea5ce0fb`

The archive was validated with 1,706 entries; all other entries' content and metadata remained identical to the original archive. Previous archive backup:
`/tmp/arch_apk_runtime_full.before-xzfix`

## 9. Runtime marker patch — applied, needs post-install verification

Files patched:
- `app/src/main/java/com/w1p0nk/archlinuxarm64/MainActivity.java`
- `app/src/main/java/com/w1p0nk/archlinuxarm64/ArchTerminalActivity.java`

New marker value:
`arch-runtime-xz-5.8.5-no-landlock-v1`

Both Activities now check the marker contents, not merely whether the marker file exists. A stale marker triggers extraction to staging and runtime activation. The rootfs is separate and must be preserved.

Pre-patch backups:
- `/tmp/MainActivity.java.before-marker-v1`
- `/tmp/ArchTerminalActivity.java.before-marker-v1`

After installing the update, verify the new marker and XZ binary are active. Do not clear app data to force extraction.

## 10. Last known Git worktree

Last known branch: `main`  
Last known HEAD: `c9793f1 Add GLIBC runtime and Bash test support`

Last known intentional worktree changes:

```text
 M app/build.gradle.kts
 M app/src/main/java/com/w1p0nk/archlinuxarm64/ArchTerminalActivity.java
 M app/src/main/java/com/w1p0nk/archlinuxarm64/MainActivity.java
 M app/src/main/res/raw/arch_apk_runtime_full
?? app/src/terminalTest/
```

Do not discard, commit, or push these application changes without explicit approval.

## 11. Current checkpoint (2 January 2027)

- Runtime archive with no-Landlock XZ: prepared and validated.
- Runtime marker patch in both Activities: applied and verified.
- Correct debug signing key: restored as the Gradle default symlink.
- Symlink fingerprint: verified to match the installed APK.
- Existing APK before the current build attempt: about 65 MB, timestamp 1 January 2027 17:09; this is not proof of the new build.
- Latest build was started in background; its result was not yet confirmed when this note was written.
- Build log: `/tmp/terminaltest-build.log`
- Build status: `/tmp/terminaltest-build.status`

**Next action:** inspect the status and log files. If the build succeeded, perform every verification in section 7 before copying/installing the APK.

---

## Handoff instruction for future ChatGPT sessions

Use this file as the primary project runbook. Do not ask the user to repeat checks already confirmed here. Recheck only values that may have changed or steps not yet verified. Continue with Terminal Test only, preserve the signing certificate and app data, avoid destructive Git commands, and wait for the user's output before advancing.
