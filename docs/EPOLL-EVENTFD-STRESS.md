# epoll eventfd stress test: 16,382 descriptors (2026-12-28)

## Result

**PASS** — GNU/Linux-targeted AArch64 programs linked against the manually extracted glibc 2.44 runtime successfully created, registered, signaled, and verified 16,382 eventfd descriptors through one epoll instance.

## One-shot delivery

Observed output:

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

The test created 16,382 nonblocking eventfds, registered each with one epoll instance, wrote a distinct 64-bit value to each, then read and verified every payload and ID. It rejected out-of-range and duplicate event IDs. The reported FD requirement accounts for 16,382 eventfds, one epoll descriptor, and the three inherited standard descriptors.

## Staged event delivery (2026-12-28)

A second test delivered events in 16 waves. Each wave was written and fully drained and verified before the next wave began.

Observed output:

```text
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

All 16 waves passed, with each event's ID and 64-bit payload checked. Events outside the active wave and duplicate IDs were rejected.

## Repeated reuse test: 10 complete cycles (2026-12-28)

A third test kept all 16,382 eventfds registered and reused them for 10 consecutive cycles. In each cycle, the program wrote a cycle-specific 64-bit value to every eventfd, drained all readiness notifications, verified each ID and payload, and reset its duplicate-detection map before the next cycle. This tests reuse after each eventfd counter has been read back to zero.

Observed output:

```text
SOFT_FD_LIMIT: 32768
HARD_FD_LIMIT: 32768
REGISTER_ALL_16382_EVENTFD: PASS
CYCLE_01: PASS (16382 events)
CYCLE_02: PASS (16382 events)
CYCLE_03: PASS (16382 events)
CYCLE_04: PASS (16382 events)
CYCLE_05: PASS (16382 events)
CYCLE_06: PASS (16382 events)
CYCLE_07: PASS (16382 events)
CYCLE_08: PASS (16382 events)
CYCLE_09: PASS (16382 events)
CYCLE_10: PASS (16382 events)
TOTAL_CYCLES: 10
TOTAL_EVENTS_VERIFIED: 163820
EXPECTED_TOTAL_EVENTS: 163820
EPOLL_WAIT_ROUNDS: 160
ALL_REPEATED_EVENTS: PASS
EPOLL_EVENTFD_REPEATED_BATCH_PASSED
```

All 163,820 event deliveries passed across 10 cycles, with 160 epoll_wait rounds. The test checked cycle-specific payloads and rejected duplicate or invalid IDs within each cycle.

## Multi-process writers: 16 child processes (2026-12-28)

A fourth test created and registered 16,382 nonblocking eventfds in a parent process, then forked 16 child processes. Each child wrote a distinct 64-bit payload to its assigned, non-overlapping range of eventfds. The parent collected readiness notifications through the shared epoll instance, read each eventfd, verified the event ID and child-specific payload, and waited for all children to exit successfully.

Observed output:

```text
REGISTER_ALL_16382_EVENTFD: PASS
CHILD_PROCESSES_STARTED: 16
EVENTS_VERIFIED: 16382/16382
EPOLL_WAIT_ROUNDS: 16
CHILD_PROCESSES_COMPLETED: 16/16
ALL_MULTIPROCESS_EVENTS: PASS
EPOLL_EVENTFD_MULTIPROCESS_BATCH_PASSED
```

All 16 child processes completed successfully and all 16,382 event deliveries were verified without duplicate IDs or payload mismatches. The child writers were started by sequential fork calls and could overlap in execution; this was not a barrier-synchronized simultaneous-start benchmark.

Source file: `$HOME/glibc_pty_epoll_eventfd_multiprocess.c`.

## Environment and limitations

These tests were run from an ordinary, non-root Termux shell on Android using a manually extracted glibc 2.44 runtime and its dynamic loader. They were not run inside a standalone Android application, and they do not prove that a complete Arch Linux userspace or all Arch packages will work in the proposed app.

These are finite readiness and payload-integrity tests. They do not establish maximum kernel capacity, sustained throughput, latency under production load, or behavior under long-running workloads.

## Reproduction

- One-shot source: `$HOME/glibc_pty_epoll_eventfd_16382.c`
- Staged-delivery source: `$HOME/glibc_pty_epoll_eventfd_staged.c`
- Repeated-cycle source: `$HOME/glibc_pty_epoll_eventfd_repeated.c`
- Multi-process source: `$HOME/glibc_pty_epoll_eventfd_multiprocess.c`

The executables were run through the extracted glibc loader with `LD_PRELOAD` unset and the extracted glibc library directory supplied as the library path.
