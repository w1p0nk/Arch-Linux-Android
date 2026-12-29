#define _GNU_SOURCE
#include <jni.h>
#include <errno.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/syscall.h>
#include <sys/types.h>
#include <unistd.h>

struct robust_list { struct robust_list *next; };
struct robust_list_head {
    struct robust_list *list;
    long futex_offset;
    struct robust_list *list_op_pending;
};

static struct robust_list_head robust_head;
static unsigned char rseq_area[32] __attribute__((aligned(32)));

static void get_seccomp(char *out, size_t size) {
    FILE *fp = fopen("/proc/self/status", "r");
    if (!fp) {
        snprintf(out, size, "Seccomp status unavailable: %s", strerror(errno));
        return;
    }
    char line[128];
    char seccomp[64] = "Seccomp: unavailable; ";
    char filters[64] = "Seccomp_filters: unavailable";
    while (fgets(line, sizeof(line), fp)) {
        if (strncmp(line, "Seccomp:", 8) == 0) snprintf(seccomp, sizeof(seccomp), "%s", line);
        else if (strncmp(line, "Seccomp_filters:", 16) == 0) snprintf(filters, sizeof(filters), "%s", line);
    }
    fclose(fp);
    snprintf(out, size, "%s%s", seccomp, filters);
}

JNIEXPORT jstring JNICALL
Java_com_w1p0nk_seccompprobe_ProbeService_runSyscall(JNIEnv *env, jobject thiz, jint kind) {
    (void) thiz;
    char seccomp[256];
    char output[900];
    get_seccomp(seccomp, sizeof(seccomp));

#ifdef SYS_getpid
    errno = 0;
    long baseline = syscall(SYS_getpid);
    int baseline_errno = errno;
#else
    long baseline = -1;
    int baseline_errno = ENOSYS;
#endif

    long result = -1;
    errno = 0;
    if (kind == 0) {
#ifdef SYS_set_robust_list
        memset(&robust_head, 0, sizeof(robust_head));
        robust_head.list = (struct robust_list *) &robust_head;
        result = syscall(SYS_set_robust_list, &robust_head, sizeof(robust_head));
#else
        errno = ENOSYS;
#endif
    } else if (kind == 1) {
#ifdef SYS_get_robust_list
        struct robust_list_head *head = NULL;
        size_t length = 0;
        result = syscall(SYS_get_robust_list, 0, &head, &length);
#else
        errno = ENOSYS;
#endif
    } else if (kind == 2) {
#ifdef SYS_rseq
        memset(rseq_area, 0, sizeof(rseq_area));
        result = syscall(SYS_rseq, rseq_area, sizeof(rseq_area), 0, 0x53053053);
#else
        errno = ENOSYS;
#endif
    } else {
        errno = EINVAL;
    }

    int saved_errno = errno;
    const char *name = kind == 0 ? "set_robust_list"
                     : kind == 1 ? "get_robust_list"
                     : kind == 2 ? "rseq" : "unknown";
    if (result == 0) {
        snprintf(output, sizeof(output),
                 "%s: SUCCESS (rc=0)\nControl getpid: %ld (errno=%d)\nUID=%ld PID=%ld\n%s",
                 name, baseline, baseline_errno, (long)getuid(), (long)getpid(), seccomp);
    } else {
        snprintf(output, sizeof(output),
                 "%s: RETURNED errno=%d (%s)\nControl getpid: %ld (errno=%d)\nUID=%ld PID=%ld\n%s",
                 name, saved_errno, strerror(saved_errno), baseline, baseline_errno,
                 (long)getuid(), (long)getpid(), seccomp);
    }
    return (*env)->NewStringUTF(env, output);
}
