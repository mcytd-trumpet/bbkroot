/*
 * libterm.so —— 权限继承终端宿主
 * =====================================================================
 *
 * 这是 POC 里唯一"自己动手"的二进制：由 Shizuku 服务端（root 优先）
 * 直接 exec，运行即持有服务端权限。
 *
 * 职责只有三件事：
 *
 *   1. 落权：setgroups(0) / setresgid(0,0,0) / setresuid(0,0,0)，
 *      顺序不能反——一旦 setresuid 降到非 root，就再也改不动 gid 了。
 *      降不下去（服务端本身不是 root）时如实报告实际身份，不谎报。
 *
 *   2. 开新终端：fork 一个 shell（或 --exec 指定的程序，如 libchid.so），
 *      它的 stdin/stdout/stderr 直接就是 Shizuku 交给本进程的那三个管道。
 *      也就是说——用户拿到的终端是一个**新的会话**，不是原来 cli64
 *      那个终端，也不是外部 `/system/bin/sh -c` 包出来的子命令。
 *
 *   3. 收尾：watchdog 每 250ms 检查一次 App 主进程是否还在
 *      （/proc/<pid> 是否还存在），一旦消失就杀掉整个 shell 进程组。
 *      同时 shell 自己读到 stdin EOF 也会退出——Shizuku 销毁会话时
 *      管道远端关闭，两条路互为兜底，不会留孤儿进程。
 *
 * 为什么不用 libc：
 *   无 NDK sysroot 环境，自己写 syscall 反而更稳——编出来是纯静态 PIE，
 *   不依赖 bionic 版本、不需要 PT_INTERP，Android 任何版本的内核都能直接加载。
 *
 * 编译：
 *   clang --target=aarch64-linux-android26 -nostdlib -static -pie -fPIE \
 *         -O2 -fno-builtin -ffreestanding -Wl,-e,_start -Wl,--build-id=none \
 *         -o jniLibs/arm64-v8a/libterm.so native/term.c
 */

typedef long i64;
typedef unsigned long u64;

/* ---------------------------------------------------------------- syscall */

#if defined(__aarch64__)

static inline i64 sys(i64 n, i64 a, i64 b, i64 c, i64 d, i64 e, i64 f) {
    register i64 x8 __asm__("x8") = n;
    register i64 x0 __asm__("x0") = a;
    register i64 x1 __asm__("x1") = b;
    register i64 x2 __asm__("x2") = c;
    register i64 x3 __asm__("x3") = d;
    register i64 x4 __asm__("x4") = e;
    register i64 x5 __asm__("x5") = f;
    __asm__ volatile("svc #0"
                     : "+r"(x0)
                     : "r"(x8), "r"(x1), "r"(x2), "r"(x3), "r"(x4), "r"(x5)
                     : "memory");
    return x0;
}

#define SYS_close        57
#define SYS_openat       56
#define SYS_write        64
#define SYS_nanosleep   101
#define SYS_kill        129
#define SYS_setresuid   147
#define SYS_setresgid   149
#define SYS_setgroups   159
#define SYS_getuid      174
#define SYS_getgid      176
#define SYS_setsid      157
#define SYS_prctl       167
#define SYS_clone       220
#define SYS_execve      221
#define SYS_wait4       260
#define SYS_exit_group   94

#elif defined(__x86_64__)

/* 仅用于在构建机上验证同一份逻辑：syscall 号与调用约定和 aarch64 不同，
 * 其余代码完全一致，跑通即说明参数解析、循环、fork/exec/watchdog 都是对的。 */
static inline i64 sys(i64 n, i64 a, i64 b, i64 c, i64 d, i64 e, i64 f) {
    i64 r;
    register i64 r10 __asm__("r10") = d;
    register i64 r8 __asm__("r8") = e;
    register i64 r9 __asm__("r9") = f;
    __asm__ volatile("syscall"
                     : "=a"(r)
                     : "a"(n), "D"(a), "S"(b), "d"(c), "r"(r10), "r"(r8), "r"(r9)
                     : "rcx", "r11", "memory");
    return r;
}

