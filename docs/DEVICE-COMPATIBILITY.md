# Device Compatibility

This document records the target device and compatibility checks for the standalone Arch Linux ARM Android project.

## Target device profile

| Property | Recorded value | Status |
|---|---|---|
| Android version | Android 14 | User-provided / previously observed |
| Android SDK | 34 | User-provided / previously observed |
| ABI | arm64-v8a | Previously observed |
| CPU architecture | AArch64 | Previously observed inside the current Arch/proot environment |
| SoC | MediaTek MT6877V | Device information |
| RAM | 8 GB | Device information |
| Storage capacity | 256 GB | Device information |

These details identify the intended test device. They do not prove that the proposed Linux runtime works.

## Existing diagnostic observations

The following commands were previously run from inside the Arch/proot environment:

```sh
getprop ro.build.version.release
getprop ro.build.version.sdk
getprop ro.product.cpu.abilist
uname -m
uname -r
id
command -v su
```

Reported output included:

- Android release: 14
- SDK: 34
- ABI: arm64-v8a
- `uname -m`: aarch64
- `uname -r`: 6.17.0-PRoot-Distro
- `id`: uid=0(root) inside the proot environment
- `command -v su`: /usr/sbin/su inside that environment

**Important:** these observations came from inside proot. The uid 0 result and the presence of an `su` executable inside that environment do not establish that the Android device itself is rooted. The reported kernel string is also not a verified host-kernel result.

## Host-side checks still required

Run these commands from the ordinary Termux shell, after leaving the Arch/proot session:

```sh
echo "=== ANDROID HOST ==="
id
uname -r

echo "=== ROOT CHECK ==="
id -u
command -v su

echo "=== FILESYSTEM PATHS ==="
ls -ld /data/local/tmp
ls -ld /data/data/com.termux/files
```

Record the complete output and the Android shell context. Do not interpret the existence of a `su` command alone as proof of root access; verify actual host privileges.

## Runtime feasibility tests still required

- [ ] Verify whether an ordinary Android app can execute a suitable ARM64 Linux binary using a candidate no-proot approach.
- [ ] Verify basic process creation, output capture, exit status, and termination.
- [ ] Verify filesystem behavior within app-private storage.
- [ ] Investigate required syscalls and Android sandbox restrictions.
- [ ] Investigate pseudo-terminal support for an interactive shell.
- [ ] Investigate graphics and input only after command-line execution is proven.

## Current assessment

**Status: Incomplete — host checks pending.**

ARM64 is a promising target architecture, but no-proot execution has not yet been demonstrated. The final runtime design must remain undecided until a proof of concept succeeds on this device.

## Test log

Add dated entries below after each test. Include the command, environment (Android host, Termux, or proot), observed output, and conclusion. Separate observations from interpretations.
