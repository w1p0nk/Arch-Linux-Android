# Arch Linux ARM on Android

A project to investigate and develop a standalone Android application that runs an Arch Linux ARM64 userspace on an unrooted Android device.

## Goals

- Keep Android as the device's primary operating system.
- Target Arch Linux ARM64.
- Do not require Termux, proot, or root in the final application.
- Investigate terminal, file manager, package management, and possible XFCE desktop support.
- Measure resource use and stability on the target phone.

## Target device

| Property | Value |
|---|---|
| Android | 14 (SDK 34) |
| ABI | arm64-v8a |
| SoC | MediaTek MT6877V |
| RAM | 8 GB |
| Storage | 256 GB |

## Technical caveat

The application will continue to use the Android device's kernel. A normal unrooted Android app does not automatically have the privileges or kernel interfaces required by a conventional Linux installation. Running Linux ARM64 programs without proot is the key feasibility question and must be demonstrated before selecting the runtime architecture.

## Roadmap

1. Inspect the Android host environment and app sandbox.
2. Research and test execution of Linux ARM64 binaries without Termux, proot, or root.
3. Design the Android application and process lifecycle.
4. Implement and validate the Linux runtime.
5. Integrate an Arch Linux ARM64 root filesystem and pacman.
6. Add terminal and file manager features.
7. Investigate graphics and desktop support, including XFCE.
8. Optimize memory, CPU, storage, battery use, and reliability.
9. Build and test release APKs and in-place updates.

## Development rules

- Work one step at a time and verify each step before proceeding.
- Keep existing Termux/Arch installations for temporary diagnostics; do not remove them yet.
- Clearly separate verified results from hypotheses and pending tests.
- Do not claim a feature works until it has been tested on the target device.
- Preserve the same Android application ID and signing key for in-place updates.

## Current status

### Verified on the target Android device (2026-12-28)

The following checks were performed from the ordinary Termux shell, outside the Arch/proot session, using the isolated GLIBC 2.44 runtime and the existing Arch ARM64 root filesystem:

- Android host: Android 14 / SDK 34, ABI arm64-v8a, kernel aarch64.
- Native Android executable: a Clang-built ARM64 test program ran successfully as the ordinary app UID (10487).
- GLIBC 2.44: its dynamic loader successfully loaded libc.so.6 and executed an Arch-GCC-built test binary directly, without proot or root. The test reported GLIBC_VERSION=2.44-0 and exit code 0.
- Arch userland: Arch Bash 5.3.20, GNU ls 9.12, uname, and readlink executed successfully through the GLIBC 2.44 loader.
- Filesystem: create/read, mkdir, copy, move, symlink, chmod/stat, grep/sed, tar listing, and cleanup all passed in app-accessible storage.
- Process/runtime: fork/waitpid, signal handling, pthread creation/join, DNS lookup, and outbound TCP connection all passed.
- GLIBC 2.43 loader test returned SIGSYS (exit 159) in the tested direct-execution path. GLIBC 2.44 is the current runtime candidate.

### Not yet verified

- Execution from the new application's own private sandbox (rather than Termux's sandbox).
- Android APK process lifecycle, foreground service behavior, and stop/restart handling.
- Full Arch root filesystem startup and interactive shell inside the APK.
- pacman operations, package scripts, broader syscall compatibility, and long-running stability.
- Mount, chroot, namespaces, desktop/GUI support, and kernel features requiring Android privileges.

A minimal Android Gradle project skeleton and GitHub Actions debug-APK workflow have now been added. The workflow run has not yet been confirmed, and no APK artifact has been verified or installed. The tests above establish runtime feasibility in Termux's app context, not completion of the standalone Android application.

## Next step

Confirm the first GitHub Actions debug-APK build, install the APK, then repeat the GLIBC 2.44 execution test from that APK's own private app directory.
