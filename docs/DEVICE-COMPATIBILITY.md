# Device Compatibility

This document records the target device and compatibility checks for the standalone Arch Linux ARM Android project.

## Target device profile

| Property | Recorded value | Status |
|---|---|---|
| Android version | Android 14 | User-provided / previously observed |
| Android SDK | 34 | User-provided / previously observed |
| ABI | arm64-v8a | Confirmed on Android host with getprop |
| CPU architecture | AArch64 | Observed inside proot and in the Android shell script test |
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
getprop ro.product.cpu.abilist
```

Observed output included:

- Android shell UID: `10487` (application UID, not UID 0)
- Host kernel: `4.19.191-g52c8d4a17c63`
- `id -u`: `10487`
- `command -v su`: `/data/data/com.termux/files/usr/bin/su`
- ABI list: `arm64-v8a,armeabi-v7a,armeabi`
- `/data/local/tmp`: owned by `shell:shell`, mode `drwxrwx--x`
- Termux private files directory: owned by the Termux app UID

The user also ran `su -c id`. The observed response was:

```text
No su program found on this device. Termux
does not supply tools for rooting, see e.g.
http://www.androidcentral.com/root for
information about rooting Android.
```

Interpretation, kept separate from the observations:

- The shell is running under Android application UID 10487, not UID 0.
- The host ABI list includes arm64-v8a.
- A `su` executable exists in Termux's private bin directory, but the `su -c id` test reports that no usable su program is available on the device. Treat the device as non-root for project planning.
- The listed Termux private directory is owned by the Termux app UID. The command output does not establish broader access to other apps' private data.

## Termux-private shell script execution test

The following script was created in Termux's private home directory, made executable, and run:

```sh
cat > "$HOME/arch_test.sh" <<'EOF'
#!/system/bin/sh
echo "ANDROID_EXECUTION_OK"
uname -m
id
EOF

chmod +x "$HOME/arch_test.sh"
"$HOME/arch_test.sh"
```

Observed output:

```text
ANDROID_EXECUTION_OK
aarch64
uid=10487(u0_a487) gid=10487(u0_a487) groups=10487(u0_a487),3003(inet),9997(everybody),20487(u0_a487_cache),50487(all_a487) context=u:r:untrusted_app_27:s0:c231,c257,c512,c768
```

Conclusion:

- **Confirmed:** Termux can create and execute a shell script from its private home directory using Android's `/system/bin/sh`.
- **Not tested by this step:** execution of a native ELF binary or a GNU/Linux ARM64 binary linked against glibc.

## Native Android ELF execution test

A small C program was created and compiled in Termux using the installed Clang compiler:

```c
#include <stdio.h>
#include <unistd.h>

int main(void) {
    printf("ELF_EXECUTION_OK\\n");
    printf("PID: %d\\n", getpid());
    return 0;
}
```

Compiler identification:

```text
clang version 21.1.8
Target: aarch64-unknown-linux-android24
```

The generated executable was observed at `$HOME/elf_test` with size 6.1 KB and executable permissions. It was then run directly:

```sh
"$HOME/elf_test"
```

Observed output:

```text
ELF_EXECUTION_OK
PID: 13921
```

Conclusion:

- **Confirmed:** an ARM64 native Android ELF executable produced by Termux Clang can be launched directly from Termux-private storage on this device.
- **Confirmed:** the test program executed C runtime output and the `getpid()` system-library call.
- **Important limitation:** the compiler target is `aarch64-unknown-linux-android24`, not a GNU/Linux Arch target. This test does not establish compatibility with glibc-linked Arch binaries or prove that Arch Linux can run without proot.

## glibc package repository discovery

The user installed the Termux package `glibc-repo` version `1.0` and ran `pkg update`. The subsequent `pkg search glibc` output confirmed that the configured package index exposes an ARM64 glibc repository. Relevant search results included:

- `glibc` version `2.44`, architecture `aarch64` — GNU C Library.
- `glibc-runner` version `2.0-3`, architecture `all` — described by the package index as a tool for convenient use of glibc.
- `gcc-glibc` version `14.2.1-1`, architecture `aarch64` — GNU Compiler Collection.
- `clang-glibc` version `19.1.3`, architecture `aarch64`.

These are package-index observations only. The glibc runtime, runner, and compiler have **not** been installed or tested in this project. The repository provides a promising way to create a glibc-based proof of concept, but does not by itself establish that arbitrary Arch Linux binaries or a complete Arch userspace can run without proot.

## Runtime feasibility tests still required

- [x] Test execution of a suitable native Android ARM64 ELF binary from Termux-private storage.
- [ ] Test a GNU/Linux ARM64 ELF binary and determine whether it can run without proot or requires a compatibility layer.
- [ ] Determine whether an ordinary Android app can execute the chosen GNU/Linux binary within Android sandbox restrictions.
- [ ] Verify basic process creation, output capture, exit status, and termination for the candidate runtime.
- [ ] Verify filesystem behavior within app-private storage.
- [ ] Investigate required syscalls and Android sandbox restrictions.
- [ ] Investigate pseudo-terminal support for an interactive shell.
- [ ] Investigate graphics and input only after command-line execution is proven.

## Current assessment

**Status: Android host identity and ARM64 ABI confirmed; shell-script execution confirmed; native Android ARM64 ELF execution confirmed; no usable root access demonstrated; GNU/Linux Arch ELF execution without proot remains unproven.**

The device can execute both shell scripts and a native Android ELF binary from Termux-private storage. The native ELF was compiled for Android API 24 and therefore does not prove that a GNU/Linux Arch executable using glibc will run. The final runtime design must remain undecided until a GNU/Linux-targeted binary proof of concept succeeds on this device.

## Test log

Add dated entries below after each test. Include the command, environment (Android host, Termux, or proot), observed output, and conclusion. Separate observations from interpretations.