#define SYS_close         3
#define SYS_openat      257
#define SYS_write         1
#define SYS_nanosleep    35
#define SYS_kill         62
#define SYS_setresuid   117
#define SYS_setresgid   119
#define SYS_setgroups   116
#define SYS_getuid      102
#define SYS_getgid      104
#define SYS_setsid      112
#define SYS_prctl       157
#define SYS_clone        56
#define SYS_execve       59
#define SYS_wait4        61
#define SYS_exit_group  231

#else
#error "only aarch64 (device) and x86_64 (host verification) are supported"
#endif

#define AT_FDCWD        (-100)
#define SIGKILL         9
#define SIGCHLD         17
#define WNOHANG         1
#define PR_SET_PDEATHSIG 1

/* ---------------------------------------------------------------- memory */

__attribute__((used)) void *memset(void *d, int c, u64 n) {
    unsigned char *p = (unsigned char *) d;
    while (n--) *p++ = (unsigned char) c;
    return d;
}

__attribute__((used)) void *memcpy(void *d, const void *s, u64 n) {
    unsigned char *a = (unsigned char *) d;
    const unsigned char *b = (const unsigned char *) s;
    while (n--) *a++ = *b++;
    return d;
}

/* ---------------------------------------------------------------- strings */

static u64 slen(const char *s) {
    u64 n = 0;
    if (!s) return 0;
    while (s[n]) n++;
    return n;
}

static int scmp(const char *a, const char *b) {
    if (!a || !b) return a == b ? 0 : 1;
    while (*a && *a == *b) {
        a++;
        b++;
    }
    return (int) ((unsigned char) *a - (unsigned char) *b);
}

static int seq(const char *a, const char *b) {
    return scmp(a, b) == 0;
}

static i64 satoi(const char *s) {
    i64 v = 0;
    int neg = 0;
    if (!s) return 0;
    if (*s == '-') {
        neg = 1;
        s++;
    }
    while (*s >= '0' && *s <= '9') {
        v = v * 10 + (*s - '0');
        s++;
    }
    return neg ? -v : v;
}

/* ---------------------------------------------------------------- output */

static void out(const char *s) {
    if (s) sys(SYS_write, 1, (i64) s, (i64) slen(s), 0, 0, 0);
}

static void err(const char *s) {
    if (s) sys(SYS_write, 2, (i64) s, (i64) slen(s), 0, 0, 0);
}

/** 十进制输出到 stdout，无 libc 的 itoa。 */
static void num(i64 v) {
    char b[24];
    char o[24];
    int i = 0, j = 0;
    u64 u = v < 0 ? (u64) (-v) : (u64) v;
    if (u == 0) b[i++] = '0';
    while (u) {
        b[i++] = (char) ('0' + (int) (u % 10));
        u /= 10;
    }
    if (v < 0) b[i++] = '-';
    while (i) o[j++] = b[--i];
    sys(SYS_write, 1, (i64) o, j, 0, 0, 0);
}

/* ---------------------------------------------------------------- proc */

/**
 * 目标进程是否还活着。
 *
 * <p>先 kill(pid,0)：返回 0 = 活着；-EPERM(-1) = 进程存在但没权限发信号，
 * 也算活着；-ESRCH(-3) 才是真的没了。只有在这三种之外（比如被 seccomp 拦）
 * 才退回 /proc/<pid> 存在性判断——Android 某些机型开了 hidepid，/proc 未必可见，
 * 所以不能把它当唯一依据。
 */
