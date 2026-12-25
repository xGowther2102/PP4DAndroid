#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include "mods.h"
#include "p4d_version.h"

extern uint32_t guest_alloc(uint32_t size, uint32_t align);
extern GuestFn guest_lookup(uint32_t a);

typedef struct ModStrEntry {
    char *orig;
    char *trans;
    uint32_t orig_len;
    uint32_t trans_len;
    uint32_t guest_va;
    struct ModStrEntry *next;
} ModStrEntry;

#define MOD_HASH_BUCKETS 2048u
#define MOD_ALERT_COUNT 28u

static pthread_once_t g_str_once = PTHREAD_ONCE_INIT;
static pthread_mutex_t g_str_lock = PTHREAD_MUTEX_INITIALIZER;
static ModStrEntry *g_buckets[MOD_HASH_BUCKETS];
static uint32_t g_entry_count = 0;
static uint8_t *g_alert_bytes[MOD_ALERT_COUNT];
static uint32_t g_alert_lens[MOD_ALERT_COUNT];
static uint32_t g_alert_count = 0;

static uint32_t fnv1a(const char *s, size_t n) {
    uint32_t h = 2166136261u;
    for (size_t i = 0; i < n; i++) {
        h ^= (uint8_t)s[i];
        h *= 16777619u;
    }
    return h;
}

static int file_readable(const char *path) {
    if (!path || !*path) return 0;
    struct stat st;
    return stat(path, &st) == 0 && S_ISREG(st.st_mode) && st.st_size > 0;
}

const char *p4d_mods_cpk_path(void) {
    static int checked = 0;
    static const char *cached = NULL;
    if (!checked) {
        const char *env = getenv("RECOMP_MOD_CPK");
        if (env && file_readable(env)) cached = env;
        checked = 1;
    }
    return cached;
}

static char *unescape_tsv(const char *src, size_t len, uint32_t *out_len) {
    char *dst = (char *)malloc(len + 1);
    if (!dst) {
        if (out_len) *out_len = 0;
        return NULL;
    }
    size_t j = 0;
    for (size_t i = 0; i < len; i++) {
        if (src[i] == '\\' && i + 1 < len) {
            char n = src[i + 1];
            if (n == 'n') { dst[j++] = '\n'; i++; continue; }
            if (n == 'r') { dst[j++] = '\r'; i++; continue; }
            if (n == 't') { dst[j++] = '\t'; i++; continue; }
            if (n == '\\') { dst[j++] = '\\'; i++; continue; }
        }
        dst[j++] = src[i];
    }
    dst[j] = '\0';
    if (out_len) *out_len = (uint32_t)j;
    return dst;
}

static void insert_str_entry(char *orig, uint32_t orig_len, char *trans, uint32_t trans_len) {
    uint32_t b = fnv1a(orig, orig_len) & (MOD_HASH_BUCKETS - 1u);
    for (ModStrEntry *e = g_buckets[b]; e; e = e->next) {
        if (e->orig_len == orig_len && memcmp(e->orig, orig, orig_len) == 0) {
            free(e->trans);
            free(orig);
            e->trans = trans;
            e->trans_len = trans_len;
            e->guest_va = 0;
            return;
        }
    }
    ModStrEntry *e = (ModStrEntry *)calloc(1, sizeof(*e));
    if (!e) { free(orig); free(trans); return; }
    e->orig = orig;
    e->trans = trans;
    e->orig_len = orig_len;
    e->trans_len = trans_len;
    e->guest_va = 0;
    e->next = g_buckets[b];
    g_buckets[b] = e;
    g_entry_count++;
}

static int hex_val(char ch) {
    if (ch >= '0' && ch <= '9') return ch - '0';
    if (ch >= 'a' && ch <= 'f') return 10 + (ch - 'a');
    if (ch >= 'A' && ch <= 'F') return 10 + (ch - 'A');
    return -1;
}

