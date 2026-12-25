#include <android/log.h>
#include <ctype.h>
#include <fcntl.h>
#include <jni.h>
#include <pthread.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <sys/time.h>
#include <time.h>
#include <unistd.h>
#include "p4d.h"
#include "metrics.h"
#include "settings.h"
#include "p4d_version.h"

#define LOG_TAG "PP4D"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern void window_set_vpad(uint32_t mask, uint8_t lx, uint8_t ly, uint8_t rx, uint8_t ry);
extern int window_get_present_viewport(float out[8]);
extern void p4d_cheats_init_from_env(void);
extern void p4d_cheats_set_config(const void *cfg);
extern int p4d_cheats_apply_save_action(int action);
extern int p4d_trophy_poll_toast(int *out_id, int *out_grade, char *out_name, size_t name_cap,
                                 char *out_detail, size_t detail_cap, char *out_trp, size_t trp_cap);
extern uint8_t *recomp_mem;
extern int guest_mem_ranges(uint32_t lo[], uint32_t hi[], int max);

static int guest_addr_valid(uint32_t addr, uint32_t len) {
    if (!recomp_mem || !len || addr + len < addr) return 0;
    uint32_t lo[64], hi[64];
    int n = guest_mem_ranges(lo, hi, 64);
    uint32_t end = addr + len;
    for (int i = 0; i < n; i++) {
        if (addr >= lo[i] && end <= hi[i]) return 1;
    }
    return 0;
}

static uint32_t rd32_guest(uint32_t va) {
    uint32_t v = 0;
    memcpy(&v, recomp_mem + va, 4);
    return v;
}

/* Walks P4D Process Manager list (0x81445378 + 4) for "DanceProcess" state.
 * Verified fn_8101db90 (states 0..21): ONLY state 11 (0x0b) is active rhythm gameplay
 * (state 12 is system-interrupt pause transition -> 13; 13 is Pause Menu; 17 is post-song outro).
 * Also excludes Replay viewer (data+0xef != 0 or mns+0x04 & 0x200) and MNS paused (mns+0x04 & 0x02).
 * Returns: 1 = active playable rhythm gameplay (Ring), 0 = menus/loading/pause/replay/results (Classic). */
static int p4d_probe_dance_state(void) {
    static uint32_t last_st = 0xffffffffu;
    static uint32_t last_flags = 0xffffffffu;
    const uint32_t head_va = p4d_version_addrs()->process_mgr_head;
    if (!guest_addr_valid(head_va, 4u)) {
        if (last_st != 0xffffffffu) { last_st = 0xffffffffu; last_flags = 0xffffffffu; LOGI("DanceProcess exited"); }
        return 0;
    }
    uint32_t node = rd32_guest(head_va);
    for (int steps = 0; steps < 128 && node != 0; steps++) {
        if ((node & 3u) != 0 || !guest_addr_valid(node, 0x1cu)) break;
        uint32_t meta = rd32_guest(node + 0x0cu);
        uint32_t next = rd32_guest(node + 0x10u);
        if (meta && (meta & 3u) == 0 && guest_addr_valid(meta, 0x18u)) {
            uint32_t name_va = rd32_guest(meta + 0x14u);
            if (name_va && guest_addr_valid(name_va, 13u) &&
                memcmp(recomp_mem + name_va, "DanceProcess", 13) == 0) {
                uint32_t data = rd32_guest(node + 0x08u);
                if (data && (data & 3u) == 0 && guest_addr_valid(data, 0x1c4u)) {
                    uint32_t st = rd32_guest(data);
                    uint8_t replay = recomp_mem[data + 0xefu];
                    uint32_t mns_node = rd32_guest(data + 0x1c0u);
                    uint32_t mns_flags = 0u;
                    if (mns_node && (mns_node & 3u) == 0 && guest_addr_valid(mns_node, 12u)) {
                        uint32_t mns_data = rd32_guest(mns_node + 8u);
                        if (mns_data && (mns_data & 3u) == 0 && guest_addr_valid(mns_data, 8u)) {
                            mns_flags = rd32_guest(mns_data + 4u);
                        }
                    }
                    uint32_t key_flags = ((uint32_t)(replay != 0) << 16) | (mns_flags & 0x202u);
                    if (st != last_st || key_flags != last_flags) {
                        last_st = st;
                        last_flags = key_flags;
                        LOGI("DanceProcess state=%u replay=%u mns_flags=0x%x", st, (unsigned)replay, mns_flags);
                    }
                    return (st == 11u && replay == 0u && (mns_flags & 0x202u) == 0u) ? 1 : 0;
                }
                break;
            }
        }
        node = next;
    }
    if (last_st != 0xffffffffu) {
        last_st = 0xffffffffu;
        last_flags = 0xffffffffu;
        LOGI("DanceProcess exited");
    }
    return 0;
}

