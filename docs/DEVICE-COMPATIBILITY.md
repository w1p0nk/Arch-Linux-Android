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

## Manually extracted glibc 2.44 proof-of-concept tests

**Environment:** ordinary Termux shell on the Android host (not Arch/proot). The glibc package was downloaded and extracted under $HOME/glibc-test; it was not installed system-wide. Test programs were compiled for aarch64-linux-gnu using Termux Clang/LLD, the extracted glibc startup objects and headers, and linked against the extracted libc.so.6. They were launched explicitly through the extracted glibc dynamic loader. Termux sets LD_PRELOAD to libtermux-exec-ld-preload.so, so each successful loader invocation used env -u LD_PRELOAD for that command only.

### Simple glibc program

The test program called printf() and getpid(). Running it through the extracted loader produced:

```text
GLIBC_EXECUTION_OK
PID: 22213
```

**Confirmed:** a small AArch64 GNU/Linux-targeted program linked to the extracted glibc 2.44 runtime can execute on the Android host from Termux-private storage when invoked through that loader with LD_PRELOAD unset.

### Basic identity, kernel, and filesystem calls

A second glibc-linked test called getuid(), uname(), and stat("/data/local/tmp", ...). Observed output:

```text
GLIBC_FILESYSTEM_TEST
UID: 10487
Kernel: 4.19.191-g52c8d4a17c63
Filesystem access: OK
```

**Confirmed:** these specific calls succeeded in this test context. The reported UID is the Termux Android application UID. The filesystem test proves access to that specific path, not unrestricted filesystem access.

### Process creation and waiting

A third glibc-linked test called fork(), printed from the child, exited the child, and used waitpid() in the parent. Observed output:

```text
PROCESS_TEST_START
CHILD_PROCESS_OK
PARENT_PROCESS_OK
```

**Confirmed:** this test successfully created a child process, ran the child branch, and returned to the parent after waitpid().

### Important limits

- These are small proof-of-concept programs, not a complete Arch Linux userspace.
- They were run from Termux and use files extracted from a Termux glibc package. They do not prove that an independent Android APK can provide the same runtime without depending on Termux.
- The tests do not establish compatibility with arbitrary Arch packages, all Linux syscalls, namespaces, mounts, networking, services, terminal emulation, or desktop environments.
- The first attempt to run the loader without clearing Termux's LD_PRELOAD failed while resolving libc.so; clearing LD_PRELOAD for the individual loader command allowed the simple test to run. This is an observed workaround, not a complete diagnosis of every possible loader interaction.
- The process test required the Termux ARM64 kernel header directory at $PREFIX/include/aarch64-linux-android to compile successfully; this is a build-time header dependency, not evidence that the runtime depends on Android-specific headers.

## Updated runtime feasibility checklist

- [x] Test execution of a suitable native Android ARM64 ELF binary from Termux-private storage.
- [x] Execute a small AArch64 GNU/Linux-targeted ELF linked against manually extracted glibc 2.44 through its dynamic loader.
- [x] Test selected identity, kernel-information, and filesystem calls from a glibc-linked program.
- [x] Test fork() and waitpid() from a glibc-linked program.
- [x] Test execve() and launching another glibc-linked executable.
- [ ] Determine whether an ordinary Android app can execute the chosen GNU/Linux binary within Android sandbox restrictions, without Termux.
- [ ] Verify filesystem behavior within app-private storage and document Android sandbox boundaries.
- [ ] Investigate other required syscalls and Android sandbox restrictions.
- [ ] Investigate pseudo-terminal support for an interactive shell.
- [ ] Investigate graphics and input only after command-line execution is proven.

## Updated current assessment

**Status: a limited glibc 2.44 ARM64 proof of concept now runs on the Android host from Termux without proot, using the extracted loader and clearing Termux's LD_PRELOAD for the invocation. Selected libc calls, access to one tested filesystem path, fork(), waitpid(), and execve() have succeeded. A standalone APK runtime and a complete Arch Linux userspace remain unproven.**


### Replacing a process with execve()

A parent glibc-linked program called execve() to replace itself with a separately compiled glibc-linked child executable. Both binaries were launched from Termux-private storage using the extracted glibc 2.44 dynamic loader. The parent invocation used env -u LD_PRELOAD and --library-path pointing to the extracted glibc library directory.

Observed output:

```text
EXECVE_PARENT_BEFORE
EXECVE_CHILD_EXECUTION_OK
CHILD_PID: 25227
```

**Confirmed:** execve() successfully replaced the parent process image with the child executable in this test context. The child ran and reported its process ID. Together with the earlier fork()/waitpid() test, this confirms these specific basic process operations work for the tested glibc-linked programs under the Termux app UID.

**Limitations:** this is still a narrow Termux-based proof of concept. It does not prove that an independent APK can launch arbitrary GNU/Linux binaries, that all execve() cases or executable formats work, or that a complete Arch Linux userspace can run without Termux/proot.


### Pseudo-terminal allocation

A glibc-linked test program used posix_openpt(), grantpt(), unlockpt(), ptsname(), and open() to create a PTY master/slave pair. It was compiled for AArch64 GNU/Linux using the extracted glibc 2.44 headers/runtime and the Termux ARM64 kernel headers, then launched through the extracted glibc loader with Termux's LD_PRELOAD unset for that invocation.

Observed output:

```text
PTY_ALLOCATION_OK
PTY slave: /dev/pts/27
```

**Confirmed:** the tested process successfully allocated a PTY master, unlocked it, obtained a slave path, and opened the slave device in this Termux app context.

**Limitations:** this test verifies PTY allocation and opening only. It does not prove standalone APK support, controlling-terminal/session behavior, signal delivery, or interactive shell operation.


### PTY bidirectional data transfer

A follow-up glibc-linked test disabled ECHO on the PTY slave using tcgetattr()/tcsetattr(), then wrote a newline-terminated message from the master and read it from the slave. It subsequently wrote the message from the slave and read it from the master. The test was launched through the extracted glibc 2.44 loader with Termux's LD_PRELOAD unset for that invocation.

Observed output:

```text
MASTER_TO_SLAVE: PTY_BIDIRECTIONAL_OK
SLAVE_TO_MASTER: PTY_BIDIRECTIONAL_OK
```

**Confirmed:** both directions transferred the expected message in this test context. Disabling ECHO avoids mistaking line-discipline echo for a genuine slave-to-master write.

**Limitations:** this is a small blocking-I/O test with a newline-terminated message. It does not verify partial I/O handling, interactive shell operation, terminal resize, controlling-terminal/session setup, job control, or signal delivery. It does not establish standalone APK support.


### forkpty() and child shell output

A glibc-linked test called forkpty() to create a child process attached to a pseudo-terminal. The child executed Android's /system/bin/sh with a command that printed a marker. The parent read the output from the PTY master and then waited for the child with waitpid(). The test was launched through the extracted glibc 2.44 loader with Termux's LD_PRELOAD unset for that invocation.

Observed output:

```text
PARENT_RECEIVED: FORKPTY_CHILD_SHELL_OK
FORKPTY_PARENT_OK
```

**Confirmed:** forkpty() succeeded in this test context; the child successfully executed /system/bin/sh; the parent received the child's output through the PTY master; and waitpid() returned successfully.

**Limitations:** the child ran a one-shot shell command, not an interactive shell session. This does not verify keyboard input, terminal line editing, controlling-terminal/session details beyond forkpty()'s successful use here, job control, terminal resize, or signal delivery. It does not establish standalone APK support.


### Interactive shell input and output through forkpty()

A follow-up glibc-linked test used forkpty() to launch Android's /system/bin/sh as a shell attached to a PTY. The child disabled terminal ECHO before executing the shell. The parent waited until the shell prompt appeared, then sent a command that used shell printf with octal escapes to produce the marker INTERACTIVE_INPUT_OK. Because the marker was not present literally in the command text, receiving it provided evidence of shell command execution rather than merely echoed input. The parent read the marker from the PTY master and then sent exit.

Observed output included:

```text
SHELL_READY
PARENT_RECEIVED:
...
INTERACTIVE_INPUT_OK
INTERACTIVE_PTY_TEST_FINISHED
```

**Confirmed:** in this Termux app context, forkpty() launched an interactive /system/bin/sh session; the parent detected the shell prompt, sent a command through the PTY master, and received the command's generated output through the PTY master. This demonstrates basic interactive shell input/output for this test.

**Limitations:** this does not yet verify job control, terminal resize, interactive applications such as editors, comprehensive signal behavior, robust handling of partial I/O or shell termination, or operation from a standalone APK without Termux.

## Updated PTY test checklist