static int proc_alive(i64 pid) {
    if (pid <= 0) return 1;
    i64 k = sys(SYS_kill, pid, 0, 0, 0, 0, 0);
    if (k == 0 || k == -1) return 1;
    if (k == -3) return 0;

    char p[40];
    char t[24];
    int i = 0, j = 0;
    const char *pre = "/proc/";
    i64 v = pid;

    while (*pre) p[i++] = *pre++;
    if (v == 0) t[j++] = '0';
    while (v > 0) {
        t[j++] = (char) ('0' + (int) (v % 10));
        v /= 10;
    }
    while (j) p[i++] = t[--j];
    p[i] = 0;

    i64 fd = sys(SYS_openat, AT_FDCWD, (i64) p, 0, 0, 0, 0);
    if (fd < 0) return 0;
    sys(SYS_close, fd, 0, 0, 0, 0, 0);
    return 1;
}

struct ts {
    i64 sec;
    i64 nsec;
};

static void sleep_ms(i64 ms) {
    struct ts t;
    t.sec = ms / 1000;
    t.nsec = (ms % 1000) * 1000000L;
    sys(SYS_nanosleep, (i64) &t, 0, 0, 0, 0, 0);
}

/* ---------------------------------------------------------------- main */

static i64 run(i64 argc, char **argv, char **envp) {
    i64 parentPid = 0;
    const char *shell = "/system/bin/sh";
    /* --exec：落权后不直接开 shell，而是 exec 指定程序（例如 libchid.so）。
     * 本进程仍留作父进程做 watchdog，所以 chid 之后 exec 出来的 sh
     * 依然受"App 消失就清场"的约束。 */
    const char *execPath = 0;
    char *earg[8];
    i64 en = 0;
    int wantRoot = 1;
    int probe = 0;

    for (i64 i = 1; i < argc; i++) {
        if (seq(argv[i], "--parent") && i + 1 < argc) {
            parentPid = satoi(argv[++i]);
        } else if (seq(argv[i], "--shell") && i + 1 < argc) {
            shell = argv[++i];
        } else if (seq(argv[i], "--exec") && i + 1 < argc) {
            execPath = argv[++i];
        } else if (seq(argv[i], "--arg") && i + 1 < argc && en < 7) {
            earg[en++] = argv[++i];
        } else if (seq(argv[i], "--no-root")) {
            wantRoot = 0;
        } else if (seq(argv[i], "--probe")) {
            probe = 1;
        }
    }

    i64 uid0 = sys(SYS_getuid, 0, 0, 0, 0, 0, 0);
    i64 gid0 = sys(SYS_getgid, 0, 0, 0, 0, 0, 0);

    out("term: start uid=");
    num(uid0);
    out(" gid=");
    num(gid0);
    out("\n");

    /* 落权：gid 必须先于 uid。setgroups 在前，避免残留附加组。 */
    if (wantRoot && uid0 != 0) {
        sys(SYS_setgroups, 0, 0, 0, 0, 0, 0);
        sys(SYS_setresgid, 0, 0, 0, 0, 0, 0);
        sys(SYS_setresuid, 0, 0, 0, 0, 0, 0);
    } else if (wantRoot && uid0 == 0) {
        /* 已经是 root，仍把附加组清干净，保证 gid=0 且组表可控 */
        sys(SYS_setgroups, 0, 0, 0, 0, 0, 0);
        sys(SYS_setresgid, 0, 0, 0, 0, 0, 0);
        sys(SYS_setresuid, 0, 0, 0, 0, 0, 0);
    }

    i64 uid = sys(SYS_getuid, 0, 0, 0, 0, 0, 0);
    i64 gid = sys(SYS_getgid, 0, 0, 0, 0, 0, 0);

    out("term: uid=");
    num(uid);
    out(" gid=");
    num(gid);
    out(uid == 0 ? " root\n" : " nopriv\n");

    if (probe) {
        return uid == 0 ? 0 : 3;
    }

    /* 新会话：让 shell 脱离本进程原有的进程组，成为一条独立终端。
     * 拿不到控制终端（stdin 是 pipe 不是 tty）也无妨，
     * UI 自己画 prompt，shell 逐行解析 stdin 即可。 */
    sys(SYS_setsid, 0, 0, 0, 0, 0, 0);

    i64 pid = sys(SYS_clone, SIGCHLD, 0, 0, 0, 0, 0);
    if (pid == 0) {
        /* ---- 子进程：就是用户看到的那个新终端 ---- */
        sys(SYS_setsid, 0, 0, 0, 0, 0, 0);
        sys(SYS_prctl, PR_SET_PDEATHSIG, SIGKILL, 0, 0, 0, 0);

        /* 给 shell 一个像样的环境；用 execve 的 envp 覆盖，
         * 但保留原有的 PATH/ANDROID_*，避免工具找不到。 */
        char *cargv[10];
        i64 n = 0;
        if (execPath) {
            cargv[n++] = (char *) execPath;
            for (i64 k = 0; k < en; k++) cargv[n++] = earg[k];
            cargv[n] = 0;
            sys(SYS_execve, (i64) execPath, (i64) cargv, (i64) envp, 0, 0, 0);
            err("term: exec target failed\n");
        } else {
            cargv[0] = (char *) shell;
            cargv[1] = 0;
            sys(SYS_execve, (i64) shell, (i64) cargv, (i64) envp, 0, 0, 0);
            err("term: exec shell failed\n");
        }
        sys(SYS_exit_group, 127, 0, 0, 0, 0, 0);
    }

    if (pid < 0) {
        err("term: fork failed\n");
        return 126;
    }

    out("term: shell pid=");
    num(pid);
    out(" · 新终端已就绪\n");

    /* ---- 父进程：watchdog ---- */
    for (;;) {
        i64 st = 0;
        i64 r = sys(SYS_wait4, pid, (i64) &st, WNOHANG, 0, 0, 0);
        if (r == pid) {
            out("term: shell exited\n");
            break;
        }
        if (parentPid > 0 && !proc_alive(parentPid)) {
            out("term: app gone, closing\n");
            sys(SYS_kill, -pid, SIGKILL, 0, 0, 0, 0);
            sys(SYS_kill, pid, SIGKILL, 0, 0, 0, 0);
            break;
        }
        sleep_ms(250);
    }

    /* 收尾：先杀整个进程组，再杀进程本身，最后等它被回收 */
    sys(SYS_kill, -pid, SIGKILL, 0, 0, 0, 0);
    sys(SYS_kill, pid, SIGKILL, 0, 0, 0, 0);
    {
        i64 st = 0;
        sys(SYS_wait4, pid, (i64) &st, 0, 0, 0, 0);
    }
    return 0;
}

