#define _GNU_SOURCE
#include <jni.h>
#include <errno.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <sys/syscall.h>
#include <unistd.h>

struct robust_list {
    struct robust_list *next;
};

struct robust_list_head {
    struct robust_list *list;
    long futex_offset;
    struct robust_list *list_op_pending;
};

struct child_result {
    long value;
    int error;
};

enum probe_kind {
    PROBE_SET_ROBUST_LIST,
    PROBE_GET_ROBUST_LIST,
    PROBE_RSEQ
};

static const char *seccomp_status(void) {
    static char result[256];
    FILE *fp = fopen("/proc/self/status", "r");
    if (fp == NULL) {
        snprintf(result, sizeof(result), "Unable to read /proc/self/status: %s", strerror(errno));
        return result;
    }

    char line[256];
    char seccomp[64] = "Seccomp: unavailable";
    char filters[64] = "Seccomp_filters: unavailable";
    while (fgets(line, sizeof(line), fp) != NULL) {
        if (strncmp(line, "Seccomp:", 8) == 0)
            snprintf(seccomp, sizeof(seccomp), "%s", line);
        else if (strncmp(line, "Seccomp_filters:", 16) == 0)
            snprintf(filters, sizeof(filters), "%s", line);
    }
    fclose(fp);
    snprintf(result, sizeof(result), "%s%s", seccomp, filters);
    return result;
}

static void child_syscall(int fd, enum probe_kind kind) {
    struct child_result result;
    errno = 0;
    result.value = -1;

    if (kind == PROBE_SET_ROBUST_LIST) {
#ifdef SYS_set_robust_list
        struct robust_list_head head;
        struct robust_list first;
        memset(&head, 0, sizeof(head));
        memset(&first, 0, sizeof(first));
        head.list = &first;
        head.futex_offset = 0;
        result.value = syscall(SYS_set_robust_list, &head, sizeof(head));
#else
        errno = ENOSYS;
#endif
    } else if (kind == PROBE_GET_ROBUST_LIST) {
#ifdef SYS_get_robust_list
        struct robust_list_head *head = NULL;
        size_t length = 0;
        result.value = syscall(SYS_get_robust_list, 0, &head, &length);
#else
        errno = ENOSYS;
#endif
    } else if (kind == PROBE_RSEQ) {
#ifdef SYS_rseq
        unsigned char area[32] __attribute__((aligned(32)));
        memset(area, 0, sizeof(area));
        result.value = syscall(SYS_rseq, area, sizeof(area), 0, 0x53053053);
#else
        errno = ENOSYS;
#endif
    }

    result.error = errno;
    (void) write(fd, &result, sizeof(result));
    _exit(0);
}

static void run_one(char *out, size_t out_size, const char *label,
                    enum probe_kind kind) {
    int pipefd[2];
    if (pipe(pipefd) != 0) {
        snprintf(out, out_size, "%s: pipe failed: %s\n", label, strerror(errno));
        return;
    }

    pid_t pid = fork();
    if (pid < 0) {
        int saved = errno;
        close(pipefd[0]);
        close(pipefd[1]);
        snprintf(out, out_size, "%s: fork failed: %s\n", label, strerror(saved));
        return;
    }

    if (pid == 0) {
        close(pipefd[0]);
        child_syscall(pipefd[1], kind);
    }

    close(pipefd[1]);
    int status = 0;
    while (waitpid(pid, &status, 0) < 0 && errno == EINTR) {}

    if (WIFSIGNALED(status)) {
        int sig = WTERMSIG(status);
        snprintf(out, out_size, "%s: CHILD KILLED by signal %d%s\n",
                 label, sig, sig == SIGSYS ? " (SIGSYS/seccomp)" : "");
        close(pipefd[0]);
        return;
    }

    struct child_result result;
    ssize_t n = read(pipefd[0], &result, sizeof(result));
    close(pipefd[0]);

    if (!WIFEXITED(status) || WEXITSTATUS(status) != 0 || n != (ssize_t) sizeof(result)) {
        snprintf(out, out_size, "%s: child exited abnormally (status=0x%x, bytes=%ld)\n",
                 label, status, (long) n);
        return;
    }

    if (result.value == 0) {
        snprintf(out, out_size, "%s: SYSCALL RETURNED SUCCESS (rc=0)\n", label);
    } else if (result.value == -1) {
        snprintf(out, out_size, "%s: SYSCALL RETURNED errno=%d (%s)\n",
                 label, result.error, strerror(result.error));
    } else {
        snprintf(out, out_size, "%s: SYSCALL RETURNED rc=%ld errno=%d\n",
                 label, result.value, result.error);
    }
}

JNIEXPORT jstring JNICALL
Java_com_w1p0nk_seccompprobe_MainActivity_runProbe(JNIEnv *env, jobject thiz) {
    (void) thiz;
    char output[2048];
    char line[512];
    size_t used = 0;

    int n = snprintf(output, sizeof(output),
                     "Android Seccomp Probe\n"
                     "UID: %ld\n"
                     "ABI: ARM64\n"
                     "%s\n"
                     "Each test runs in a forked child process.\n\n",
                     (long) getuid(), seccomp_status());
    if (n > 0)
        used = (size_t) n < sizeof(output) ? (size_t) n : sizeof(output) - 1;

    run_one(line, sizeof(line), "set_robust_list", PROBE_SET_ROBUST_LIST);
    used += (size_t) snprintf(output + used, sizeof(output) - used, "%s", line);

    run_one(line, sizeof(line), "get_robust_list", PROBE_GET_ROBUST_LIST);
    used += (size_t) snprintf(output + used, sizeof(output) - used, "%s", line);

    run_one(line, sizeof(line), "rseq", PROBE_RSEQ);
    if (used < sizeof(output))
        snprintf(output + used, sizeof(output) - used, "%s", line);

    return (*env)->NewStringUTF(env, output);
}