static void insert_alert_entry(uint32_t idx, const char *hex, size_t hex_len) {
    if (idx >= MOD_ALERT_COUNT || hex_len < 2 || (hex_len & 1u) != 0) return;
    uint32_t blen = (uint32_t)(hex_len / 2u);
    uint8_t *buf = (uint8_t *)malloc(blen + 1u);
    if (!buf) return;
    for (uint32_t i = 0; i < blen; i++) {
        int hi = hex_val(hex[i * 2u]);
        int lo = hex_val(hex[i * 2u + 1u]);
        if (hi < 0 || lo < 0) {
            free(buf);
            return;
        }
        buf[i] = (uint8_t)((hi << 4) | lo);
    }
    buf[blen] = 0u;
    if (!g_alert_bytes[idx]) g_alert_count++;
    else free(g_alert_bytes[idx]);
    g_alert_bytes[idx] = buf;
    g_alert_lens[idx] = blen;
}

static void load_strings_once(void) {
    const char *path = getenv("RECOMP_MOD_STRINGS");
    if (!path || !file_readable(path)) return;
    FILE *f = fopen(path, "rb");
    if (!f) return;

    char line[4096];
    while (fgets(line, (int)sizeof(line), f)) {
        size_t len = strlen(line);
        while (len > 0 && (line[len - 1] == '\n' || line[len - 1] == '\r')) line[--len] = '\0';
        if (len == 0 || line[0] == '#') continue;
        char *tab = (char *)memchr(line, '\t', len);
        if (!tab) continue;
        size_t olen = (size_t)(tab - line);
        char *tstart = tab + 1;
        size_t tlen = len - olen - 1;
        if (olen == 0) continue;
        if (olen == 9 && memcmp(line, "@alert:", 7) == 0 &&
            line[7] >= '0' && line[7] <= '9' && line[8] >= '0' && line[8] <= '9') {
            uint32_t idx = (uint32_t)((line[7] - '0') * 10 + (line[8] - '0'));
            insert_alert_entry(idx, tstart, tlen);
            continue;
        }
        uint32_t u_olen = 0, u_tlen = 0;
        char *orig = unescape_tsv(line, olen, &u_olen);
        char *trans = unescape_tsv(tstart, tlen, &u_tlen);
        if (!orig || !trans) { free(orig); free(trans); continue; }
        insert_str_entry(orig, u_olen, trans, u_tlen);
    }
    fclose(f);
    fprintf(stderr, "[MODS] Loaded %u eboot string translations and %u alert overrides from %s\n",
            g_entry_count, g_alert_count, path);
}

static void patch_eboot_alerts_once(void) {
    static int patched = 0;
    if (patched || g_alert_count == 0) return;
    const P4dVersionAddrs *va_cfg = p4d_version_addrs();
    if (RD32(va_cfg->alert_tbl) != va_cfg->alert_sig0 ||
        RD32(va_cfg->alert_tbl + 4u) != 2u ||
        RD32(va_cfg->alert_tbl + 27u * 8u) != va_cfg->alert_sig27) {
        fprintf(stderr, "[MODS] Alert table signature mismatch at %08x (got %08x/%u/%08x), skipping\n",
                va_cfg->alert_tbl, RD32(va_cfg->alert_tbl), RD32(va_cfg->alert_tbl + 4u),
                RD32(va_cfg->alert_tbl + 27u * 8u));
        return;
    }
    uint32_t n_patched = 0;
    for (uint32_t i = 0; i < MOD_ALERT_COUNT; i++) {
        if (!g_alert_bytes[i]) continue;
        uint32_t va = guest_alloc(g_alert_lens[i] + 1u, 16u);
        memcpy(G(va), g_alert_bytes[i], g_alert_lens[i] + 1u);
        WR32(va_cfg->alert_tbl + i * 8u, va);
        n_patched++;
    }
    patched = 1;
    fprintf(stderr, "[MODS] Patched %u/%u in-game alert dialogs\n", n_patched, MOD_ALERT_COUNT);
}

static int mods_active(void) {
    pthread_once(&g_str_once, load_strings_once);
    return p4d_mods_cpk_path() != NULL || g_entry_count > 0 || g_alert_count > 0;
}

