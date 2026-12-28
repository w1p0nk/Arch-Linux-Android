# epoll eventfd stress test: 16,382 descriptors (2026-12-28)

## Result

**PASS** — a GNU/Linux-targeted AArch64 program linked against the manually extracted glibc 2.44 runtime successfully created, registered, signaled, and verified 16,382 eventfd descriptors through one epoll instance.

Observed one-shot output:

```text
SOFT_FD_LIMIT: 32768
HARD_FD_LIMIT: 32768
REQUIRED_FD: 16386
EPOLL_REGISTER_16382_EVENTFD: PASS
WRITE_16382_EVENTS: PASS
EPOLL_WAIT_ROUNDS: 16
EVENTS_VERIFIED: 16382/16382
ALL_16382_EVENTFD_EVENTS: PASS
EPOLL_EVENTFD_16382_BATCH_PASSED
```

## Test design

- Created 16,382 eventfd descriptors using `eventfd(0, EFD_NONBLOCK)`.
- Registered every descriptor with one epoll instance using `EPOLL_CTL_ADD` and `EPOLLIN`.
- Wrote a distinct 64-bit value to every eventfd.
- Retrieved readiness notifications with `epoll_wait` in batches of up to 1,024 events.
- Read each eventfd and checked its payload against its expected ID.
- Rejected out-of-range or duplicate event IDs.
- All 16,382 distinct events were received and verified in 16 epoll_wait rounds.

The program reported `REQUIRED_FD: 16386`, accounting for 16,382 eventfds, one epoll descriptor, and the three inherited standard descriptors.

## Staged event delivery (2026-12-28)

A second test reused the same 16,382 registered eventfd descriptors but delivered notifications in waves. Each wave was written and fully drained/verified before the next wave began.

Observed output:

```text
SOFT_FD_LIMIT: 32768
HARD_FD_LIMIT: 32768
REGISTER_ALL_16382_EVENTFD: PASS
WAVE_01: PASS (1024 events)
WAVE_02: PASS (1024 events)
WAVE_03: PASS (1024 events)
WAVE_04: PASS (1024 events)
WAVE_05: PASS (1024 events)
WAVE_06: PASS (1024 events)
WAVE_07: PASS (1024 events)
WAVE_08: PASS (1024 events)
WAVE_09: PASS (1024 events)
WAVE_10: PASS (1024 events)
WAVE_11: PASS (1024 events)
WAVE_12: PASS (1024 events)
WAVE_13: PASS (1024 events)
WAVE_14: PASS (1024 events)
WAVE_15: PASS (1024 events)
WAVE_16: PASS (1022 events)
TOTAL_WAVES: 16
EPOLL_WAIT_ROUNDS: 16
EVENTS_VERIFIED: 16382/16382
ALL_STAGED_EVENTS: PASS
EPOLL_EVENTFD_STAGED_BATCH_PASSED
```

All 16 waves passed. The test verified each event's ID and 64-bit payload, and rejected duplicates or events outside the current wave. The final wave contained the remaining 1,022 events.

Source file: `$HOME/glibc_pty_epoll_eventfd_staged.c`.

## Environment and limitations

These tests were run from an ordinary, non-root Termux shell on Android using a manually extracted glibc 2.44 runtime and its dynamic loader. They were not run inside a standalone Android application, and they do not prove that a complete Arch Linux userspace or all Arch packages will work in the proposed app.

These are successful finite readiness and payload-integrity tests. They do not establish maximum kernel capacity, sustained throughput, latency under production load, or behavior under long-running workloads.

## Reproduction

Initial source file: `$HOME/glibc_pty_epoll_eventfd_16382.c`.

Staged-delivery source file: `$HOME/glibc_pty_epoll_eventfd_staged.c`.

The executables were run through the extracted glibc loader with `LD_PRELOAD` unset and the extracted glibc library directory supplied as the library path.
