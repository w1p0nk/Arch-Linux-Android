# Architecture

**Document status:** Proposed design. The runtime approach has not yet been proven on the target device. This document describes intended boundaries, not completed functionality.

## 1. Product boundary

The intended product is an Android application that manages an Arch Linux ARM64 userspace while Android remains the host operating system.

The final application is intended not to depend on Termux, proot, or root access. Those tools may be used temporarily during development and diagnostics, but they are not part of the target product.

## 2. Conceptual layers

The following is a conceptual model. The exact runtime layer must be selected only after the no-proot feasibility tests.

```text
+--------------------------------------+
|          Android application         |
| UI, settings, lifecycle, permissions |
+--------------------------------------+
|          Linux runtime layer         |
|     mechanism: NOT YET SELECTED      |
+--------------------------------------+
|        Arch Linux ARM64 userspace     |
| shell, libraries, tools, pacman       |
+--------------------------------------+
|       Android / Linux host kernel     |
+--------------------------------------+
|          Android device hardware     |
+--------------------------------------+
```

Android continues to provide the kernel and device drivers. The application does not replace the Android operating system or boot a separate kernel.

## 3. Proposed application modules

These are logical responsibilities; they do not imply that the modules have been implemented.

### Android UI
- Display runtime status and diagnostic messages.
- Provide controls to start and stop a Linux session.
- Provide settings and basic error reporting.

### Runtime manager
- Start and stop the selected Linux execution mechanism.
- Track process state and exit status.
- Handle cancellation, unexpected termination, and logs.

### Filesystem manager
- Maintain the Linux userspace in app-private storage.
- Check available storage before installation or updates.
- Apply Android storage and access restrictions.

### Terminal interface
- Connect user input and output to a Linux process.
- Support session lifecycle and terminal resizing where feasible.

### Arch userspace
- Contain the ARM64 root filesystem, shell, libraries, and command-line tools.
- Include pacman only after its operation has been tested in the chosen runtime.

### Optional graphical interface
- Investigate display transport, input, and window integration.
- Consider XFCE only if graphics and runtime tests demonstrate feasibility.

## 4. Key technical constraints to investigate

- Whether the selected approach can execute the required ARM64 Linux binaries on Android.
- Compatibility between Linux userspace expectations and Android's host kernel.
- Available syscalls and restrictions imposed by the Android app sandbox.
- Whether namespaces, mounts, or other privileged operations are required.
- Process signals, pseudo-terminals, and terminal behavior.
- Filesystem permissions, ownership, and symbolic-link behavior.
- Background execution limits, memory pressure, and battery restrictions.
- Graphics and input integration for any desktop environment.

No support for these capabilities should be assumed before testing.

## 5. Data and security principles

- Keep the Linux filesystem in app-controlled storage.
- Do not request root access.
- Request only Android permissions that are necessary for a demonstrated feature.
- Treat downloaded root filesystem archives and packages as untrusted until their source and integrity are checked.
- Keep logs useful for troubleshooting while avoiding unnecessary collection of personal data.
- Preserve user data during normal application updates.

## 6. Runtime decision gate

Before implementing the full application, complete a minimal proof of concept:

1. Identify a technically viable no-proot execution approach.
2. Run a simple ARM64 Linux executable on the target device.
3. Verify expected output and process exit status.
4. Test basic filesystem access and process termination.
5. Record limitations and repeatability.

If the proof of concept fails, document the blocker and reassess the architecture rather than silently adding a dependency that violates the project goals.

## 7. Current implementation status

- Android application: not implemented.
- Linux runtime: not selected or proven.
- Arch Linux ARM64 userspace: not integrated.
- Terminal and file manager: planned.
- XFCE: optional investigation only.