P4D_API void JNICALL Java_com_pp4dandroid_xgowther2102_P4dActivity_nativeSetVirtualPad(
    JNIEnv *env, jclass cls, jint buttons, jint lx, jint ly, jint rx, jint ry) {
    (void)env; (void)cls;
    window_set_vpad((uint32_t)buttons, (uint8_t)lx, (uint8_t)ly, (uint8_t)rx, (uint8_t)ry);
}

/* Returns: 0 = menus/loading/pause/replay/results, 1 = active playable DanceProcess state 11. */
P4D_API jint JNICALL Java_com_pp4dandroid_xgowther2102_P4dActivity_nativeGetGameplayState(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    return p4d_probe_dance_state();
}

P4D_API void JNICALL Java_com_pp4dandroid_xgowther2102_P4dActivity_nativeSetCheatConfig(
    JNIEnv *env, jclass cls, jintArray arr) {
    (void)cls;
    if (!arr || (*env)->GetArrayLength(env, arr) < 11) return;
    jint vals[11];
    (*env)->GetIntArrayRegion(env, arr, 0, 11, vals);
    int cfg[11];
    for (int i = 0; i < 11; i++) cfg[i] = (int)vals[i];
    p4d_cheats_set_config(cfg);
}

P4D_API jint JNICALL Java_com_pp4dandroid_xgowther2102_P4dActivity_nativeApplySaveCheat(
    JNIEnv *env, jclass cls, jint action) {
    (void)env; (void)cls;
    return (jint)p4d_cheats_apply_save_action((int)action);
}

/* Fills outArr[0..7] = {srcU, srcV, srcW, srcH, dstU, dstV, dstW, dstH}; returns 1 if valid. */
P4D_API jint JNICALL Java_com_pp4dandroid_xgowther2102_P4dActivity_nativeGetPresentViewport(
    JNIEnv *env, jclass cls, jfloatArray outArr) {
    (void)cls;
    if (!outArr || (*env)->GetArrayLength(env, outArr) < 8) return 0;
    float vp[8];
    int ok = window_get_present_viewport(vp);
    (*env)->SetFloatArrayRegion(env, outArr, 0, 8, vp);
    return ok ? 1 : 0;
}

/* Pops one pending trophy unlock for Android banner: Object[4] = {Integer id, String grade, String name, String detail}. */
P4D_API jobjectArray JNICALL Java_com_pp4dandroid_xgowther2102_P4dActivity_nativePollTrophyToast(
    JNIEnv *env, jclass cls) {
    (void)cls;
    int id = -1, grade = 4;
    char name[128], detail[1024], trp[1024];
    if (!p4d_trophy_poll_toast(&id, &grade, name, sizeof(name), detail, sizeof(detail), trp, sizeof(trp))) {
        return NULL;
    }
    jclass objCls = (*env)->FindClass(env, "java/lang/Object");
    jclass intCls = (*env)->FindClass(env, "java/lang/Integer");
    if (!objCls || !intCls) return NULL;
    jmethodID intCtor = (*env)->GetMethodID(env, intCls, "<init>", "(I)V");
    if (!intCtor) return NULL;
    const char *gStr = (grade == 1) ? "P" : (grade == 2) ? "G" : (grade == 3) ? "S" : "B";
    jobjectArray arr = (*env)->NewObjectArray(env, 4, objCls, NULL);
    if (!arr) return NULL;
    (*env)->SetObjectArrayElement(env, arr, 0, (*env)->NewObject(env, intCls, intCtor, (jint)id));
    (*env)->SetObjectArrayElement(env, arr, 1, (*env)->NewStringUTF(env, gStr));
    (*env)->SetObjectArrayElement(env, arr, 2, (*env)->NewStringUTF(env, name));
    (*env)->SetObjectArrayElement(env, arr, 3, (*env)->NewStringUTF(env, detail));
    return arr;
}

