# Multiprocess bidirectional IPC stress test (2026-12-28)

## Result

**PASS** — 16 child processes completed 1,600 verified request/response transactions over Unix-domain `SOCK_SEQPACKET` socket pairs, with the parent monitoring child sockets using `epoll`.

## Test design

- The parent created 16 `AF_UNIX` `SOCK_SEQPACKET` socket pairs.
- It forked 16 child processes, one per socket pair.
- Each child sent 100 request packets and waited for a matching response packet after each request.
- The parent used nonblocking sockets and one epoll instance to receive requests, validate child ID, sequence number, and payload, then send a response containing the bitwise-inverted request payload.
- The parent drained each ready socket until `EAGAIN`/ `EWOULDBLOCK`, handled EOF separately, and verified that each child had completed all 100 transactions before accepting its socket closure as normal.
- The parent waited for all 16 children and checked their exit statuses.

## Observed output

```text
CHILD_PROCESSES_STARTED: 16
IPC_TRANSACTIONS_VERIFIED: 1600/1600
EPOLL_WAIT_ROUNDS: 1015
CHILD_PROCESSES_COMPLETED: 16/16
ALL_BIDIRECTIONAL_IPC: PASS
GLIBC_MULTIPROCESS_IPC_BATCH_PASSED
```

All 1,600 request/response transactions passed payload and sequence validation. All child processes exited successfully.

## Environment and limitations

The test ran from an ordinary, non-root Termux shell on Android using a manually extracted glibc 2.44 runtime and its dynamic loader. It was not run inside the proposed standalone Android application. It demonstrates this finite IPC workload in the tested environment; it does not prove compatibility of a complete Arch Linux userspace, every Arch package, or production-level throughput and latency.

## Reproduction

- Source: `$HOME/glibc_ipc_multiprocess.c`
- Binary: `$HOME/glibc_ipc_multiprocess`
- The binary was compiled for AArch64 GNU/Linux against the extracted glibc headers and libraries, then run through the extracted glibc loader with `LD_PRELOAD` unset.
