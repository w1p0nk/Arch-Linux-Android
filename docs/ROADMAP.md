# Development Roadmap

This document tracks the planned stages for the standalone Arch Linux ARM Android project.

**Status legend**
- Planned: not started.
- In progress: currently being tested or implemented.
- Verified: tested successfully on the target device.
- Blocked: cannot proceed until a dependency or technical issue is resolved.

## Stage 1 — Android host compatibility
**Status: Planned**

- [ ] Collect host Android version, SDK, ABI, and kernel details outside any proot session.
- [ ] Check the app sandbox and available filesystem locations.
- [ ] Check which execution interfaces are available to an ordinary Android app.
- [ ] Record all commands and observed outputs.

**Exit criteria:** a documented, reproducible host compatibility report.

## Stage 2 — Linux binary execution without proot
**Status: Planned — critical feasibility gate**

- [ ] Research viable approaches for executing ARM64 Linux userspace programs from an unrooted Android app.
- [ ] Build a minimal proof of concept.
- [ ] Test a simple ARM64 Linux executable.
- [ ] Record limitations involving syscalls, namespaces, mounts, and process isolation.

**Exit criteria:** a working proof of concept on the target phone, or a documented technical blocker. Do not design the full runtime around an untested assumption.

## Stage 3 — Android application design
**Status: Planned**

- [ ] Define application modules and responsibilities.
- [ ] Define process start, stop, and recovery behavior.
- [ ] Define private storage layout and permissions.
- [ ] Define terminal interaction and logging.

**Exit criteria:** reviewed architecture based on the proven runtime approach.

## Stage 4 — Linux runtime implementation
**Status: Planned**

- [ ] Implement the selected runtime mechanism.
- [ ] Validate process execution and signal handling.
- [ ] Validate filesystem access within Android app restrictions.
- [ ] Test lifecycle behavior when the app is backgrounded or closed.

**Exit criteria:** reliable minimal Linux command execution from the Android app.

## Stage 5 — Arch Linux ARM64 integration
**Status: Planned**

- [ ] Prepare an ARM64 Arch Linux userspace.
- [ ] Set up basic filesystem configuration.
- [ ] Validate shell startup.
- [ ] Investigate pacman compatibility and package installation.

**Exit criteria:** a usable Arch ARM64 shell with verified package-management behavior.

## Stage 6 — Terminal and file manager
**Status: Planned**

- [ ] Integrate terminal input and output.
- [ ] Support session management.
- [ ] Provide safe access to the Linux environment's files.
- [ ] Test common command-line workflows.

**Exit criteria:** terminal and file navigation work reliably in the app.

## Stage 7 — Graphical desktop investigation
**Status: Planned**

- [ ] Test graphics display options supported by Android.
- [ ] Test input, keyboard, pointer, and display resizing.
- [ ] Evaluate whether XFCE is practical within the runtime constraints.

**Exit criteria:** a demonstrated graphical session. XFCE is optional and must not be promised before testing.

## Stage 8 — Performance and reliability
**Status: Planned**

- [ ] Measure RAM and CPU use.
- [ ] Measure storage growth and battery impact.
- [ ] Test long-running sessions and recovery.
- [ ] Optimize based on measured bottlenecks.

**Exit criteria:** documented stability and resource measurements.

## Stage 9 — APK release and update safety
**Status: Planned**

- [ ] Configure a stable application ID.
- [ ] Securely preserve the signing key.
- [ ] Build and test a release APK.
- [ ] Verify in-place updates preserve application data.

**Exit criteria:** repeatable APK installation and update without uninstalling the previous version.

## Working agreement

- Work one small step at a time.
- Wait for the user's command output or confirmation before moving to the next step.
- Mark a task Verified only after a successful test on the target device.
- Keep hypotheses and pending work separate from verified results.
- Keep the existing Termux and proot setup available for temporary diagnostics; they are not part of the final product.
