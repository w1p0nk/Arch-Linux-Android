# epoll high-descriptor stress test

Date: 2026-12-28

## Environment

- Ordinary Termux shell on the Android host (not Arch/proot).
- AArch64 GNU/Linux-targeted test binary linked against manually extracted glibc 2.44.
- Binary launched through the extracted glibc dynamic loader with `LD_PRELOAD` unset for that invocation.
- Reported soft and hard `RLIMIT_NOFILE`: 32,768.

## Test: 16,383 pipes (limit failure)

The first attempt requested 16,383 pipes, requiring 32,766 pipe descriptors plus one epoll descriptor. The process reported:

```text
SOFT_FD_LIMIT: 32768
HARD_FD_LIMIT: 32768
REQUIRED_FD: 32767
PIPE_CREATE_FAILED_AT: 16382 (Too many open files)
```

**Confirmed:** this attempt did not create all requested pipes. Pipe creation failed at index 16,382 with `EMFILE` / “Too many open files”; epoll registration and event verification were therefore not completed for this attempt.

## Test: 16,382 pipes

The test was adjusted to 16,382 pipes. It created one epoll instance, registered each pipe's read end, wrote a distinct 32-bit payload to every pipe, and used `epoll_wait()` in batches of up to 1,024 events. The harness checked event IDs for duplicates/out-of-range values and verified each payload.

Observed output:

```text
SOFT_FD_LIMIT: 32768
HARD_FD_LIMIT: 32768
REQUIRED_FD: 32765
EPOLL_REGISTER_16383: PASS
WRITE_16383_MESSAGES: PASS
EPOLL_WAIT_ROUNDS: 16
EVENTS_VERIFIED: 16382/16382
ALL_16383_EVENTS: PASS
EPOLL_16383_BATCH_PASSED
```

**Confirmed:** all 16,382 pipe read ends were registered, all 16,382 writes succeeded, and all 16,382 event IDs and payloads were verified across 16 `epoll_wait()` rounds. The source's printed labels still say 16,383 because only the `COUNT` constant was changed; the authoritative count is 16,382, shown by `EVENTS_VERIFIED: 16382/16382` and `REQUIRED_FD: 32765`.

## Limitations

- This is a controlled single-process stress test, not a measurement of sustained throughput or maximum kernel capacity.
- It does not test concurrent descriptor creation/closure, edge-triggered behavior, or every epoll error condition.
- The test ran in Termux using the extracted glibc runtime, not in the proposed standalone Android APK.
- The result does not prove that a complete Arch Linux userspace or arbitrary Arch packages can run without Termux/proot.