void p4d_mods_bind_cpk(Cpu *c) {
    pthread_once(&g_str_once, load_strings_once);
    patch_eboot_alerts_once();
    const char *cpk = p4d_mods_cpk_path();
    if (!cpk) return;

    uint32_t save_r[16];
    memcpy(save_r, c->r, sizeof(save_r));
    uint32_t sn = c->n, sz = c->z, sc = c->c, sv = c->v, sstop = c->stop;

    static const char vpath[] = "app0:/mods_merged.cpk";
    uint32_t path_va = guest_alloc((uint32_t)sizeof(vpath) + 8u, 16u);
    memcpy(G(path_va), vpath, sizeof(vpath));

    c->r[0] = path_va;
    c->r[1] = 0;
    c->r[2] = 0;
    c->r[3] = 0;
    c->stop = 0;
    GuestFn bind_fn = guest_lookup(p4d_version_addrs()->bind_cpk_fn);
    if (bind_fn) bind_fn(c);
    uint32_t bind_id = c->r[0];

    fprintf(stderr, "[MODS] CriFsBinder_BindCpk(%s) -> bind_id=%u\n", cpk, bind_id);

    memcpy(c->r, save_r, sizeof(save_r));
    c->n = sn; c->z = sz; c->c = sc; c->v = sv; c->stop = sstop;
}

void p4d_mods_translate_eboot(Cpu *c) {
    pthread_once(&g_str_once, load_strings_once);
    if (g_entry_count == 0 || c->r[0] == 0) return;

    const char *src = (const char *)G(c->r[0]);
    if (!src || !*src) return;
    size_t slen = strnlen(src, 1024);
    if (slen == 0 || slen >= 1024) return;

    uint32_t b = fnv1a(src, slen) & (MOD_HASH_BUCKETS - 1u);
    for (ModStrEntry *e = g_buckets[b]; e; e = e->next) {
        if (e->orig_len == (uint32_t)slen && memcmp(e->orig, src, slen) == 0) {
            if (e->guest_va == 0) {
                pthread_mutex_lock(&g_str_lock);
                if (e->guest_va == 0) {
                    uint32_t va = guest_alloc(e->trans_len + 1u, 16u);
                    memcpy(G(va), e->trans, e->trans_len + 1u);
                    e->guest_va = va;
                }
                pthread_mutex_unlock(&g_str_lock);
            }
            c->r[0] = e->guest_va;
            return;
        }
    }
}

int p4d_mods_lookup_es_utf8(Cpu *c) {
    if (!mods_active() || c->r[0] == 0) return 0;
    uint8_t b0 = RD8(c->r[0]);
    if (b0 != 0xC3u && b0 != 0xC2u) return 0;
    uint8_t b1 = RD8(c->r[0] + 1u);
    uint32_t code = 0;

    if (b0 == 0xC3u) {
        switch (b1) {
            case 0xA1u: code = 0x8384u; break; /* á */
            case 0xA9u: code = 0x8385u; break; /* é */
            case 0xADu: code = 0x8386u; break; /* í */
            case 0xB3u: code = 0x8387u; break; /* ó */
            case 0xBAu: code = 0x8388u; break; /* ú */
            case 0xBCu: code = 0x8389u; break; /* ü */
            case 0xB1u: code = 0x838Au; break; /* ñ */
            case 0x81u: code = 0x838Bu; break; /* Á */
            case 0x89u: code = 0x838Cu; break; /* É */
            case 0x8Du: code = 0x838Du; break; /* Í */
            case 0x93u: code = 0x838Eu; break; /* Ó */
            case 0x9Au: code = 0x838Fu; break; /* Ú */
            case 0x9Cu: code = 0x8390u; break; /* Ü */
            case 0x91u: code = 0x8391u; break; /* Ñ */
            default: return 0;
        }
    } else {
        switch (b1) {
            case 0xBFu: code = 0x8392u; break; /* ¿ */
            case 0xA1u: code = 0x8393u; break; /* ¡ */
            default: return 0;
        }
    }

    if (c->r[1]) WR32(c->r[1], 2u);
    c->r[0] = code;
    return 1;
}