- [x] Allocate a PTY master/slave pair and open the slave from a glibc-linked process.
- [x] Verify a combined batch of NUL (`0x00`), Tab/Ctrl+I (`0x09`), and DEL (`0x7f`) bytes reaches the child process intact through the PTY with noncanonical input and terminal input translations/software flow control disabled.
- [x] Verify a combined batch of ten control bytes (Ctrl+H, Ctrl+J, Ctrl+M, Ctrl+O, Ctrl+Q, Ctrl+S, Ctrl+\\, Ctrl+], Ctrl+^, and Ctrl+_) reaches the child process in order through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify basic bidirectional data transfer between PTY master and slave with ECHO disabled.
- [x] Verify forkpty() can launch /system/bin/sh and deliver its output to the parent through the PTY master.
- [x] Verify basic interactive shell prompt detection, command input, command execution, and output capture through forkpty().
- [x] Verify Ctrl+C interrupts a foreground sleep command and returns the interactive shell to its prompt.
- [x] Verify Ctrl+Z/SIGTSTP and single-job `bg`/`fg` job control in the automated PTY harness.
- [x] Verify PTY terminal resize and SIGWINCH delivery.
- [x] Verify multiple concurrent background jobs and their termination; [ ] test interactive terminal applications.
- [x] Verify noncanonical single-character input through PTY termios settings, without waiting for Enter and without terminal echo.
- [x] Verify an ANSI/VT-style Up Arrow escape sequence (`ESC [ A`) reaches the child process intact through the PTY.
- [x] Verify an ANSI/VT-style Down Arrow escape sequence (`ESC [ B`) reaches the child process intact through the PTY.
- [x] Verify an ANSI/VT-style Left Arrow escape sequence (`ESC [ D`) reaches the child process intact through the PTY.
- [x] Verify an ANSI/VT-style Right Arrow escape sequence (`ESC [ C`) reaches the child process intact through the PTY.
- [x] Verify a Home key escape sequence (`ESC [ H`) reaches the child process intact through the PTY.
- [x] Verify an End key escape sequence (`ESC [ F`) reaches the child process intact through the PTY.
- [x] Verify a Backspace/DEL byte (`0x7f`) reaches the child process intact through the PTY.
- [x] Verify interactive mksh line editing with Backspace at end-of-line and in the middle of a command.
- [x] Verify interactive mksh line editing with character insertion, Delete, Home, and End in a combined PTY test.
- [x] Verify the Delete key escape sequence (`ESC [ 3 ~`) reaches the child process intact through the PTY.
- [x] Verify the Tab key byte (`0x09`) reaches the child process intact through the PTY.
- [x] Verify the Escape key byte (`0x1b`) reaches the child process intact through the PTY.
- [x] Verify the Ctrl+A byte (`0x01`) reaches the child process intact through the PTY.
- [x] Verify the Ctrl+C byte (`0x03`) reaches the child process intact through the PTY with `ISIG` disabled.
- [x] Verify the Ctrl+D byte (`0x04`) reaches the child process intact through the PTY with noncanonical input enabled.
- [x] Verify the Ctrl+Z byte (`0x1a`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+L byte (`0x0c`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+U byte (`0x15`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+K byte (`0x0b`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+W byte (`0x17`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+E byte (`0x05`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+B byte (`0x02`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+F byte (`0x06`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+N byte (`0x0E`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+P byte (`0x10`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+R byte (`0x12`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+T byte (`0x14`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+Y byte (`0x19`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+V byte (`0x16`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+X byte (`0x18`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.
- [x] Verify the Ctrl+G byte (`0x07`) reaches the child process intact through the PTY with noncanonical input and `ISIG` disabled.

### Ctrl+C / SIGINT through the PTY

A glibc-linked test launched an interactive /system/bin/sh through forkpty(). After detecting the shell prompt, the parent sent the command `sleep 30` through the PTY master, waited briefly, and then wrote the terminal interrupt character Ctrl+C (byte 0x03) to the PTY master. The parent then waited for the shell prompt to return.

Observed output:

```text
SHELL_READY
CTRL_C_PROMPT_RETURNED
PTY_OUTPUT:
sleep 30
130|:/data/data/com.termux/files/home $
PTY_SIGINT_TEST_FINISHED
```

**Confirmed:** the foreground sleep command was interrupted through the PTY; the shell returned to its prompt; and the displayed status value 130 is consistent with a command terminated by SIGINT (128 + signal number 2).

**Limitations:** this verifies this Ctrl+C foreground-interrupt scenario only. It does not establish full job control, Ctrl+Z/SIGTSTP behavior, process-group edge cases, terminal resize, or comprehensive signal handling. It was tested under Termux, not from a standalone APK.

## PTY test checklist

- [x] Allocate a PTY master/slave pair and open the slave from a glibc-linked process.
- [x] Verify basic bidirectional data transfer between PTY master and slave with ECHO disabled.
- [x] Verify forkpty() can launch /system/bin/sh and deliver its output to the parent through the PTY master.
- [x] Verify basic interactive shell prompt detection, command input, command execution, and output capture through forkpty().
- [x] Verify Ctrl+Z/SIGTSTP stops a foreground sleep command and that the shell's `jobs` command reports it as `Stopped`.
- [x] Verify single-job `bg`/`fg` continuation in interactive mksh after explicitly enabling `set -o monitor`.
- [x] Verify terminal resize and SIGWINCH delivery through the PTY.
- [ ] Verify comprehensive signal behavior and interactive terminal applications; [x] verify multiple concurrent background jobs and their termination.


### Ctrl+Z / SIGTSTP and stopped-job reporting through the PTY

A glibc-linked test launched an interactive `/system/bin/sh` through `forkpty()`. After detecting the shell prompt, the parent sent `sleep 30` through the PTY master, then wrote the terminal suspend character Ctrl+Z (byte 0x1a). The parent observed the shell prompt return and issued `jobs` to inspect the shell's job table. The test then sent cleanup/exit commands so the shell and test program could finish.

Observed output:

```text
SHELL_READY
CTRL_Z_PROMPT_RETURNED
PTY_OUTPUT:
sleep 30
[1] + Stopped              sleep 30
:/data/data/com.termux/files/home $
JOBS_OUTPUT:
jobs
[1] + Stopped              sleep 30
:/data/data/com.termux/files/home $
PTY_SIGTSTP_TEST_FINISHED
```

**Confirmed:** in this Termux app context, Ctrl+Z sent through the PTY caused the foreground `sleep` job to become stopped; the interactive shell returned to its prompt; and `jobs` reported the job as `Stopped`. The test program subsequently completed and printed its finish marker.

**Limitations:** this is a basic foreground-stop and job-table reporting test. It does not yet verify resuming jobs with `fg` or `bg`, multiple concurrent jobs, process-group edge cases, terminal resize, interactive terminal applications, or operation from a standalone APK without Termux.


### mksh job control: `bg` and `fg` (2026-12-27)

A direct interactive-shell test was performed in the ordinary Termux shell using Android's `/system/bin/sh` (MirBSD Korn Shell, mksh R59). The shell's monitor option was initially off. Running `set -o monitor` at the interactive prompt changed the reported status to `monitor on`.

The following sequence was then tested:

1. Run `sleep 120` in the foreground and press Ctrl+Z. mksh reported:
   ```text
   [1]+  Stopped                    sleep 120
   ```
2. Run `bg %1`. mksh reported:
   ```text
   [1]+ sleep 120 &
   ```
3. Run `jobs` while the process was still active. mksh reported:
   ```text
   [1]+  Running                    sleep 120 &
   ```
4. Run `fg %1`. The `sleep 120` command returned to the foreground.
5. Press Ctrl+C. The shell prompt returned:
   ```text
   fg %1
   sleep 120
   ^C
   ~ $
   ```

**Confirmed:** in an interactive mksh R59 session on this Android/Termux device, enabling `set -o monitor` allows a stopped foreground `sleep` job to be resumed in the background with `bg`, observed as `Running` with `jobs`, brought back to the foreground with `fg`, and interrupted with Ctrl+C.

**Important qualification:** monitor mode was explicitly enabled manually before this successful sequence. The earlier forkpty harness tests did not enable monitor mode and showed the job remaining stopped after `bg`. This successful manual test therefore does not yet prove that the current PTY harness or a future standalone app enables monitor mode automatically. A follow-up should explicitly enable monitor mode in the PTY child shell (and verify the result there) before repeating the automated `bg`/`fg` test.

**Limitations:** this verifies one foreground job and the tested `Ctrl+Z → bg → jobs(Running) → fg → Ctrl+C` sequence only. It does not verify multiple simultaneous jobs, terminal resize, interactive terminal applications, all process-group edge cases, or standalone APK behavior.


### Automated PTY job control: `bg`, `fg`, and Ctrl+C (2026-12-27)

A glibc-linked test harness launched Android's `/system/bin/sh -i` using `forkpty()`. The parent disabled terminal ECHO in the child before exec, waited for the interactive prompt, and sent `set -o monitor` followed by a marker command. The shell's options output confirmed `monitor on`.

The harness then ran `sleep 120`, sent Ctrl+Z through the PTY master, and observed the shell prompt return. It issued `bg %1` and ran `ps -o pid,ppid,pgid,stat,args` from the shell. The sleep process was observed with state `T` before `bg` and state `S` after `bg`. The harness then issued `fg %1`, sent Ctrl+C through the PTY master, and waited for the prompt to return.

Observed output from the successful run included:

```text
SHELL_READY
MONITOR_ENABLED
JOB_STOPPED
...
6647  6646  6647 T    sleep 120
...
bg %1
[1] \\sleep 120
...
6647  6646  6647 S    sleep 120
...
BG_CONFIRMED_RUNNING
...
fg %1
\\sleep 120
...
130|:/data/data/com.termux/files/home $
...
PTY_FG_BG_TEST3_FINISHED
```

**Confirmed:** in this Termux app context, the glibc-linked `forkpty()` harness successfully launched an interactive mksh shell, enabled monitor mode, stopped a foreground job with Ctrl+Z, resumed it with `bg`, verified the process state changed from stopped (`T`) to sleeping/runnable wait (`S`) using `ps`, returned it to the foreground with `fg`, and interrupted it with Ctrl+C. The shell returned to its prompt and the harness completed.

**Important observation:** during the automated tests, mksh's `jobs` output sometimes continued to display `Stopped` after `bg`, even while `ps` showed the same sleep process in state `S`. A separate direct-shell test did report `Running` after `bg`. Therefore, the automated test uses the process state from `ps` as the evidence that the job resumed; the discrepancy in the job-table display remains unexplained and should not be represented as resolved.

**Limitations:** this covers one `sleep` job and the tested Ctrl+Z → `bg` → `fg` → Ctrl+C sequence. It does not verify multiple concurrent jobs, terminal resize, interactive terminal applications, every process-group edge case, or operation from a standalone APK without Termux.


### PTY terminal resize and SIGWINCH (2026-12-27)

A glibc-linked test program used `forkpty()` to create a PTY with an initial window size of 24 rows by 80 columns. The child installed a `SIGWINCH` handler and read the initial size using `ioctl(TIOCGWINSZ)`. The parent then changed the PTY size through the master descriptor using `ioctl(TIOCSWINSZ)`, setting it to 40 rows by 120 columns. The child waited for the signal and read the updated size.

Observed output:

```text
CHILD_READY:
CHILD_INITIAL_SIZE=24x80
PARENT_RESIZED_TO=40x120
RESIZE_OUTPUT:
SIGWINCH_RECEIVED
CHILD_NEW_SIZE=40x120
PTY_RESIZE_TEST_PASSED
```

**Confirmed:** in this Termux app context, the PTY initially reported 24×80; changing the PTY master window size to 40×120 caused the child process to receive `SIGWINCH`; and the child successfully read the updated 40×120 dimensions.

**Limitations:** this verifies the PTY window-size ioctl and signal-delivery path in this small `forkpty()` test. It does not yet verify that a terminal UI automatically tracks Android screen rotations or resizes, that interactive terminal applications redraw correctly, or that the same behavior works from a standalone APK without Termux.


### Multiple concurrent background jobs through the PTY (2026-12-27)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh -i`. The child disabled terminal ECHO before executing the shell so that command input would not be mistaken for command output. The parent waited for the shell prompt, enabled monitor mode with `set -o monitor`, and sent commands to start two `sleep 120` processes in the background.

The shell printed distinct job numbers and PIDs for both jobs. After a short delay, `ps` showed both `sleep 120` processes simultaneously, each in state `S`. The harness then sent `kill %1 %2`, waited for the jobs, and printed a completion marker only after the shell executed the cleanup commands.

Observed output included:

```text
[1] 9947
[2] 9949
MULTI_JOBS_STARTED
9947  9935  9947 S    sleep 120
9949  9935  9949 S    sleep 120
kill %1 %2
[2] + Terminated           sleep 120
[1] - Terminated           sleep 120
wait
MULTI_JOBS_CLEANED
MULTI_JOB_TEST_PASSED
```

**Confirmed:** in this Termux app context, the interactive shell ran two background jobs concurrently; both processes were visible simultaneously in the process table; the shell accepted job-specification termination using `kill %1 %2`; and `wait` completed after both jobs were terminated. Terminal ECHO was disabled and the harness waited for a marker generated by shell execution, avoiding the false-positive issue in the initial version of this test.

**Limitations:** this verifies two simple background `sleep` jobs and their termination in this test. It does not verify pipelines, job dependencies, high process counts, long-running workloads, interactive terminal applications, or standalone APK operation without Termux.


### Shell pipeline through the PTY (2026-12-27)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh -i`. The child disabled terminal ECHO before executing the shell. The parent waited for the shell prompt and sent the pipeline:

```sh
printf 'alpha\nbeta\ngamma\n' | wc -l
```

The harness then waited for a separate completion marker printed by the shell after the pipeline.

Observed output:

```text
:/data/data/com.termux/files/home $ printf 'alpha\nbeta\ngamma\n' | wc -l
3
:/data/data/com.termux/files/home $ echo PIPELINE_TEST_FINISHED
PIPELINE_TEST_FINISHED
PTY_PIPELINE_TEST_PASSED
```

**Confirmed:** in this Termux app context, the interactive shell executed a pipeline connecting `printf` to `wc -l` through the PTY session and produced the expected line count, `3`. The harness detected a separate post-pipeline marker, rather than relying on echoed command input.

**Limitations:** this verifies one simple two-command pipeline and its output. It does not establish behavior for complex pipelines, large data streams, pipeline failures or exit-status policy, interactive terminal applications, or standalone APK operation without Termux.


### PTY noncanonical single-character input (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test read the terminal attributes with `tcgetattr()`, disabled canonical input and echo (`ICANON` and `ECHO`), set `VMIN=1` and `VTIME=0`, and then attempted to read one character. The parent wrote the character `x` to the PTY master. The child compared the received character and wrote a success marker only when it matched.

Observed output:

```text
TERMios_OUTPUT:
RAW_INPUT_OK

PTY_TERMIOS_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received a single character through the PTY without waiting for a newline/Enter key. The success marker was written by the child after checking the received character. With ECHO disabled, the typed character was not echoed by the PTY line discipline in this test.

**Terminology and limitations:** this test verifies noncanonical single-character input, not a complete POSIX raw mode configuration. Other terminal flags, special-character handling, escape-sequence parsing, keyboard events, terminal applications, and standalone APK operation were not tested.


### PTY arrow-key escape sequence (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child disabled canonical input and ECHO, then read exactly three bytes from its terminal input. The parent wrote the Up Arrow sequence as the byte array `0x1b, '[', 'A'` (ESC followed by left bracket and capital A). The child compared all three bytes and emitted a success marker only if they matched.

Observed output:

```text
ESCAPE_OUTPUT:
^[[AARROW_UP_OK

PTY_ESCAPE_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the three-byte Up Arrow escape sequence in the expected order and identified it correctly. The `^[[A` visible in the captured output is consistent with the PTY echoing the bytes before the child had applied its ECHO-disabled terminal settings; the child-side comparison and success marker establish that the input bytes were received.

**Limitations:** this verifies one Up Arrow sequence only. It does not test other arrow keys, Home/End, function keys, alternate terminal modes, escape-sequence timeout/parsing logic, a terminal emulator's key mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Down Arrow escape sequence (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child disabled canonical input and ECHO, then read exactly three bytes from its terminal input. The parent wrote the Down Arrow sequence as the byte array `0x1b, '[', 'B'` (ESC followed by left bracket and capital B). The child compared all three bytes and emitted a success marker only if they matched.

Observed output:

```text
ESCAPE_OUTPUT:
^[[BARROW_DOWN_OK

PTY_ARROW_DOWN_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the three-byte Down Arrow escape sequence in the expected order and identified it correctly.

**Limitations:** this verifies the Down Arrow sequence only. It does not test other arrow keys, Home/End, function keys, escape-sequence parsing timeouts, a terminal emulator's key mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Left Arrow escape sequence (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child disabled canonical input and ECHO, then read exactly three bytes from its terminal input. The parent wrote the Left Arrow sequence as the byte array `0x1b, '[', 'D'` (ESC followed by left bracket and capital D). The child compared all three bytes and emitted a success marker only if they matched.

Observed output:

```text
ESCAPE_OUTPUT:
^[[DARROW_LEFT_OK
PTY_ARROW_LEFT_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the three-byte Left Arrow escape sequence in the expected order and identified it correctly.

**Limitations:** this verifies the Left Arrow sequence only. It does not test the Right Arrow key, Home/End, function keys, escape-sequence parsing timeouts, a terminal emulator's key mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Right Arrow escape sequence (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child disabled canonical input and ECHO, then read exactly three bytes from its terminal input. The parent wrote the Right Arrow sequence as the byte array `0x1b, '[', 'C'` (ESC followed by left bracket and capital C). The child compared all three bytes and emitted a success marker only if they matched.

Observed output:

```text
ESCAPE_OUTPUT:
^[[CARROW_RIGHT_OK

PTY_ARROW_RIGHT_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the three-byte Right Arrow escape sequence in the expected order and identified it correctly.

**Limitations:** this verifies the Right Arrow sequence only. It does not test Home/End, function keys, escape-sequence parsing timeouts, a terminal emulator's key mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Home key escape sequence (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child disabled canonical input and ECHO, then read exactly three bytes from its terminal input. The parent wrote the Home key sequence as the byte array `0x1b, '[', 'H'` (ESC followed by left bracket and capital H). The child compared all three bytes and emitted a success marker only if they matched.

Observed output:

```text
HOME_OUTPUT:
^[[HHOME_KEY_OK

PTY_HOME_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the three-byte Home key escape sequence in the expected order and identified it correctly.

**Limitations:** this verifies the tested Home sequence (`ESC [ H`) only. It does not test alternate Home encodings, End, function keys, escape-sequence parsing timeouts, a terminal emulator's key mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY End key escape sequence (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child disabled canonical input and ECHO, then read exactly three bytes from its terminal input. The parent wrote the End key sequence as the byte array `0x1b, '[', 'F'` (ESC followed by left bracket and capital F). The child compared all three bytes and emitted a success marker only if they matched.

Observed output:

```text
END_OUTPUT:
^[[FEND_KEY_OK

PTY_END_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the three-byte End key escape sequence in the expected order and identified it correctly.

**Limitations:** this verifies the tested End sequence (`ESC [ F`) only. It does not test alternate End encodings, function keys, escape-sequence parsing timeouts, a terminal emulator's key mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Backspace/DEL byte input (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child disabled canonical input and ECHO, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` only after applying those terminal settings. The parent waited to receive that readiness marker before writing the single byte `0x7f` (DEL) to the PTY master. The child compared the received byte and printed a success marker only when it matched.

Observed output:

```text
BACKSPACE_OUTPUT:
CHILD_READY
BACKSPACE_KEY_OK

PTY_BACKSPACE_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x7f` intact through the PTY after entering noncanonical, no-echo input mode. Waiting for `CHILD_READY` before sending the byte avoids the startup timing race in the initial test harness.

**Limitations:** this verifies delivery of the DEL byte only. It does not verify visual character erasure, shell line editing behavior, alternate Backspace encodings such as `0x08`, an Android keyboard or terminal emulator's Backspace mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Delete key escape sequence (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child configured noncanonical input with ECHO disabled, then printed `CHILD_READY` after the terminal was ready to receive input. The parent waited for that marker before writing the Delete key sequence (`ESC [ 3 ~`) to the PTY master. The child compared the received bytes and printed a success marker only when the sequence matched.

Observed output:

```text
DELETE_OUTPUT:
CHILD_READY
DELETE_KEY_OK
PTY_DELETE_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the tested Delete key escape sequence (`ESC [ 3 ~`) intact through the PTY.

**Limitations:** this verifies delivery of this escape sequence only. It does not verify an Android keyboard or terminal emulator's Delete mapping, actual deletion behavior in a terminal editor, alternate Delete encodings, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+Z control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x1a` (Ctrl+Z) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_Z_BYTE_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x1a` through the PTY and the test harness completed successfully. This is a byte-delivery test, separate from the earlier Ctrl+Z/SIGTSTP job-control test.

**Limitations:** this verifies delivery of the Ctrl+Z byte with ISIG disabled only. It does not verify Android keyboard mapping, shell job-control behavior from this byte in other terminal modes, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+D control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x04` (Ctrl+D) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_D_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x04` through the PTY and the test harness completed successfully.

**Limitations:** because canonical input was disabled, this verifies delivery of the Ctrl+D byte only. It does not verify canonical-mode EOF behavior, Android keyboard mapping, shell behavior on Ctrl+D, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+C control byte with ISIG disabled (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. Disabling ISIG is important here: it makes the Ctrl+C byte an ordinary input byte rather than having the terminal line discipline generate SIGINT. The parent waited for readiness, then wrote byte `0x03` to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_C_BYTE_TEST_PASSED
```

**Confirmed:** in this Termux app context, with ISIG disabled, the child received byte `0x03` through the PTY and the test harness completed successfully. This is a byte-delivery test, separate from the earlier test in which Ctrl+C generated SIGINT for a foreground process.

**Limitations:** this verifies delivery of the Ctrl+C byte with ISIG disabled only. It does not verify Android keyboard mapping, shell line-editing shortcuts, behavior with ISIG enabled, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+A input (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child configured noncanonical input with ECHO disabled, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote the Ctrl+A control byte (`0x01`) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_A_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the tested Ctrl+A byte (`0x01`) through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+A byte only. It does not verify shell line-editing behavior (such as moving to the beginning of a line), text selection, Android keyboard shortcuts, interactive terminal applications, or standalone APK operation without Termux.


### PTY Escape key input (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child configured noncanonical input with ECHO disabled, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote the Escape byte (`0x1b`) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_ESC_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the tested Escape byte (`0x1b`) through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Escape byte only. It does not verify escape-sequence parsing, Escape-key timing behavior, Android keyboard or terminal emulator key mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Tab key input (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child configured noncanonical input with ECHO disabled, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote the Tab byte (`0x09`) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_TAB_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received the tested Tab byte (`0x09`) through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Tab byte only. It does not verify terminal autocomplete behavior, tab expansion, Android keyboard or terminal emulator key mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+L control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x0c` (Ctrl+L) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_L_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x0c` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+L byte with ISIG disabled only. It does not verify terminal-screen clearing behavior, shell or application shortcut handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+U control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x15` (Ctrl+U) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_U_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x15` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+U byte with ISIG disabled only. It does not verify terminal line-editing behavior (such as clearing text before the cursor), shell or application shortcut handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+K control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x0b` (Ctrl+K) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_K_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x0b` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+K byte with ISIG disabled only. It does not verify terminal line-editing behavior (such as deleting text after the cursor), shell or application shortcut handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+W control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x17` (Ctrl+W) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_W_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x17` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+W byte with ISIG disabled only. It does not verify terminal line-editing behavior (such as deleting the preceding word), shell or application shortcut handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+E control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x05` (Ctrl+E) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_E_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x05` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+E byte with ISIG disabled only. It does not verify terminal line-editing behavior (such as moving the cursor to the end of the line), shell or application shortcut handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+B control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x02` (Ctrl+B) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_B_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x02` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+B byte with ISIG disabled only. It does not verify terminal line-editing behavior (such as moving the cursor backward), shell or application shortcut handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+F control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x06` (Ctrl+F) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_F_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x06` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+F byte with ISIG disabled only. It does not verify terminal line-editing behavior (such as moving the cursor forward), shell or application shortcut handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+N control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x0E` (Ctrl+N) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_N_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x0E` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+N byte with ISIG disabled only. It does not verify shell or application shortcut behavior (such as moving to the next history entry), Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+P control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x10` (Ctrl+P) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_P_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x10` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+P byte with ISIG disabled only. It does not verify shell or application shortcut behavior (such as moving to the previous history entry), Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+R control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x12` (Ctrl+R) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_R_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x12` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+R byte with ISIG disabled only. It does not verify reverse-history-search behavior, shell or application shortcut handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+T control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x14` (Ctrl+T) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_T_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x14` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+T byte with ISIG disabled only. It does not verify shell or application shortcut behavior (such as transpose-character behavior in a line editor), Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+Y control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x19` (Ctrl+Y) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_Y_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x19` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+Y byte with ISIG disabled only. It does not verify shell or application shortcut behavior (such as yanking text in a line editor), Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+V control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x16` (Ctrl+V) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_V_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x16` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+V byte with ISIG disabled only. It does not verify shell or application shortcut behavior (such as literal-next behavior in a line editor), Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+X control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x18` (Ctrl+X) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_X_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x18` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+X byte with ISIG disabled only. It does not verify shell or application shortcut behavior (such as cut operations in a line editor), Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### PTY Ctrl+G control byte (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. In the child, the test configured noncanonical input, disabled ECHO and ISIG, set `VMIN=1` and `VTIME=0`, and printed `CHILD_READY` after applying the terminal settings. The parent waited for readiness, then wrote byte `0x07` (Ctrl+G) to the PTY master. The child compared the received byte and emitted a success marker only when it matched.

Observed output:

```text
PTY_CTRL_G_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received byte `0x07` through the PTY and the test harness completed successfully.

**Limitations:** this verifies delivery of the Ctrl+G byte with ISIG disabled only. It does not verify shell or application shortcut behavior (such as bell or cancel actions), Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### Combined PTY control-byte batch (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child configured noncanonical input, disabled ECHO and ISIG, disabled input translations (`ICRNL`, `INLCR`, and `IGNCR`) as well as software flow control (`IXON`, `IXOFF`, and `IXANY`), set `VMIN=1` and `VTIME=0`, and signaled readiness. The parent then wrote a ten-byte sequence and the child checked each byte in order:

- Ctrl+H (`0x08`)
- Ctrl+J (`0x0a`)
- Ctrl+M (`0x0d`)
- Ctrl+O (`0x0f`)
- Ctrl+Q (`0x11`)
- Ctrl+S (`0x13`)
- Ctrl+\\ (`0x1c`)
- Ctrl+] (`0x1d`)
- Ctrl+^ (`0x1e`)
- Ctrl+_ (`0x1f`)

The first run failed. After disabling the terminal's input translations and software flow-control settings in addition to noncanonical mode and ISIG, the combined test passed.

Observed output:

```text
PTY_CTRL_BATCH_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received all ten tested control bytes in the expected order through the PTY, and the harness completed successfully. The initial failure and subsequent successful run show why PTY input transformations must be accounted for when testing carriage-return and other control bytes.

**Limitations:** this verifies byte delivery for this specific ten-byte batch and terminal configuration only. It does not verify Android keyboard mapping, shell or application shortcut semantics, every possible control byte, interactive terminal applications, or standalone APK operation without Termux.


### Combined PTY NUL, Tab/Ctrl+I, and DEL byte batch (2026-12-27)

A glibc-linked test harness used `forkpty()` to create a PTY. The child configured noncanonical input, disabled ECHO and ISIG, disabled input translations (`ICRNL`, `INLCR`, and `IGNCR`) and software flow control (`IXON`, `IXOFF`, and `IXANY`), set `VMIN=1` and `VTIME=0`, and signaled readiness. The parent then sent three bytes in sequence; the child checked each byte in order:

- NUL (`0x00`)
- Tab / Ctrl+I (`0x09`)
- DEL (`0x7f`)

Observed output:

```text
PTY_EXTRA_BATCH_TEST_PASSED
```

**Confirmed:** in this Termux app context, the child received all three tested bytes in the expected order through the PTY, and the harness completed successfully.

**Limitations:** this verifies byte delivery only. It does not establish the user-interface meaning of Tab/Ctrl+I or DEL/Backspace, shell or application key handling, Android keyboard mapping, interactive terminal applications, or standalone APK operation without Termux.


### Interactive shell line editing: Backspace (2026-12-27)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. The parent sent the command text `echo DIAG_OKX`, then sent the DEL/Backspace byte (`0x7f`) before sending Enter. A diagnostic run captured the PTY output and showed the line discipline/line editor emitted the erase sequence (`0x08 0x20 0x08`) after the trailing `X`, followed by execution of the corrected command.

Observed diagnostic text:

```text
:/data/data/com.termux/files/home $ echo DIAG_OK
DIAG_OK
:/data/data/com.termux/files/home $
```

The corrected automated harness then produced:

```text
PTY_LINE_EDIT_TEST_PASSED
```

**Confirmed:** in this Termux app context, the interactive `mksh` line editor processed the tested Backspace byte (`0x7f`) by removing the trailing `X` from the command line, and the corrected command executed with the expected output. This is a functional shell line-editing test, beyond merely verifying that the byte reaches a child process.

**Limitations:** this tests one Backspace encoding and one simple command at the end of the input line. It does not verify cursor movement within a line, deletion of multibyte characters, alternate Backspace encoding (`0x08`), Android keyboard mapping, other shells or terminal applications, or standalone APK operation without Termux.


### Interactive shell line editing: Backspace in the middle of a line (2026-12-27)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. The parent sent the command text `echo ABCXDEF`, then sent three Left Arrow escape sequences (`ESC [ D`) to move the cursor left three positions, followed by DEL/Backspace (`0x7f`) to delete the `X` immediately before the cursor. The parent then sent Enter and checked the command output.

Observed output:

```text
PTY_MIDLINE_EDIT_TEST_PASSED
```

**Confirmed:** in this Termux app context, the interactive `mksh` line editor handled three Left Arrow sequences and Backspace in the middle of the command line; the corrected command executed and produced `ABCDEF`. This extends the previous end-of-line Backspace test to cursor movement and deletion within a line.

**Limitations:** this tests one simple ASCII command, three Left Arrow sequences, and the DEL Backspace encoding. It does not verify Home/End editing, insertion at the cursor, multibyte text editing, alternate Backspace encoding (`0x08`), Android keyboard mapping, other shells or terminal applications, or standalone APK operation without Termux.


### Combined interactive shell line-editing test (2026-12-27)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. In one run, the harness tested four editing operations:

1. **Insertion:** typed `echo ABCDEF`, moved the cursor left three positions, inserted `X`, and executed the command.
2. **Delete:** typed `echo ABCDEF`, moved the cursor left three positions, sent Delete (`ESC [ 3 ~`), and executed the command.
3. **Home:** typed `HOME_OK`, moved to the beginning of the line, inserted `echo `, and executed the command.
4. **End:** typed `echo END_OK`, moved Home then End, appended a second command, and executed it.

Observed output:

```text
INSERT: PASS
DELETE: PASS
HOME:   PASS
END:    PASS
PTY_EDIT_BATCH_TEST_PASSED
```

**Confirmed:** all four interactive mksh line-editing checks passed in this Termux app context. The insertion test produced `ABCXDEF`; Delete removed the character at the cursor; Home moved to the start of the command line; and End moved to its end so additional text could be appended. This was one combined test program and one execution.

**Limitations:** this tests simple ASCII command lines and the specific key sequences used by this harness. It does not verify multibyte text editing, every terminal's alternate Home/End/Delete encodings, Android on-screen or hardware keyboard mapping, other shells or terminal applications, or standalone APK operation without Termux.


### Interactive mksh history navigation and reverse search (2026-12-28)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. The child disabled terminal ECHO. The test executed commands that append distinct lines (`ONE` and `TWO`) to a marker file, then exercised Ctrl+P, Ctrl+N, and Ctrl+R in a combined sequence. After the shell session ended, the parent opened the marker file and counted the actual lines written; terminal display text was not used as the success criterion.

Observed output:

```text
ONE marker count: 2 (expected 2)
TWO marker count: 3 (expected 3)
PTY_HISTORY_VERIFIED_TEST_PASSED
```

**Confirmed:** the combined interactive history-navigation/search sequence caused the expected commands to execute and write the expected marker counts in this Termux app context. The test provides evidence of real command execution rather than merely detecting command text in PTY output.

**Limitations:** Ctrl+P, Ctrl+N, and Ctrl+R were exercised in one combined sequence, not as isolated independent tests. The marker counts validate the overall sequence but do not independently attribute each repeated execution to a particular key. This does not verify persistent history across separate shell sessions, history-file configuration, alternate shells, Android keyboard mapping, or standalone APK operation without Termux.


### Interactive mksh Ctrl+L, Ctrl+C, and Ctrl+D checks (2026-12-28)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. The child disabled terminal ECHO. In one run, the parent sent Ctrl+L followed by a command that printed a marker, started a foreground `sleep 30` and sent Ctrl+C, then sent Ctrl+D on an empty command line. The revised harness continuously captured PTY output while checking the command markers and child-process termination.

Observed output:

```text
Ctrl+L command execution: PASS
Ctrl+L emitted ANSI escape: NO
Ctrl+C prompt recovery: PASS
Ctrl+D shell termination: PASS
PTY_CTRL_DLC_TEST_PASSED
```

**Confirmed:** in this Termux app context, the shell remained usable after the Ctrl+L byte and executed the following command; Ctrl+C interrupted the foreground `sleep 30` and the shell executed a subsequent command; Ctrl+D on an empty input line caused the interactive shell process to terminate.

**Not confirmed:** the harness did not observe an ANSI escape sequence after Ctrl+L, so it does not establish that the terminal display was visually cleared. The test also does not establish Android keyboard mapping, behavior in other shells or terminal emulators, or standalone APK operation without Termux.

### Verified PTY foreground/background job-control process states (2026-12-28)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. It explicitly enabled monitor mode, then tested a foreground `sleep 120` process through Ctrl+Z, `bg`, `fg`, and Ctrl+C. The harness waited for fresh PTY output at each stage and inspected the process state using `ps`; it also used `kill -0` to check whether the foreground process remained after interruption.

Observed output:

```text
Ctrl+Z process state: PASS
bg process state: PASS
fg and Ctrl+C prompt recovery: PASS
Foreground process termination: PASS
PTY_JOB_CONTROL_VERIFY_PASSED
```

**Confirmed:** in this Termux app context, the tested foreground process entered a stopped state after Ctrl+Z; resumed to a running/sleeping state after `bg`; returned to the foreground with `fg`; and was interrupted by Ctrl+C, after which the shell prompt returned and the process no longer existed according to `kill -0`.

**Limitations:** this verifies one foreground sleep process and one job through this automated mksh/PTY harness. It does not establish job-control behavior for every shell, interactive application, process tree, or terminal emulator, nor standalone APK operation without Termux.

### PTY concurrent foreground/background job isolation (2026-12-28)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively and explicitly enabled monitor mode. It started one background `sleep 120` job, then started a second foreground `sleep 120` job and stopped the foreground job with Ctrl+Z. The harness inspected both process states, resumed the second job with `bg`, brought it back with `fg`, interrupted it with Ctrl+C, checked that the first background job remained alive, and then terminated and waited for that first job.

Observed output:

```text
Two independent job states: PASS
Second job bg resume: PASS
Second job fg and Ctrl+C: PASS
First background job survived: PASS
Job cleanup: PASS
PTY_MULTI_JOB_VERIFY_PASSED
```

**Confirmed:** in this Termux app context, the two tested jobs had independent process states; the first background job continued running while the second foreground job was stopped and resumed; Ctrl+C interrupted the second job after it was brought to the foreground; and the first job remained alive until explicit cleanup.

**Limitations:** this verifies two `sleep` jobs in one mksh session using this specific PTY harness. It does not establish behavior for arbitrary process trees, pipelines, shell implementations, terminal emulators, or standalone APK operation without Termux.


### PTY pipeline and input/output redirection batch (2026-12-28)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. The shell ran a combined batch covering a three-command pipeline (`tr | grep | wc`) with file input and redirected output, append redirection (`>>`), standard-error redirection (`2>`), and combined standard-output/standard-error redirection (`2>&1`). The harness checked resulting file contents and emitted a distinct marker for each successful check.

Observed output:

```text
PIPELINE_STDIN_STDOUT_PASS: PASS
APPEND_REDIRECT_PASS: PASS
STDERR_REDIRECT_PASS: PASS
COMBINED_REDIRECT_PASS: PASS
PTY_IO_BATCH_TEST_PASSED
```

**Confirmed:** all four checks passed in this Termux app context: the tested pipeline and input/output redirections worked; append redirection added data to the input file; standard error was captured in a separate file; and both standard output and standard error were captured in the combined output file.

**Limitations:** this verifies only the specific commands, files, and redirection forms exercised by this harness. It does not establish correctness for arbitrary pipeline lengths, large data streams, concurrent pipelines, here-documents, descriptor permutations, error propagation in all cases, other shells, or standalone APK operation without Termux.


### PTY shell exit-status and wait-status batch (2026-12-28)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. The child disabled terminal ECHO before executing the shell, so the parent could not mistake echoed command text for output markers. The shell ran a combined batch checking the status of `true` and `false`, the status of pipelines where the final command succeeds or fails, the exit status returned by a child `sh -c 'exit 7'`, the status returned by `wait` for a background child that exits with status 9, and whether the shell continued after running `false`.

Observed output:

```text
BASIC_EXIT_STATUS_PASS: PASS
PIPELINE_LAST_STATUS_PASS: PASS
PIPELINE_FAILURE_STATUS_PASS: PASS
CHILD_EXIT_STATUS_PASS: PASS
WAIT_EXIT_STATUS_PASS: PASS
SHELL_CONTINUES: PASS
PTY_EXIT_STATUS_BATCH_PASSED
```

**Confirmed:** all six checks passed in this Termux app context with terminal ECHO disabled. The tested shell reported the expected basic command statuses, used the final pipeline command's status for the tested pipelines, preserved the tested child exit status, returned the background child's status through `wait`, and continued executing commands after `false`.

**Limitations:** this verifies only the commands and status cases exercised by this mksh/PTY harness. It does not establish all shell exit-status rules, `pipefail` behavior, signal-derived statuses, nested pipelines, complex asynchronous job trees, other shells, or standalone APK operation without Termux.


### PTY mksh pipeline `pipefail` behavior (2026-12-28)

A glibc-linked test harness used `forkpty()` to launch Android's `/system/bin/sh` (mksh) interactively. The child disabled terminal ECHO before executing the shell. The test enabled `pipefail`, checked that the option appeared in the shell's option listing, and ran three pipelines: `false | true`, `true | false`, and `true | true`. It checked each resulting status and emitted a distinct marker.

Observed output:

```text
PIPEFAIL_OPTION_ENABLED: PASS
PIPEFAIL_FIRST_COMMAND_PASS: PASS
PIPEFAIL_LAST_COMMAND_PASS: PASS
PIPEFAIL_SUCCESS_PASS: PASS
PTY_PIPEFAIL_TEST_PASSED
```

**Confirmed:** all four checks passed in this Termux app context. The tested mksh session reported `pipefail` enabled; both pipelines containing a failing command returned nonzero status, including `false | true`; and the all-successful pipeline returned zero.

**Limitations:** this verifies only the three pipeline cases exercised by this mksh/PTY harness. It does not establish behavior for arbitrary pipeline lengths, complex asynchronous pipelines, signal termination, every shell version, or standalone APK operation without Termux.


## PTY shell subshell, command substitution, and environment batch (2026-12-28)

A combined test launched the Android `/system/bin/sh -i` (mksh) through a glibc-linked `forkpty()` harness. The harness disabled terminal echo and checked four behaviors:

- A variable assignment inside a subshell did not change the parent shell's variable.
- Command substitution captured the output of `printf` into a shell variable.
- An exported variable was visible to a child `sh -c` process.
- A non-exported shell variable was absent from a child `sh -c` process.

Observed output:

```text
SUBSHELL_ISOLATION: PASS
COMMAND_SUBSTITUTION: PASS
ENV_EXPORT: PASS
ENV_ISOLATION: PASS
PTY_SHELL_ENV_BATCH_PASSED
```

This confirms only the tested behaviors in this mksh/PTY harness. It does not establish compatibility with every shell, every environment-variable edge case, or a standalone Android application.


## glibc process signal batch (2026-12-28)

A native glibc-linked AArch64 test program ran on the Android host and checked four process-signal behaviors:

- A child process terminated by `SIGTERM`; the parent verified termination using `waitpid()` and `WTERMSIG()`.
- A child process terminated by `SIGKILL`; the parent verified termination using `waitpid()` and `WTERMSIG()`.
- The parent received a `SIGCHLD` notification after a child exited.
- The parent collected the child's normal exit status (`23`) using `waitpid()`.

Observed output:

```text
SIGTERM_HANDLING: PASS
SIGKILL_HANDLING: PASS
SIGCHLD_NOTIFICATION: PASS
SIGCHLD_WAIT_STATUS: PASS
PTY_SIGNAL_BATCH_PASSED
```

This confirms the tested signal delivery, notification, and wait-status behaviors for these small processes. It does not establish every signal interaction, race condition, or behavior of a full terminal application or standalone Android app.


## Unix IPC and SCM_RIGHTS diagnostic (2026-12-28)

The initial combined IPC test passed bidirectional `socketpair()` communication and pathname-based Unix domain socket communication, but its `SCM_RIGHTS` subtest failed. Inspection found a test-harness bug: the parent closed the pipe read descriptor before attempting to pass it to the child.

A corrected standalone diagnostic retained the read descriptor until after `sendmsg()`. The child received it using `recvmsg()` and successfully read the payload written to the pipe.

Observed output:

```text
SENDMSG: PASS
PIPE_WRITE: PASS
CHILD_RECEIVE_AND_READ: PASS
CHILD_EXIT_CODE: 0
SCM_RIGHTS_DIAGNOSTIC_PASSED
```

This confirms the tested `SCM_RIGHTS` descriptor transfer over an `AF_UNIX` socket on this Android host. The original combined test's `SCM_RIGHTS` failure was a test-program defect, not evidence of missing kernel support. These results do not establish every Unix IPC mode or behavior in a standalone Android application.


## I/O event notification batch (2026-12-28)

A glibc-linked AArch64 test program exercised three I/O readiness interfaces using pipes:

- `select()` detected a readable pipe descriptor and the test read the expected byte.
- `poll()` detected `POLLIN` and the test read the expected byte.
- `epoll_create1()`, `epoll_ctl()`, and `epoll_wait()` detected `EPOLLIN` and the test read the expected byte.

Observed output:

```text
SELECT_EVENT: PASS
POLL_EVENT: PASS
EPOLL_EVENT: PASS
PTY_EVENT_BATCH_PASSED
```

This confirms these basic readiness-notification paths for pipe descriptors in the test environment. It does not establish scalability, edge-triggered behavior, high descriptor counts, socket/PTY-specific event behavior, or a complete terminal application's event loop.


## glibc memory mapping and protection batch (2026-12-28)

A glibc-linked AArch64 test program checked basic anonymous memory mapping operations:

- `mmap()` allocated a two-page private anonymous mapping with read/write permissions.
- The program wrote a string to the mapping and read it back successfully.
- `mprotect()` changed the mapping to read-only; the test verified the data remained readable.
- `munmap()` successfully released the mapping.

Observed output:

```text
MMAP_ALLOCATION: PASS
MMAP_WRITE_READ: PASS
MPROTECT_READ_ONLY: PASS
MUNMAP_RELEASE: PASS
MEMORY_BATCH_PASSED
```

This confirms only the tested basic mapping, read/write, read-only protection, and unmapping operations. It does not test guard pages, protection-fault handling, shared mappings, file-backed mappings, memory pressure, or large allocations.


## File-backed mmap, msync, and process-shared mapping batch (2026-12-28)

A glibc-linked AArch64 test program created a temporary file in Termux's private home directory, resized it, and mapped it with `MAP_SHARED`. It then:

- Wrote data through the mapping.
- Called `msync(..., MS_SYNC)`.
- Read the file contents back with `pread()` and verified the written string.
- Forked a child process; the parent wrote a second marker into the shared mapping and the child verified that marker.

Observed output:

```text
FILE_BACKED_MMAP: PASS
MAPPED_WRITE: PASS
MSYNC_TO_FILE: PASS
FILE_CONTENT_VERIFY: PASS
PROCESS_SHARED_MAPPING: PASS
SHARED_MEMORY_BATCH_PASSED
```

This confirms the tested file-backed shared mapping, synchronous writeback, file-content verification, and visibility of a shared mapping between the parent and child processes. It does not establish behavior across unrelated processes, all storage types, crash consistency, or large mappings.


## inotify filesystem event batch (2026-12-28)

A glibc-linked AArch64 test program created a temporary directory in Termux's private home directory and registered an inotify watch for file creation, modification, move-from, move-to, and deletion events. It then created and wrote a file, appended more data, renamed the file, and deleted it. The harness read the queued inotify events and checked the relevant event masks and filenames.

Observed output:

```text
INOTIFY_CREATE: PASS
INOTIFY_MODIFY: PASS
INOTIFY_MOVE_FROM: PASS
INOTIFY_MOVE_TO: PASS
INOTIFY_DELETE: PASS
INOTIFY_BATCH_PASSED
```

**Confirmed:** all five tested event categories were detected in this Termux app context: creation, modification, move-from, move-to, and deletion. This demonstrates basic inotify monitoring for the tested directory and operations.

**Limitations:** this does not establish recursive directory watching, event-queue overflow handling, event ordering guarantees beyond this test, monitoring across mount points, behavior under heavy concurrent filesystem activity, or standalone APK operation without Termux.


## File locking batch: flock and fcntl (2026-12-28)

A glibc-linked AArch64 test program created a temporary file in Termux's private home directory and used two processes to test lock contention and release.

The test covered:

- `flock(LOCK_EX | LOCK_NB)`: the child opened the same file independently and verified that a conflicting exclusive lock was rejected while the parent held its lock.
- `flock(LOCK_UN)`: after the parent released its lock, the child successfully acquired the exclusive lock.
- `fcntl(F_SETLK)` write lock: the child verified that a conflicting record lock was rejected while the parent held the lock.
- `fcntl(F_UNLCK)`: after the parent released the record lock, the child successfully acquired it.

Observed output:

```text
FLOCK_CONTENTION: PASS
FLOCK_RELEASE: PASS
FCNTL_CONTENTION: PASS
FCNTL_RELEASE: PASS
FILE_LOCK_BATCH_PASSED
```

**Confirmed:** all four tested lock-contention and lock-release checks passed between the parent and child processes in this Termux app context.

**Limitations:** this tests only one local temporary file, two processes, exclusive nonblocking locks, and the specific `flock`/`fcntl` operations above. It does not establish shared-lock behavior, blocking lock waits, lock inheritance edge cases, network filesystems, cross-app access, or standalone APK operation without Termux.


## Unix domain socket asynchronous request/reply batch (2026-12-28)

A glibc-linked AArch64 test program created a local `AF_UNIX` stream socket in Termux's private home directory. A child process connected as a client; the parent used `poll()` to detect the incoming connection and request data, then replied. The client used `poll()` to wait for the reply.

Observed output:

```text
UNIX_SOCKET_CONNECTION: PASS
POLL_REQUEST_READINESS: PASS
POLL_REPLY_READINESS: PASS
ASYNC_SOCKET_BATCH_PASSED
```

**Confirmed:** the tested local Unix-domain stream-socket connection, request/reply exchange, and `poll()` readiness checks succeeded between parent and child processes in this Termux app context. The listening socket and accepted peer were configured nonblocking.

**Limitations:** this is one local stream-socket exchange between two processes. It does not establish behavior for datagram or abstract-namespace sockets, many simultaneous clients, partial reads/writes, disconnect/error recovery, high load, or standalone APK operation without Termux.


## Unix domain datagram socket batch (2026-12-28)

A glibc-linked AArch64 test program created a local `AF_UNIX` datagram socket bound to a pathname in Termux's private home directory. A child process created and bound its own client socket, sent a request to the server using `sendto()`, and waited for a reply using `recvfrom()`. The parent received the request with `recvfrom()`, verified its contents, and sent a reply to the sender address with `sendto()`.

Observed output:

```text
DGRAM_REQUEST_RECEIVED: PASS
DGRAM_REPLY_DELIVERED: PASS
DGRAM_CLIENT_VERIFICATION: PASS
UNIX_DGRAM_BATCH_PASSED
```

**Confirmed:** the tested local Unix-domain datagram request/reply exchange succeeded between parent and child processes in this Termux app context. The server received the expected request, sent the reply to the client's bound pathname, and the client verified the reply contents.

**Limitations:** this tests one local datagram exchange between two processes using pathname-based sockets. It does not establish abstract-namespace sockets, multiple clients, packet loss/retry behavior, queue limits, nonblocking datagram operation, credential passing, or standalone APK operation without Termux.


## Abstract Unix domain stream socket batch (2026-12-28)

A glibc-linked AArch64 test program created an `AF_UNIX` stream server using an abstract-namespace address (the first byte of `sun_path` was NUL). A child process connected to the same abstract address, sent a request, and waited for the reply using `poll()`. The parent accepted the connection, verified the request, and returned a reply. No pathname socket file was used.

Observed output:

```text
ABSTRACT_SOCKET_CONNECTION: PASS
ABSTRACT_REQUEST: PASS
ABSTRACT_REPLY: PASS
ABSTRACT_SOCKET_BATCH_PASSED
```

**Confirmed:** the tested abstract-namespace Unix-domain stream socket connection and two-way request/reply exchange succeeded between parent and child processes in this Termux app context. The test used the Linux abstract address form and did not create a socket pathname in the filesystem.

**Limitations:** this verifies one local stream-socket exchange between two processes. It does not establish abstract datagram sockets, multiple simultaneous clients, credential passing, partial I/O handling, disconnect/error recovery, or standalone APK operation without Termux.


## Unix socket peer credentials batch (SO_PEERCRED) (2026-12-28)

A glibc-linked AArch64 test program created an abstract-namespace `AF_UNIX` stream socket. A child process connected and sent a short message. The server queried `SO_PEERCRED` with `getsockopt()` and compared the returned peer PID, UID, and GID with the child PID and the parent process's UID/GID.

Observed output:

```text
SO_PEERCRED_READ: PASS
CLIENT_PID_MATCH: PASS
CLIENT_UID_MATCH: PASS
CLIENT_GID_MATCH: PASS
CLIENT_MESSAGE: PASS
PEERCRED_BATCH_PASSED
```

**Confirmed:** `SO_PEERCRED` returned credentials matching the tested client process PID and the shared UID/GID in this parent-child test. The client message was also received successfully.

**Limitations:** this is one local socket connection between processes running under the same app UID/GID. It does not test different users or groups, credential changes, credential passing with `SCM_CREDENTIALS`, multiple clients, or standalone APK operation without Termux.


## SCM_CREDENTIALS Unix socket batch (2026-12-28)

A combined test using an AF_UNIX SOCK_DGRAM socketpair verified explicit credential transfer with sendmsg() and recvmsg() ancillary data:

```text
SCM_CREDENTIALS_RECEIVED: PASS
SENDER_PID_MATCH: PASS
SENDER_UID_MATCH: PASS
SENDER_GID_MATCH: PASS
MESSAGE_VERIFICATION: PASS
SCM_CREDENTIALS_BATCH_PASSED
```

The receiver enabled SO_PASSCRED and verified the received PID, UID, and GID against the forked client process and the current app UID/GID. This confirms the tested credential-transfer path in this Termux app context. It does not establish behavior for other socket types, namespaces, privilege boundaries, multiple clients, or a standalone Android application.


## Automatic SO_PASSCRED Unix socket batch (2026-12-28)

A combined AF_UNIX SOCK_DGRAM socketpair test enabled SO_PASSCRED on the receiver. The client sent an ordinary message with send(), without attaching SCM_CREDENTIALS itself. recvmsg() on the receiver obtained the automatically supplied credentials.

```text
AUTO_CREDENTIALS_RECEIVED: PASS
MESSAGE_VERIFICATION: PASS
CLIENT_PID_MATCH: PASS
CLIENT_UID_MATCH: PASS
CLIENT_GID_MATCH: PASS
PASSCRED_AUTO_BATCH_PASSED
```

The received PID matched the forked client process, and UID/GID matched the current app process credentials. This confirms automatic credential delivery for this tested socketpair path in the Termux app context. It does not establish behavior for other socket types, namespaces, privilege boundaries, multiple clients, or a standalone Android application.


## Unix socket credential isolation with two clients (2026-12-28)

A combined AF_UNIX SOCK_DGRAM test used one server with SO_PASSCRED enabled and two forked client processes. Each client sent a distinct message. The server received both messages and matched each SCM_CREDENTIALS PID to the expected child process, while checking UID and GID.

```text
TWO_CLIENT_MESSAGES: PASS
CLIENT_ONE_IDENTITY: PASS
CLIENT_TWO_IDENTITY: PASS
UID_VERIFICATION: PASS
GID_VERIFICATION: PASS
CREDENTIAL_ISOLATION_PASSED
```

This confirms that the tested server distinguished two local client processes by PID even though both shared the same app UID and GID. It does not establish behavior for many clients, different UIDs/GIDs, concurrent load, other socket types, or a standalone Android application.


## Unix socket filesystem permissions batch (2026-12-28)

A local AF_UNIX SOCK_STREAM pathname socket test checked its owner and mode, connected from a child process with the same app UID, changed the mode, and checked the updated mode.

```text
SOCKET_OWNER_CHECK: PASS
SOCKET_MODE_0600: PASS
OWNER_CONNECTION: PASS
CHMOD_0666: PASS
SOCKET_PERMISSION_BATCH_PASSED
```

The socket owner matched the current process UID, mode 0600 was observed, a same-UID child connected successfully, and chmod to 0666 was reflected by stat(). The test does not demonstrate denial for a different UID, group-based access behavior, directory traversal restrictions, or access-control behavior in a standalone Android application. The test socket path was unlinked at completion.


## Unix socket permission denial and recovery batch (2026-12-28)

A local AF_UNIX SOCK_STREAM pathname socket test changed the socket mode to 0000, attempted a connection from a forked process with the same app UID, restored mode 0600, retried the connection, and checked that the listening server remained operational.

```text
PERMISSION_0000_SET: PASS
CONNECTION_DENIED_EACCES: PASS
PERMISSION_0600_RESTORE: PASS
CONNECTION_ALLOWED_AFTER_RESTORE: PASS
SERVER_REMAINS_OPERATIONAL: PASS
SOCKET_DENIAL_BATCH_PASSED
```

In this tested app context, the same-UID client received EACCES while the socket mode was 0000, then connected successfully after mode 0600 was restored. The server accepted the subsequent connection. This does not establish behavior for different UIDs, group permissions, directory access controls, SELinux policy variations, or a standalone Android application.


## Unix socket stale-path cleanup and recovery batch (2026-12-28)

A glibc-linked AArch64 test program created a pathname-based AF_UNIX SOCK_STREAM server in Termux's private home directory. The server ran in a child process, which was then terminated with SIGKILL. The parent checked that the socket filesystem entry remained, attempted a connection to the stale socket, removed the stale path, rebound a new server to the same pathname, and verified a new client connection.

Observed output:

```text
STALE_SOCKET_REMAINS: PASS
STALE_CONNECTION_ECONNREFUSED: PASS
STALE_SOCKET_CLEANUP: PASS
SERVER_REBIND: PASS
NEW_SERVER_CONNECTION: PASS
SOCKET_CLEANUP_BATCH_PASSED
```

**Confirmed:** all five checks passed in this Termux app context. The pathname remained after the server process was killed; connecting to it returned ECONNREFUSED; unlinking the stale pathname succeeded; a new server successfully bound the same pathname; and a client connected to the new server.

**Limitations:** this verifies one local pathname-based stream socket and one abrupt server termination scenario. It does not establish race-free cleanup with multiple application instances, protection against deleting another live instance's socket, recovery after every crash mode, abstract-namespace socket cleanup, or standalone APK operation without Termux. A production application should validate socket ownership/process identity before removing a pathname that may belong to another live instance.


## Unix domain stream socket concurrent clients batch (2026-12-28)

A glibc-linked AArch64 test program created a pathname-based AF_UNIX SOCK_STREAM server in Termux's private home directory and started five forked client processes. A start pipe released the clients together. Each client connected to the server, sent a distinct fixed-size message, received its corresponding acknowledgement, and exited with a status indicating whether the reply matched. The server accepted five connections, verified the client identifiers, and sent acknowledgements.

Observed output:

```text
FIVE_CLIENTS_STARTED: PASS
FIVE_CONNECTIONS_ACCEPTED: PASS
FIVE_MESSAGES_VERIFIED: PASS
FIVE_REPLIES_SENT: PASS
FIVE_CLIENTS_COMPLETED: PASS
SOCKET_CONCURRENT_BATCH_PASSED
```

**Confirmed:** all five checks passed in this Termux app context. Five child clients were started, five connections were accepted, all five distinct messages were verified, five replies were sent, and all five clients exited successfully after validating their acknowledgements.

**Limitations:** this verifies one batch of five local clients using a pathname-based stream socket and small fixed-size messages. It does not establish maximum client capacity, sustained/high-load behavior, fairness, partial-I/O behavior under stress, timeout/retry policy, disconnect handling, many simultaneous application instances, or standalone APK operation without Termux.


## Unix domain stream socket 10-client batch (2026-12-28)

A glibc-linked AArch64 test program created a pathname-based AF_UNIX SOCK_STREAM server in Termux's private home directory and forked ten client processes. A pipe released the clients together. Each client connected, sent a distinct fixed-size message containing its client ID, received an acknowledgement containing the same ID, and exited successfully only if the acknowledgement matched. The server accepted ten connections, verified unique client IDs, and sent the corresponding acknowledgements.

Observed output:

```text
TEN_CLIENTS_STARTED: PASS
TEN_CONNECTIONS_ACCEPTED: PASS
TEN_MESSAGES_VERIFIED: PASS
TEN_REPLIES_SENT: PASS
TEN_CLIENTS_COMPLETED: PASS
SOCKET_10CLIENTS_BATCH_PASSED
```

**Confirmed:** all five checks passed in this Termux app context. Ten child clients started, ten connections were accepted, ten distinct client messages were verified, ten acknowledgements were sent, and all ten clients exited successfully after validating their replies.

**Limitations:** this verifies one batch of ten local clients using a pathname-based stream socket and small fixed-size messages. The server accepts the connections and then processes each request/reply sequentially; this is not a test of parallel request processing. It does not establish maximum client capacity, sustained/high-load behavior, fairness, partial-I/O behavior under stress, timeout/retry policy, disconnect handling, many simultaneous application instances, or standalone APK operation.


## Unix domain stream socket 20-client batch (2026-12-28)

A glibc-linked AArch64 test program created a pathname-based AF_UNIX SOCK_STREAM server in Termux's private home directory and forked twenty client processes. A pipe released the clients together. Each client connected, sent a distinct fixed-size message containing its client ID, received an acknowledgement containing the same ID, and exited successfully only if the acknowledgement matched. The server accepted twenty connections, verified unique client IDs, and sent the corresponding acknowledgements.

Observed output:

```text
TWENTY_CLIENTS_STARTED: PASS
TWENTY_CONNECTIONS_ACCEPTED: PASS
TWENTY_MESSAGES_VERIFIED: PASS
TWENTY_REPLIES_SENT: PASS
TWENTY_CLIENTS_COMPLETED: PASS
SOCKET_20CLIENTS_BATCH_PASSED
```

**Confirmed:** all five checks passed in this Termux app context. Twenty child clients started, twenty connections were accepted, twenty distinct client messages were verified, twenty acknowledgements were sent, and all twenty clients exited successfully after validating their replies.

**Limitations:** this verifies one batch of twenty local clients using a pathname-based stream socket and small fixed-size messages. The server accepts the connections and then processes each request/reply sequentially; this is not a test of parallel request processing. It does not establish maximum client capacity, sustained/high-load behavior, fairness, partial-I/O behavior under stress, timeout/retry policy, disconnect handling, many simultaneous application instances, or standalone APK operation.

## Unix domain stream socket: 50 concurrent client connections (2026-12-28)

A standalone glibc test program created 50 client processes and released them to connect to one local pathname-based AF_UNIX SOCK_STREAM server. The server accepted the 50 connections, then read and verified each client's unique ID and sent a matching acknowledgement. Each client verified its own acknowledgement and exited successfully.

Observed output:

```text
FIFTY_CLIENTS_STARTED: PASS
FIFTY_CONNECTIONS_ACCEPTED: PASS
FIFTY_MESSAGES_VERIFIED: PASS
FIFTY_REPLIES_SENT: PASS
FIFTY_CLIENTS_COMPLETED: PASS
SOCKET_50CLIENTS_BATCH_PASSED
```

This confirms the tested 50 client processes could establish connections and complete an ID-matched request/reply exchange in the Termux app context using the extracted glibc runtime. The server accepted the connections and processed each request/reply sequentially; this is not evidence of parallel request processing, maximum capacity, sustained load, or standalone APK behavior. The result is limited to this harness, local pathname socket, and tested environment.

## Unix domain stream socket: 100 concurrent client connections (2026-12-28)

A standalone glibc test program started 100 client processes and released them to connect to one local pathname-based AF_UNIX SOCK_STREAM server. The server accepted all 100 connections, read and verified each client's unique ID, and sent a matching acknowledgement. Each client verified its acknowledgement and exited successfully.

Observed output:

```text
ONE_HUNDRED_CLIENTS_STARTED: PASS
ONE_HUNDRED_CONNECTIONS_ACCEPTED: PASS
ONE_HUNDRED_MESSAGES_VERIFIED: PASS
ONE_HUNDRED_REPLIES_SENT: PASS
ONE_HUNDRED_CLIENTS_COMPLETED: PASS
SOCKET_100CLIENTS_BATCH_PASSED
```

This confirms the tested 100 client processes could establish local socket connections and complete an ID-matched request/reply exchange in the Termux app context using the extracted glibc runtime. The server accepted the connections and processed request/reply exchanges sequentially; this does not demonstrate parallel request processing, maximum capacity, sustained load, or standalone APK behavior. The result is limited to this test harness and environment.

## Unix domain stream socket: 200 concurrent client connections (2026-12-28)

A standalone glibc test program started 200 client processes and released them to connect to one local pathname-based AF_UNIX SOCK_STREAM server. The server accepted all 200 connections, read and verified each client's unique ID, and sent a matching acknowledgement. Each client verified its acknowledgement and exited successfully.

Observed output:

```text
TWO_HUNDRED_CLIENTS_STARTED: PASS
TWO_HUNDRED_CONNECTIONS_ACCEPTED: PASS
TWO_HUNDRED_MESSAGES_VERIFIED: PASS
TWO_HUNDRED_REPLIES_SENT: PASS
TWO_HUNDRED_CLIENTS_COMPLETED: PASS
SOCKET_200CLIENTS_BATCH_PASSED
```

This confirms the tested 200 client processes could establish local socket connections and complete an ID-matched request/reply exchange in the Termux app context using the extracted glibc runtime. The server accepted the connections and processed request/reply exchanges sequentially; this does not demonstrate parallel request processing, maximum capacity, sustained load, or standalone APK behavior. The result is limited to this test harness and environment.

## Unix domain stream socket: 300 concurrent client connections (2026-12-28)

A glibc-linked AArch64 test program forked 300 client processes and released them through a start pipe to connect to one local pathname-based AF_UNIX SOCK_STREAM server. The server accepted the connections, read and verified each client's unique ID, and sent a matching acknowledgement. Each client checked its acknowledgement and exited with a success status only when the reply matched.

Observed output:

```text
THREE_HUNDRED_CLIENTS_STARTED: PASS
THREE_HUNDRED_CONNECTIONS_ACCEPTED: PASS
THREE_HUNDRED_MESSAGES_VERIFIED: PASS
THREE_HUNDRED_REPLIES_SENT: PASS
THREE_HUNDRED_CLIENTS_COMPLETED: PASS
SOCKET_300CLIENTS_BATCH_PASSED
```

**Confirmed:** all five checks passed in this Termux app context using the manually extracted glibc runtime. All 300 child clients were started, all 300 connections were accepted, all 300 distinct messages were verified, 300 replies were sent, and all 300 clients completed successfully.

**Limitations:** the server accepts the connections and then processes request/reply exchanges sequentially; this does not demonstrate parallel request processing, maximum client capacity, sustained load, throughput, or standalone APK behavior. This result applies to the specific test harness, local pathname-based socket, and tested environment only.


## Unix domain stream socket: 500 concurrent client connections (2026-12-28)

A glibc-linked AArch64 test program forked 500 client processes and released them through a start pipe to connect to one local pathname-based AF_UNIX SOCK_STREAM server. The server accepted all client connections, read and verified each client's unique ID, and sent a matching acknowledgement. Each client verified its acknowledgement and exited with a success status only when the reply matched. The harness used a 30-second timeout for its poll-based waits and attempted child-process cleanup if a check failed.

Observed output:

```text
FIVE_HUNDRED_CLIENTS_STARTED: PASS
FIVE_HUNDRED_CONNECTIONS_ACCEPTED: PASS
FIVE_HUNDRED_MESSAGES_VERIFIED: PASS
FIVE_HUNDRED_REPLIES_SENT: PASS
FIVE_HUNDRED_CLIENTS_COMPLETED: PASS
SOCKET_500CLIENTS_BATCH_PASSED
```

**Confirmed:** all five checks passed in this Termux app context using the manually extracted glibc runtime. All 500 child clients were started, all 500 connections were accepted, all 500 distinct messages were verified, 500 replies were sent, and all 500 clients completed successfully.

**Limitations:** the server accepts the connections and then processes request/reply exchanges sequentially; this does not demonstrate parallel request processing, maximum client capacity, sustained load, throughput, or standalone APK behavior. The timeout applies to the harness's poll-based waits; it is not a general guarantee that every possible blocking operation or failure path is bounded. This result applies to this specific harness, local pathname-based socket, and tested Termux environment only.


## Unix domain stream socket: 1,000 concurrent client connections (2026-12-28)

A glibc-linked AArch64 test program forked 1,000 client processes and released them through a start pipe to connect to one local pathname-based AF_UNIX SOCK_STREAM server. The server accepted all client connections, read and verified each client's unique ID, and sent a matching acknowledgement. Each client verified its acknowledgement and exited with a success status only when the reply matched. The harness used 30-second timeouts for poll-based waits and attempted child-process cleanup if a check failed.

Observed output:

```text
ONE_THOUSAND_CLIENTS_STARTED: PASS
ONE_THOUSAND_CONNECTIONS_ACCEPTED: PASS
ONE_THOUSAND_MESSAGES_VERIFIED: PASS
ONE_THOUSAND_REPLIES_SENT: PASS
ONE_THOUSAND_CLIENTS_COMPLETED: PASS
SOCKET_1000CLIENTS_BATCH_PASSED
```

**Confirmed:** all five checks passed in this Termux app context using the manually extracted glibc runtime. All 1,000 child clients were started, all 1,000 connections were accepted, all 1,000 distinct messages were verified, 1,000 replies were sent, and all 1,000 clients completed successfully.

**Limitations:** the server accepts the connections and then processes request/reply exchanges sequentially; this does not demonstrate parallel request processing, maximum client capacity, sustained load, throughput, or standalone APK behavior. The timeout applies to poll-based waits; it is not a general guarantee that every blocking operation or failure path is bounded. This result applies to this specific harness, local pathname-based socket, and tested Termux environment only.


## Kernel API batch: memfd_create, eventfd, signalfd, and timerfd (2026-12-28)

A glibc-linked AArch64 test program was compiled against the manually extracted glibc 2.44 runtime and executed from the ordinary Termux shell on the Android host (not inside Arch/proot). The combined test exercised four kernel interfaces:

- `memfd_create()`: create an anonymous file descriptor, write a marker, and read it back with `pread()`.
- `eventfd()`: create a nonblocking event counter, write a 64-bit value, and read the same value back.
- `signalfd()`: block `SIGUSR1`, create a signal file descriptor, send the signal to the current process, detect readiness with `poll()`, and read the signal information.
- `timerfd_create()` / `timerfd_settime()`: create a monotonic timer, arm a one-shot expiration, detect readiness with `poll()`, and read the expiration count.

Observed output:

```text
MEMFD_CREATE: PASS
MEMFD_WRITE: PASS
MEMFD_READ: PASS
EVENTFD_CREATE: PASS
EVENTFD_WRITE: PASS
EVENTFD_READ: PASS
SIGNAL_BLOCK: PASS
SIGNALFD_CREATE: PASS
SIGNALFD_SEND: PASS
SIGNALFD_READY: PASS
SIGNALFD_RECEIVE: PASS
TIMERFD_CREATE: PASS
TIMERFD_SET: PASS
TIMERFD_READY: PASS
TIMERFD_READ: PASS
KERNEL_API_BATCH_PASSED
```

**Confirmed:** all 15 reported checks passed in this test run. These specific APIs and operations worked for the test process under the Termux Android application UID using the manually extracted glibc runtime.

**Limitations:** this is a focused proof-of-concept batch, not a complete syscall compatibility audit. It does not establish behavior under high load, every flag or error condition, interactions with other processes, standalone APK operation, or compatibility of a complete Arch Linux userspace. The test was run from Termux, not from the proposed independent Android app.


## Combined epoll event-loop batch: inotify, timerfd, and eventfd (2026-12-28)

A glibc-linked AArch64 test program was compiled against the manually extracted glibc 2.44 runtime and executed from the ordinary Termux shell on the Android host (not inside Arch/proot). The program registered three descriptors with one epoll instance: an inotify watcher on a temporary directory, a one-shot timerfd, and an eventfd counter. It then generated a filesystem event, armed the timer, wrote to the eventfd, and used epoll_wait() to receive and consume all three event sources.

Observed output:

```text
EPOLL_INOTIFY_EVENT: PASS
EPOLL_TIMERFD_EVENT: PASS
EPOLL_EVENTFD_EVENT: PASS
EVENT_LOOP_BATCH_PASSED
```

**Confirmed:** all three event sources were observed and consumed through the same epoll event loop in this test run. The tested combination of epoll, inotify, timerfd, and eventfd worked for this glibc-linked process under the Termux Android application UID.

**Limitations:** this was a small, single-process event-loop proof of concept with one event from each source. It does not establish sustained event throughput, race-free handling under concurrent load, exhaustive error handling, standalone APK operation, or compatibility of a complete Arch Linux userspace. The test was run from Termux, not from the proposed independent Android app.


## epoll batch with 64 file descriptors (2026-12-28)

A glibc-linked AArch64 test program was compiled against the manually extracted glibc 2.44 runtime and executed from the ordinary Termux shell on the Android host (not inside Arch/proot). The program created one epoll instance, registered 64 pipe read ends, wrote a distinct one-byte value to each pipe, and used epoll_wait() to collect and verify the readiness events and corresponding data.

Observed output:

```text
EPOLL_REGISTER_64: PASS
WRITE_64_PIPES: PASS
EVENTS_IN_FIRST_WAIT: 64
FIRST_BATCH_EVENTS_VERIFIED: 64
ALL_64_EVENTS_VERIFIED: PASS (64/64)
EPOLL_MANYFD_BATCH_PASSED
```

**Confirmed:** all 64 pipe descriptors were registered successfully; all 64 writes succeeded; the first epoll_wait() returned 64 events; and all 64 event identifiers and payload bytes were verified successfully in that first batch.

**Limitations:** this is one controlled test with 64 pipe descriptors and one event per descriptor. It does not establish the maximum descriptor or event capacity, sustained throughput, behavior under concurrent descriptor changes, edge-triggered operation, or standalone APK compatibility. The test was run from Termux using the extracted glibc runtime, not from the proposed independent Android app.


## epoll batch with 1,024 pipe descriptors (2026-12-28)

A glibc-linked AArch64 test program was compiled against the manually extracted glibc 2.44 runtime and executed from the ordinary Termux shell on the Android host (not inside Arch/proot). It created one epoll instance, registered 1,024 pipe read ends, wrote a distinct 32-bit message to each pipe, and collected readiness notifications in batches of up to 256 events. Each event identifier and message value was checked for correctness. The process reported a soft file-descriptor limit of 32,768.

Observed output:

```text
SOFT_FD_LIMIT: 32768
EPOLL_REGISTER_1024: PASS
WRITE_1024_MESSAGES: PASS
EPOLL_WAIT_ROUNDS: 4
EVENTS_VERIFIED: 1024/1024
ALL_1024_EVENTS: PASS
EPOLL_1024_BATCH_PASSED
```

**Confirmed:** all 1,024 pipe read ends were registered successfully; all 1,024 writes succeeded; all 1,024 distinct events and payload values were verified across four epoll_wait() rounds. The reported soft descriptor limit for this process was 32,768.

**Limitations:** this is one controlled test with 1,024 pipes (2,048 pipe descriptors plus the epoll descriptor), one event per pipe, and a bounded event batch size of 256. It does not establish the maximum descriptor/event capacity, sustained throughput, behavior under concurrent descriptor changes, edge-triggered operation, or standalone APK compatibility. The test was run from Termux using the manually extracted glibc runtime, not from the proposed independent Android app.


## epoll batch with 4,096 pipe descriptors (2026-12-28)

A glibc-linked AArch64 test program was compiled against the manually extracted glibc 2.44 runtime and executed from the ordinary Termux shell on the Android host (not inside Arch/proot). It created one epoll instance, registered 4,096 pipe read ends, wrote a distinct 32-bit message to each pipe, and collected readiness notifications in batches of up to 512 events. Each event identifier and message value was checked for correctness. The process reported a soft file-descriptor limit of 32,768; the test required 8,193 descriptors (8,192 pipe descriptors plus one epoll descriptor).

Observed output:

```text
SOFT_FD_LIMIT: 32768
REQUIRED_FD: 8193
EPOLL_REGISTER_4096: PASS
WRITE_4096_MESSAGES: PASS
EPOLL_WAIT_ROUNDS: 8
EVENTS_VERIFIED: 4096/4096
ALL_4096_EVENTS: PASS
EPOLL_4096_BATCH_PASSED
```

**Confirmed:** all 4,096 pipe read ends were registered successfully; all 4,096 writes succeeded; and all 4,096 distinct event identifiers and payload values were verified across eight epoll_wait() rounds. The reported soft descriptor limit was sufficient for this test.

**Limitations:** this is one controlled test with 4,096 pipes (8,192 pipe descriptors plus the epoll descriptor), one message per pipe, and a bounded event batch size of 512. It does not establish the maximum descriptor/event capacity, sustained throughput, behavior under concurrent descriptor changes, edge-triggered operation, or standalone APK compatibility. The test was run from Termux using the extracted glibc runtime, not from the proposed independent Android app.


## epoll batch with 8,192 pipe descriptors (2026-12-28)

A glibc-linked AArch64 test program was compiled against the manually extracted glibc 2.44 runtime and executed from the ordinary Termux shell on the Android host (not inside Arch/proot). It created one epoll instance, registered 8,192 pipe read ends, wrote a distinct 32-bit message to each pipe, and collected readiness notifications in batches of up to 1,024 events. Each event identifier and message value was checked for correctness. The process reported a soft file-descriptor limit of 32,768; the test required 16,385 descriptors (16,384 pipe descriptors plus one epoll descriptor).

Observed output:

```text
SOFT_FD_LIMIT: 32768
REQUIRED_FD: 16385
EPOLL_REGISTER_8192: PASS
WRITE_8192_MESSAGES: PASS
EPOLL_WAIT_ROUNDS: 8
EVENTS_VERIFIED: 8192/8192
ALL_8192_EVENTS: PASS
EPOLL_8192_BATCH_PASSED
```

**Confirmed:** all 8,192 pipe read ends were registered successfully; all 8,192 writes succeeded; and all 8,192 distinct event identifiers and payload values were verified across eight epoll_wait() rounds. The reported soft descriptor limit was sufficient for this test.

**Limitations:** this is one controlled test with 8,192 pipes (16,384 pipe descriptors plus the epoll descriptor), one message per pipe, and a bounded event batch size of 1,024. It does not establish the maximum descriptor/event capacity, sustained throughput, behavior under concurrent descriptor changes, edge-triggered operation, or standalone APK compatibility. The test was run from Termux using the extracted glibc runtime, not from the proposed independent Android app.
