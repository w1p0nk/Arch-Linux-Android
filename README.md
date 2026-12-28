# Arch Linux ARM64 for Android

A standalone Android application that runs an Arch Linux ARM64 userspace on an unrooted ARM64 Android device. Android remains the host operating system and supplies the Linux kernel.

## Product target

- Interactive Arch Bash terminal embedded in the Android app.
- Full Arch Linux ARM64 root filesystem with persistent files and pacman.
- XFCE desktop using the Kali Dark GTK/window-manager theme and Flat-Remix-Blue-Dark icons, with Thunar, Mousepad, XFCE Terminal, and Chromium.
- TigerVNC Xvnc supplies a full X11 server; the noVNC client is embedded in the app, so no separate VNC app is required.
- No Termux, proot, root access, or external Linux app is required by the intended final app.
- User data and the installed root filesystem remain in app-private storage across app updates.

## Target device

| Property | Value |
|---|---|
| Android | 14 (SDK 34) |
| ABI | arm64-v8a |
| SoC | MediaTek MT6877V |
| RAM | 8 GB |
| Storage | 256 GB |

## Runtime architecture

1. The Android app extracts a GLIBC 2.44 runtime and the ARM64 dynamic loader into private app storage.
2. An ARM64 preload library virtualizes Linux absolute paths into the app's Arch root filesystem. This avoids relying on chroot, mount namespaces, proot, or root.
3. The first-run installer downloads the official Arch Linux ARM64 rootfs (about 791 MB) and verifies its detached OpenPGP signature against a public key whose fingerprint is pinned in the build.
4. The installer preserves /root and /home when activating a rootfs and excludes the Arch kernel, modules, and firmware because Android supplies the device kernel.
5. pacman initializes the Arch Linux ARM keyring and installs XFCE, TigerVNC, fonts, and desktop utilities.
6. The desktop runs on TigerVNC's Xvnc server. An embedded noVNC web client displays and controls it inside the Android app.

## Build and verification status

### Verified in GitHub Actions

- ARM64 guest path-virtualization preload compiles and is bundled with the GLIBC runtime.
- The Android app compiles with the embedded terminal emulator, rootfs installer, desktop installer, Xvnc launcher, and local noVNC bridge.
- The build downloads and bundles noVNC assets and Kali Dark theme assets.
- The Arch Linux ARM signing key is fetched during CI and its full fingerprint is checked before it is bundled.
- The APK packaging step checks for the GLIBC loader, preload library, noVNC page, Kali theme archive, and signing-key asset.

### Still requires target-device validation

- Downloading and verifying the official rootfs from the app.
- Extracting the complete rootfs correctly on Android 14.
- Initializing pacman keys and installing XFCE/TigerVNC packages.
- Interactive shell command execution, package updates, and persistence after app restart.
- Starting Xvnc, XFCE, and the embedded noVNC display on the target phone.
- Long-running stability, CPU/RAM use, touch/keyboard behavior, audio, and battery impact.

A successful GitHub Actions build is not proof that the complete Linux desktop has already run on the target phone. Device validation is required before calling the product fully ready.

## Important platform limitation

This application runs Arch Linux ARM64 userspace on the Android kernel. It does not replace Android, install an Arch kernel, or grant root privileges. Hardware access and kernel features remain subject to Android's app sandbox.

## Development and data policy

- Keep the same app-private rootfs and user files across updates.
- Do not ask the user to uninstall the previous prototype or wipe app data as a routine update step.
- The .next application ID is for ongoing development. The first public .release package must use a persistent signing key.
- Keep verified device results separate from assumptions and CI-only checks.