#define PERF_LOG_MAX_BYTES (2u * 1024u * 1024u)

static int log_pipe[2];
static FILE *perf_fp;
static size_t perf_bytes;
static uint64_t last_metrics_ms;
static char g_perf_log_path[1152];
static char g_crash_log_path[1152];
static char g_crash_prev_path[1152];
static char g_last_err_path[1152];
static char g_boot_err_buf[512];
static pthread_mutex_t perf_lock = PTHREAD_MUTEX_INITIALIZER;

static uint64_t mono_ms(void) {
    struct timeval tv;
    gettimeofday(&tv, NULL);
    return (uint64_t)tv.tv_sec * 1000ULL + (uint64_t)(tv.tv_usec / 1000);
}

static int perf_contains_ci(const char *hay, const char *needle) {
    if (!hay || !needle || !*needle) return 0;
    size_t nlen = strlen(needle);
    for (const char *p = hay; *p; p++) {
        size_t j = 0;
        while (j < nlen && p[j] &&
               tolower((unsigned char)p[j]) == tolower((unsigned char)needle[j])) {
            j++;
        }
        if (j == nlen) return 1;
    }
    return 0;
}

static int perf_line_wanted(const char *line) {
    static const char *const kKeys[] = {
        "PP4D", "Config loaded", "audio:", "hitch", "video", "gxp", "gpu:", "metrics:",
        "vulkan", "vk", "shader", "pipeline", "vfs", "save", "trophy", "fw374", "suprx",
        "DanceProcess", "movie", "fmv", "h264", "mediacodec", "root_boost", "input",
        "diag", "lifecycle", "crash", "warn", "error", "err:", "fail", "fatal", "assert",
        "abort", "p4d_loader", "p4d_run", "recompiled", "reserve", "guest address",
        "no GPU", "no window", "cannot open", "invalid", "not an ELF", "libc",
        "libfios2", "eboot", "CHEATS", "MODS", "DLC", "addcont", "patch"
    };
    for (size_t i = 0; i < sizeof(kKeys) / sizeof(kKeys[0]); i++) {
        if (perf_contains_ci(line, kKeys[i])) return 1;
    }
    return 0;
}

static void perf_log_write_ex(const char *line, int bypass_filter) {
    if (!perf_fp || !line || !*line) return;
    if (!bypass_filter && !perf_line_wanted(line)) return;
    if (!bypass_filter && perf_contains_ci(line, "metrics:") &&
        !perf_contains_ci(line, "hitch") && !perf_contains_ci(line, "warn") &&
        !perf_contains_ci(line, "err") && !perf_contains_ci(line, "underrun") &&
        (strstr(line, " 0 UR") || !strstr(line, " UR"))) {
        uint64_t now = mono_ms();
        if (last_metrics_ms != 0 && (now - last_metrics_ms) < 2000ULL) return;
        last_metrics_ms = now;
    }
    struct timeval tv;
    struct tm tm_now;
    gettimeofday(&tv, NULL);
    localtime_r(&tv.tv_sec, &tm_now);
    char ts[24];
    int tlen = snprintf(ts, sizeof(ts), "[%02d:%02d:%02d.%03d] ",
                        tm_now.tm_hour, tm_now.tm_min, tm_now.tm_sec,
                        (int)(tv.tv_usec / 1000));
    if (tlen < 0) tlen = 0;
    pthread_mutex_lock(&perf_lock);
    if (perf_fp && perf_bytes < PERF_LOG_MAX_BYTES) {
        size_t len = strlen(line);
        size_t wrote = 0;
        if (tlen > 0 && fwrite(ts, 1, (size_t)tlen, perf_fp) == (size_t)tlen) {
            wrote += (size_t)tlen;
        }
        if (fwrite(line, 1, len, perf_fp) == len && fputc('\n', perf_fp) != EOF) {
            wrote += len + 1;
            perf_bytes += wrote;
            fflush(perf_fp);
        }
    }
    pthread_mutex_unlock(&perf_lock);
}

