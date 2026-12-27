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

- Repository created.
- Target device details recorded.
- Host-side checks and no-proot runtime feasibility tests are pending.
- No Linux runtime mechanism has been selected or proven.

## Next step

Run compatibility checks from the ordinary Termux shell, outside the Arch/proot session.