/* ---------------------------------------------------------------- 入口 */

/* 静态 PIE，内核直接把栈指针交给 _start：sp[0]=argc，sp[1..]=argv，argv 之后是 envp。 */
void start_c(u64 *sp);

#if defined(__aarch64__)
__asm__(
        ".text\n"
        ".global _start\n"
        ".type _start,@function\n"
        "_start:\n"
        "  mov x29, #0\n"
        "  mov x30, #0\n"
        "  mov x0, sp\n"
        "  bl start_c\n"
        "  mov x0, #0\n"
        "  mov x8, #94\n"
        "  svc #0\n"
        ".size _start, .-_start\n"
);
#else
__asm__(
        ".text\n"
        ".global _start\n"
        ".type _start,@function\n"
        "_start:\n"
        "  xor %ebp, %ebp\n"
        "  mov %rsp, %rdi\n"
        "  and $-16, %rsp\n"
        "  call start_c\n"
        "  mov $231, %rax\n"
        "  xor %rdi, %rdi\n"
        "  syscall\n"
        ".size _start, .-_start\n"
);
#endif

__attribute__((used)) void start_c(u64 *sp) {
    i64 argc = (i64) sp[0];
    char **argv = (char **) &sp[1];
    char **envp = argv + argc + 1;
    i64 rc = run(argc, argv, envp);
    sys(SYS_exit_group, rc, 0, 0, 0, 0, 0);
}