static void perf_log_write(const char *line) {
    perf_log_write_ex(line, 0);
}

static void safe_write_str(int fd, const char *s) {
    if (fd < 0 || !s) return;
    size_t n = 0;
    while (s[n]) n++;
    if (n > 0) (void)write(fd, s, n);
}

static void safe_write_u64_dec(int fd, unsigned long long v) {
    char buf[32];
    int i = 0;
    if (v == 0) {
        buf[i++] = '0';
    } else {
        while (v > 0 && i < (int)sizeof(buf)) {
            buf[i++] = (char)('0' + (v % 10ULL));
            v /= 10ULL;
        }
    }
    char out[32];
    for (int j = 0; j < i; j++) out[j] = buf[i - 1 - j];
    (void)write(fd, out, (size_t)i);
}

static void safe_write_u64_hex(int fd, unsigned long long v) {
    static const char kHex[] = "0123456789abcdef";
    char buf[18];
    buf[0] = '0';
    buf[1] = 'x';
    for (int i = 0; i < 16; i++) {
        buf[2 + i] = kHex[(v >> ((15 - i) * 4)) & 0xFULL];
    }
    (void)write(fd, buf, 18);
}

static const char *sig_name_safe(int sig) {
    switch (sig) {
        case SIGSEGV: return "SIGSEGV";
        case SIGABRT: return "SIGABRT";
        case SIGBUS:  return "SIGBUS";
        case SIGFPE:  return "SIGFPE";
        case SIGILL:  return "SIGILL";
        default:      return "SIGNAL";
    }
}

static void capture_boot_error(const char *line) {
    if (!line || !*line) return;
    if (!perf_contains_ci(line, "p4d_loader:") &&
        !perf_contains_ci(line, "p4d_run:") &&
        !perf_contains_ci(line, "not a recompiled function") &&
        !perf_contains_ci(line, "can't reserve") &&
        !perf_contains_ci(line, "Missing user dump")) {
        return;
    }
    pthread_mutex_lock(&perf_lock);
    size_t cur = strlen(g_boot_err_buf);
    size_t cap = sizeof(g_boot_err_buf) - 1;
    if (cur < cap) {
        size_t need_nl = (cur > 0) ? 1 : 0;
        if (cur + need_nl < cap) {
            if (need_nl) g_boot_err_buf[cur++] = '\n';
            size_t avail = cap - cur;
            size_t l = strlen(line);
            if (l > avail) l = avail;
            memcpy(g_boot_err_buf + cur, line, l);
            g_boot_err_buf[cur + l] = '\0';
        }
    }
    pthread_mutex_unlock(&perf_lock);
}

static void write_last_error(const char *msg) {
    if (!g_last_err_path[0] || !msg || !*msg) return;
    int fd = open(g_last_err_path, O_WRONLY | O_CREAT | O_TRUNC, 0644);
    if (fd >= 0) {
        safe_write_str(fd, msg);
        safe_write_str(fd, "\n");
        close(fd);
    }
}

void p4d_android_on_native_crash(const char *what, void *addr) {
    if (g_crash_log_path[0]) {
        if (g_crash_prev_path[0]) (void)rename(g_crash_log_path, g_crash_prev_path);
        int fd = open(g_crash_log_path, O_WRONLY | O_CREAT | O_TRUNC, 0644);
        if (fd >= 0) {
            safe_write_str(fd, "=== PP4DAndroid NATIVE CRASH ===\nreason: ");
            safe_write_str(fd, what ? what : "unknown");
            safe_write_str(fd, "\nsi_addr: ");
            safe_write_u64_hex(fd, (unsigned long long)(uintptr_t)addr);
            safe_write_str(fd, "\npid: ");
            safe_write_u64_dec(fd, (unsigned long long)(unsigned int)getpid());
            safe_write_str(fd, "\ntid: ");
            safe_write_u64_dec(fd, (unsigned long long)syscall(SYS_gettid));
            safe_write_str(fd, "\n");
            close(fd);
        }
    }
    if (g_perf_log_path[0]) {
        int pfd = open(g_perf_log_path, O_WRONLY | O_APPEND);
        if (pfd >= 0) {
            safe_write_str(pfd, "[CRASH] native ");
            safe_write_str(pfd, what ? what : "unknown");
            safe_write_str(pfd, " addr=");
            safe_write_u64_hex(pfd, (unsigned long long)(uintptr_t)addr);
            safe_write_str(pfd, " pid=");
            safe_write_u64_dec(pfd, (unsigned long long)(unsigned int)getpid());
            safe_write_str(pfd, "\n");
            close(pfd);
        }
    }
}

