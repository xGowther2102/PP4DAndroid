#include "p4d_vfs.h"
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>

#ifdef _WIN32
#include <direct.h>
#define P4D_MKDIR(p) _mkdir(p)
#else
#define P4D_MKDIR(p) mkdir(p, 0755)
#endif

static char g_app0[1024];
static char g_patch[1024];
static char g_addcont[1024];
static char g_root[1024];
static int g_init;

static void norm_dir(const char *src, char *dst, size_t dst_sz) {
    if (!src || !*src) { dst[0] = 0; return; }
    size_t n = strlen(src);
    if (n >= dst_sz) n = dst_sz - 1;
    for (size_t i = 0; i < n; i++) dst[i] = (src[i] == '\\') ? '/' : src[i];
    dst[n] = 0;
    while (n > 1 && dst[n - 1] == '/') {
        if (n == 3 && dst[1] == ':') break; /* keep C:/ */
        dst[--n] = 0;
    }
}

static void mkdir_p(const char *path) {
    char tmp[1152];
    snprintf(tmp, sizeof(tmp), "%s", path);
    for (char *p = tmp + 1; *p; p++) {
        if (*p == '/') {
            if (p == tmp + 2 && tmp[1] == ':') continue;
            *p = 0;
            P4D_MKDIR(tmp);
            *p = '/';
        }
    }
    P4D_MKDIR(tmp);
}

void p4d_vfs_init(const char *game_dir, const char *save_dir) {
    norm_dir(game_dir, g_app0, sizeof(g_app0));
    norm_dir(save_dir, g_root, sizeof(g_root));
    g_patch[0] = 0;
    g_addcont[0] = 0;
    if (g_app0[0]) {
        char parent[1024];
        snprintf(parent, sizeof(parent), "%s", g_app0);
        char *sl = strrchr(parent, '/');
        if (sl && sl != parent) {
            *sl = 0;
            snprintf(g_patch, sizeof(g_patch), "%s/patch/PCSE00764", parent);
            snprintf(g_addcont, sizeof(g_addcont), "%s/addcont/PCSE00764", parent);
        }
    }
    if (g_root[0]) {
        char sub[1200];
        mkdir_p(g_root);
        snprintf(sub, sizeof(sub), "%s/savedata0", g_root); mkdir_p(sub);
        snprintf(sub, sizeof(sub), "%s/user00", g_root);    mkdir_p(sub);
        snprintf(sub, sizeof(sub), "%s/addcont0", g_root);  mkdir_p(sub);
    }
    g_init = 1;
}

const char *p4d_vfs_app0(void) { return g_init && g_app0[0] ? g_app0 : NULL; }
const char *p4d_vfs_root(void) { return g_init && g_root[0] ? g_root : NULL; }

const char *p4d_vfs_resolve(const char *p, char *out, size_t out_sz) {
    const char *app0 = p4d_vfs_app0();
    const char *root = p4d_vfs_root();
    if (!app0) app0 = "app0";
    if (!root) root = "fs";

    if (*p != '/' && !strchr(p, ':')) {
        snprintf(out, out_sz, "%s/%s", app0, p);
        return out;
    }
    while (*p == '/') p++;
    const char *colon = strchr(p, ':');
    const char *slash = strchr(p, '/');
    int dl = colon && (!slash || colon < slash) ? (int)(colon - p) : (slash ? (int)(slash - p) : (int)strlen(p));
    const char *rest = p + dl;
    if (*rest == ':' || *rest == '/') rest++;
    while (*rest == '/') rest++;

    if (dl == 4 && strncmp(p, "app0", 4) == 0) {
        if (g_patch[0]) {
            char cand[1200];
            struct stat st;
            snprintf(cand, sizeof(cand), "%s/%s", g_patch, rest);
            if (stat(cand, &st) == 0) {
                snprintf(out, out_sz, "%s", cand);
                return out;
            }
        }
        snprintf(out, out_sz, "%s/%s", app0, rest);
    } else if (dl == 8 && strncmp(p, "addcont0", 8) == 0) {
        char cand[1200];
        struct stat st;
        if (g_addcont[0]) {
            snprintf(cand, sizeof(cand), "%s/%s", g_addcont, rest);
            if (stat(cand, &st) == 0) { snprintf(out, out_sz, "%s", cand); return out; }
        }
        snprintf(cand, sizeof(cand), "%s/addcont0/%s", app0, rest);
        if (stat(cand, &st) == 0) { snprintf(out, out_sz, "%s", cand); return out; }
        snprintf(cand, sizeof(cand), "%s/addcont0/%s", root, rest);
        if (stat(cand, &st) == 0) { snprintf(out, out_sz, "%s", cand); return out; }
        if (g_addcont[0] && stat(g_addcont, &st) == 0) snprintf(out, out_sz, "%s/%s", g_addcont, rest);
        else snprintf(out, out_sz, "%s/addcont0/%s", root, rest);
    } else if (colon && (!slash || colon < slash)) {
        snprintf(out, out_sz, "%s/%.*s/%s", root, dl, p, rest);
    } else {
        snprintf(out, out_sz, "%s/%s", root, p);
    }
    return out;
}
