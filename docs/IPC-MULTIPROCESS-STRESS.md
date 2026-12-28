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

## High-volume run: 160,000 transactions (2026-12-28)

The same test was scaled to 10,000 request/response transactions per child across 16 child processes, for 160,000 total transactions. The validation logic remained the same: each request's child ID, sequence number, and payload were checked, and each child verified the matching response.

Observed output:

```text
CHILD_PROCESSES_STARTED: 16
IPC_TRANSACTIONS_VERIFIED: 160000/160000
EPOLL_WAIT_ROUNDS: 89437
CHILD_PROCESSES_COMPLETED: 16/16
ALL_BIDIRECTIONAL_IPC: PASS
GLIBC_MULTIPROCESS_IPC_BATCH_PASSED
```

All 160,000 transactions were verified, and all 16 child processes exited successfully. The 89,437 epoll wait rounds are an observed count for this run, not a throughput or latency benchmark.

## Environment and limitations

The tests ran from an ordinary, non-root Termux shell on Android using a manually extracted glibc 2.44 runtime and its dynamic loader. They were not run inside the proposed standalone Android application. They demonstrate these finite IPC workloads in the tested environment; they do not prove compatibility of a complete Arch Linux userspace, every Arch package, or production-level throughput and latency.

## Reproduction

- 1,600-transaction source: `$HOME/glibc_ipc_multiprocess.c`
- 1,600-transaction binary: `$HOME/glibc_ipc_multiprocess`
- 160,000-transaction source: `$HOME/glibc_ipc_multiprocess_160k.c`
- 160,000-transaction binary: `$HOME/glibc_ipc_multiprocess_160k`
- The binaries were compiled for AArch64 GNU/Linux against the extracted glibc headers and libraries, then run through the extracted glibc loader with `LD_PRELOAD` unset.