static void p4d_crash_handler(int sig, siginfo_t *info, void *uctx) {
    (void)uctx;
    if (g_crash_log_path[0]) {
        if (g_crash_prev_path[0]) (void)rename(g_crash_log_path, g_crash_prev_path);
        int fd = open(g_crash_log_path, O_WRONLY | O_CREAT | O_TRUNC, 0644);
        if (fd >= 0) {
            safe_write_str(fd, "=== PP4DAndroid NATIVE CRASH ===\nsignal: ");
            safe_write_str(fd, sig_name_safe(sig));
            safe_write_str(fd, " (");
            safe_write_u64_dec(fd, (unsigned long long)(unsigned int)sig);
            safe_write_str(fd, ")\nsi_code: ");
            safe_write_u64_dec(fd, (unsigned long long)(unsigned int)(info ? info->si_code : 0));
            safe_write_str(fd, "\nsi_addr: ");
            safe_write_u64_hex(fd, (unsigned long long)(uintptr_t)(info ? info->si_addr : NULL));
            safe_write_str(fd, "\npid: ");
            safe_write_u64_dec(fd, (unsigned long long)(unsigned int)getpid());
            safe_write_str(fd, "\ntid: ");
            safe_write_u64_dec(fd, (unsigned long long)syscall(SYS_gettid));
            safe_write_str(fd, "\n");
            close(fd);
        }
    }
    if (g_perf_log_path[0]) {
        int pfd = open(g_perf_log_path, O_WRONLY | O_APPEND);
        if (pfd >= 0) {
            safe_write_str(pfd, "[CRASH] native ");
            safe_write_str(pfd, sig_name_safe(sig));
            safe_write_str(pfd, " addr=");
            safe_write_u64_hex(pfd, (unsigned long long)(uintptr_t)(info ? info->si_addr : NULL));
            safe_write_str(pfd, " pid=");
            safe_write_u64_dec(pfd, (unsigned long long)(unsigned int)getpid());
            safe_write_str(pfd, "\n");
            close(pfd);
        }
    }
    raise(sig);
}

static void install_crash_handlers(void) {
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_sigaction = p4d_crash_handler;
    sa.sa_flags = SA_SIGINFO | SA_RESETHAND;
    sigemptyset(&sa.sa_mask);
    sigaction(SIGSEGV, &sa, NULL);
    sigaction(SIGABRT, &sa, NULL);
    sigaction(SIGBUS,  &sa, NULL);
    sigaction(SIGFPE,  &sa, NULL);
    sigaction(SIGILL,  &sa, NULL);
}

P4D_API void JNICALL Java_com_pp4dandroid_xgowther2102_P4dActivity_nativeAppendLog(
    JNIEnv *env, jclass cls, jstring jtag, jstring jmsg) {
    (void)cls;
    if (!env || !jmsg) return;
    const char *tag = jtag ? (*env)->GetStringUTFChars(env, jtag, NULL) : "APP";
    const char *msg = (*env)->GetStringUTFChars(env, jmsg, NULL);
    if (msg) {
        char buf[1024];
        snprintf(buf, sizeof(buf), "[%s] %s", tag ? tag : "APP", msg);
        perf_log_write_ex(buf, 1);
    }
    if (jtag && tag) (*env)->ReleaseStringUTFChars(env, jtag, tag);
    if (msg) (*env)->ReleaseStringUTFChars(env, jmsg, msg);
}

static void *logcat_thread(void *arg) {
    (void)arg;
    char buf[1024];
    ssize_t n;
    while ((n = read(log_pipe[0], buf, sizeof(buf) - 1)) > 0) {
        buf[n] = 0;
        char *line = buf;
        while (line && *line) {
            char *nl = strchr(line, '\n');
            if (nl) *nl = 0;
            if (*line) {
                __android_log_write(ANDROID_LOG_INFO, LOG_TAG, line);
                capture_boot_error(line);
                perf_log_write(line);
            }
            line = nl ? (nl + 1) : NULL;
        }
    }
    return NULL;
}

