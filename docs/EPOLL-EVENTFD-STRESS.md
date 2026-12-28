# epoll eventfd stress test: 16,382 descriptors (2026-12-28)

## Result

**PASS** — a GNU/Linux-targeted AArch64 program linked against the manually extracted glibc 2.44 runtime successfully created, registered, signaled, and verified 16,382 eventfd descriptors through one epoll instance.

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

## Test design

- Created 16,382 eventfd descriptors using `eventfd(0, EFD_NONBLOCK)`.
- Registered every descriptor with one epoll instance using `EPOLL_CTL_ADD` and `EPOLLIN`.
- Wrote a distinct 64-bit value to every eventfd.
- Retrieved readiness notifications with `epoll_wait` in batches of up to 1,024 events.
- Read each eventfd and checked its payload against its expected ID.
- Rejected out-of-range or duplicate event IDs.
- All 16,382 distinct events were received and verified in 16 epoll_wait rounds.

The program reported `REQUIRED_FD: 16386`, accounting for 16,382 eventfds, one epoll descriptor, and the three inherited standard descriptors.

## Environment and limitations

This test was run from an ordinary, non-root Termux shell on Android using a manually extracted glibc 2.44 runtime and its dynamic loader. It was not run inside a standalone Android application, and it does not prove that a complete Arch Linux userspace or all Arch packages will work in the proposed app.

This is a successful one-shot readiness and payload-integrity test. It does not establish maximum kernel capacity, sustained throughput, or behavior under long-running production workloads.

## Reproduction

Source file used on the test device: `$HOME/glibc_pty_epoll_eventfd_16382.c`.

The executable was run through the extracted glibc loader with `LD_PRELOAD` unset and the extracted glibc library directory supplied as the library path.
