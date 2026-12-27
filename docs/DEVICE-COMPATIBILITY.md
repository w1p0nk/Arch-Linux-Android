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

## Verified Android-host checks

The following commands were run from the ordinary Termux shell (not from Arch/proot):

```sh
id
uname -r
id -u
command -v su
ls -ld /data/local/tmp
ls -ld /data/data/com.termux/files
```

Observed output:

```text
uid=10487(u0_a487) gid=10487(u0_a487) groups=10487(u0_a487),3003(inet),9997(everybody),20487(u0_a487_cache),50487(all_a487) context=u:r:untrusted_app_27:s0:c231,c257,c512,c768
4.19.191-g52c8d4a17c63
10487
/data/data/com.termux/files/usr/bin/su
drwxrwx--x. 2 shell shell 3452 Mar 30  2023 /data/local/tmp
drwxrwx--x. 4 u0_a487 u0_a487 3452 Dec 22 23:02 /data/data/com.termux/files
```

Interpretation, kept separate from the observations:

- The shell is running under Android application UID 10487, not UID 0.
- The host kernel reported by Termux is `4.19.191-g52c8d4a17c63`.
- A `su` executable exists in Termux's private bin directory, but its existence does not prove that it can grant root privileges. Actual elevated execution has not been tested.
- The listed Termux private directory is owned by the Termux app UID. The command output does not establish broader access to other apps' private data.

**Current root assessment:** root access is not demonstrated; treat the device as non-root for project planning unless a later explicit privilege test proves otherwise.

## Runtime feasibility tests still required

- [ ] Verify whether an ordinary Android app can execute a suitable ARM64 Linux binary using a candidate no-proot approach.
- [ ] Verify basic process creation, output capture, exit status, and termination.
- [ ] Verify filesystem behavior within app-private storage.
- [ ] Investigate required syscalls and Android sandbox restrictions.
- [ ] Investigate pseudo-terminal support for an interactive shell.
- [ ] Investigate graphics and input only after command-line execution is proven.
- [ ] If needed, test whether the Termux `su` command can actually obtain elevated privileges; do not infer this from its path alone.

## Current assessment

**Status: Host checks completed; no-proot runtime feasibility remains unproven.**

The device reports an ARM64-compatible environment in the earlier checks, and the actual Android host kernel and app UID have now been observed from Termux. The available evidence does not demonstrate root access or prove that GNU/Linux ARM64 binaries can run directly without proot. The final runtime design must remain undecided until a proof of concept succeeds on this device.

## Test log

Add dated entries below after each test. Include the command, environment (Android host, Termux, or proot), observed output, and conclusion. Separate observations from interpretations.