static void start_logcat_redirect(void) {
    static int started = 0;
    if (started) return;
    started = 1;
    setvbuf(stdout, NULL, _IOLBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);
    if (pipe(log_pipe) == 0) {
        dup2(log_pipe[1], STDOUT_FILENO);
        dup2(log_pipe[1], STDERR_FILENO);
        pthread_t th;
        pthread_create(&th, NULL, logcat_thread, NULL);
        pthread_detach(th);
    }
}

static int file_exists(const char *path) {
    struct stat st;
    return path && stat(path, &st) == 0;
}

P4D_API jstring JNICALL Java_com_pp4dandroid_xgowther2102_P4dActivity_nativeGetDebugText(JNIEnv *env, jclass cls) {
    (void)cls;
    double fps = 0.0;
    uint32_t ams = 0, ur = 0;
    metrics_get_debug_stats(&fps, &ams, &ur);
    char buf[96];
    snprintf(buf, sizeof(buf), "%.1f FPS | %ums | %u UR", fps, ams, ur);
    return (*env)->NewStringUTF(env, buf);
}

P4D_API int SDL_main(int argc, char *argv[]) {
    start_logcat_redirect();
    setenv("RECOMP_METRICS", "1", 0);
    setenv("RECOMP_HITCH_LOG", "45", 0);
    const char *base = (argc > 1 && argv[1] && argv[1][0]) ? argv[1] : "/sdcard/PP4DAndroid";
    LOGI("PP4DAndroid starting (base=%s)", base);

    char game_dir[1024], fw_dir[1024], save_dir[1024], cache_dir[1024], ini_path[1152], perf_path[1152], prev_path[1152], probe[1152];
    snprintf(game_dir, sizeof(game_dir), "%s/PCSE00764", base);
    snprintf(fw_dir, sizeof(fw_dir), "%s/fw374", base);
    snprintf(save_dir, sizeof(save_dir), "%s/save", base);
    snprintf(cache_dir, sizeof(cache_dir), "%s/shader_cache", base);
    snprintf(ini_path, sizeof(ini_path), "%s/pp4d.ini", base);
    snprintf(perf_path, sizeof(perf_path), "%s/pp4d_perf.log", base);
    snprintf(prev_path, sizeof(prev_path), "%s/pp4d_perf.prev.log", base);
    snprintf(g_perf_log_path, sizeof(g_perf_log_path), "%s", perf_path);
    snprintf(g_crash_log_path, sizeof(g_crash_log_path), "%s/pp4d_crash.log", base);
    snprintf(g_crash_prev_path, sizeof(g_crash_prev_path), "%s/pp4d_crash.prev.log", base);
    snprintf(g_last_err_path, sizeof(g_last_err_path), "%s/pp4d_last_error.txt", base);
    unlink(g_last_err_path);
    pthread_mutex_lock(&perf_lock);
    g_boot_err_buf[0] = '\0';
    pthread_mutex_unlock(&perf_lock);

    mkdir(base, 0755);
    mkdir(save_dir, 0755);
    mkdir(cache_dir, 0755);
    pthread_mutex_lock(&perf_lock);
    if (!perf_fp) {
        struct stat st;
        if (stat(perf_path, &st) == 0 && st.st_size > 0) {
            (void)rename(perf_path, prev_path);
        }
        perf_fp = fopen(perf_path, "w");
        perf_bytes = 0;
        last_metrics_ms = 0;
        if (perf_fp) {
            time_t now_sec = time(NULL);
            struct tm tm_now;
            localtime_r(&now_sec, &tm_now);
            int hdr = fprintf(perf_fp, "=== PP4DAndroid Session Log (%04d-%02d-%02d %02d:%02d:%02d) ===\n",
                              tm_now.tm_year + 1900, tm_now.tm_mon + 1, tm_now.tm_mday,
                              tm_now.tm_hour, tm_now.tm_min, tm_now.tm_sec);
            if (hdr > 0) perf_bytes += (size_t)hdr;
            fflush(perf_fp);
        }
    }
    pthread_mutex_unlock(&perf_lock);
    install_crash_handlers();
    {
        char start_msg[1200];
        snprintf(start_msg, sizeof(start_msg), "[PP4D] Session start base=%s", base);
        perf_log_write_ex(start_msg, 1);
    }
    chdir(base);
    settings_load(ini_path);
    setenv("RECOMP_SHADER_CACHE", cache_dir, 0);

    snprintf(probe, sizeof(probe), "%s/eboot.bin", game_dir);
    if (!file_exists(probe)) {
        const char *fb = "/sdcard/PP4DAndroid/PCSE00764";
        snprintf(probe, sizeof(probe), "%s/eboot.bin", fb);
        if (file_exists(probe)) snprintf(game_dir, sizeof(game_dir), "%s", fb);
    }

    snprintf(probe, sizeof(probe), "%s/libgxm_es4.suprx.elf", fw_dir);
    if (!file_exists(probe)) {
        const char *fb = "/sdcard/PP4DAndroid/fw374";
        snprintf(probe, sizeof(probe), "%s/libgxm_es4.suprx.elf", fb);
        if (file_exists(probe)) snprintf(fw_dir, sizeof(fw_dir), "%s", fb);
    }

    snprintf(probe, sizeof(probe), "%s/eboot.bin", game_dir);
    int has_game = file_exists(probe);
    if (!has_game) {
        snprintf(probe, sizeof(probe), "%s/patch/PCSE00764/eboot.bin", base);
        has_game = file_exists(probe);
    }
    snprintf(probe, sizeof(probe), "%s/libgxm_es4.suprx.elf", fw_dir);
    int has_gxm = file_exists(probe);
    snprintf(probe, sizeof(probe), "%s/libgpu_es4.suprx.elf", fw_dir);
    int has_gpu = file_exists(probe);

    if (!has_game || !has_gxm || !has_gpu) {
        char miss_msg[512];
        snprintf(miss_msg, sizeof(miss_msg),
                 "Missing user dump files (has_game=%d has_gxm=%d has_gpu=%d). Expected game_dir=%s fw_dir=%s",
                 has_game, has_gxm, has_gpu, game_dir, fw_dir);
        LOGE("%s", miss_msg);
        perf_log_write_ex(miss_msg, 1);
        write_last_error(miss_msg);
        return 1;
    }

    LOGI("Paths ready: game_dir=%s fw_dir=%s save_dir=%s", game_dir, fw_dir, save_dir);
    P4dConfig cfg;
    memset(&cfg, 0, sizeof(cfg));
    cfg.game_dir = game_dir;
    cfg.fw_dir = fw_dir;
    cfg.save_dir = save_dir;
    const char *fr = getenv("RECOMP_FRAME_RATE");
    cfg.target_fps = (fr && *fr) ? atoi(fr) : settings_int("frame_rate", 60);
    if (cfg.target_fps != 30 && cfg.target_fps != 60) cfg.target_fps = 60;
    const char *m30 = getenv("RECOMP_MOVIE_30");
    cfg.movie_30 = (m30 && *m30) ? (atoi(m30) != 0) : settings_int("movie_30", 1);
    LOGI("Config loaded: fps=%d movie_30=%d ini=%s", cfg.target_fps, cfg.movie_30, ini_path);
    p4d_cheats_init_from_env();
    cfg.headless = 0;
    int rc = p4d_run(&cfg);
    if (rc != 0) {
        fflush(stdout);
        fflush(stderr);
        usleep(120000);
        char fail_buf[512];
        pthread_mutex_lock(&perf_lock);
        if (g_boot_err_buf[0]) {
            snprintf(fail_buf, sizeof(fail_buf), "%s", g_boot_err_buf);
        } else {
            snprintf(fail_buf, sizeof(fail_buf),
                     "El motor termin\xC3\xB3 al iniciar (rc=%d). Revisa pp4d_perf.log.", rc);
        }
        pthread_mutex_unlock(&perf_lock);
        write_last_error(fail_buf);
        char fmsg[96];
        snprintf(fmsg, sizeof(fmsg), "[PP4D] Session failed rc=%d", rc);
        perf_log_write_ex(fmsg, 1);
    }
    return rc;
}
