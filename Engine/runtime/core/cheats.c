#include <math.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "cheats.h"
#include "p4d_version.h"

extern uint8_t *recomp_mem;
extern int guest_mem_ranges(uint32_t lo[], uint32_t hi[], int max);
extern GuestFn guest_lookup(uint32_t a);

static pthread_mutex_t g_cheat_lock = PTHREAD_MUTEX_INITIALIZER;
static P4dCheatConfig g_cfg = {0};
static int g_in_gameplay = 0;
static int g_timing_saved = 0;
static int g_timing_applied = -1;
static float g_orig_timing[96];

static uint32_t g_last_speed_mns = 0;
static float g_base_speed = 0.0f;
static int g_last_speed_mode = 0;

static int cheat_addr_valid(uint32_t addr, uint32_t len) {
    if (!recomp_mem || !len || addr + len < addr) return 0;
    uint32_t lo[64], hi[64];
    int n = guest_mem_ranges(lo, hi, 64);
    uint32_t end = addr + len;
    for (int i = 0; i < n; i++) {
        if (addr >= lo[i] && end <= hi[i]) return 1;
    }
    return 0;
}

static uint32_t c_rd32(uint32_t va) {
    uint32_t v = 0;
    memcpy(&v, recomp_mem + va, 4);
    return v;
}

static float c_rdf(uint32_t va) {
    float v = 0.0f;
    memcpy(&v, recomp_mem + va, 4);
    return v;
}

static void c_wr32(uint32_t va, uint32_t v) {
    memcpy(recomp_mem + va, &v, 4);
}

static void c_wrf(uint32_t va, float v) {
    memcpy(recomp_mem + va, &v, 4);
}

static void set_bit_u8(uint32_t base, uint32_t bit_idx) {
    uint32_t addr = base + (bit_idx >> 3);
    if (!cheat_addr_valid(addr, 1u)) return;
    recomp_mem[addr] |= (uint8_t)(1u << (bit_idx & 7u));
}

static int env_int(const char *name, int def) {
    const char *e = getenv(name);
    return (e && *e) ? atoi(e) : def;
}

void p4d_cheats_init_from_env(void) {
    P4dCheatConfig cfg;
    memset(&cfg, 0, sizeof(cfg));
    cfg.fix_menu_30   = env_int("RECOMP_FIX_MENU_30", 0) != 0;
    cfg.nofail        = env_int("RECOMP_CHEAT_NOFAIL", 0) != 0;
    cfg.max_hype      = env_int("RECOMP_CHEAT_MAX_HYPE", 0) != 0;
    cfg.auto_fever    = env_int("RECOMP_CHEAT_FEVER", 0) != 0;
    cfg.good_combo    = env_int("RECOMP_CHEAT_GOOD_COMBO", 0) != 0;
    cfg.all_perfect   = env_int("RECOMP_CHEAT_ALL_PERFECT", 0) != 0;
    cfg.timing_mode   = env_int("RECOMP_CHEAT_TIMING", 0);
    cfg.note_speed    = env_int("RECOMP_CHEAT_NOTE_SPEED", 0);
    cfg.note_vis      = env_int("RECOMP_CHEAT_NOTE_VIS", 0);
    cfg.hide_game_hud = env_int("RECOMP_CHEAT_HIDE_HUD", 0) != 0;
    cfg.debug_menu    = env_int("RECOMP_CHEAT_DEBUG_MENU", 0) != 0;
    p4d_cheats_set_config(&cfg);
    fprintf(stderr, "[CHEATS] init fix30=%d nofail=%d hype=%d fever=%d gcombo=%d allperf=%d timing=%d speed=%d vis=%d hidehud=%d dbg=%d\n",
            cfg.fix_menu_30, cfg.nofail, cfg.max_hype, cfg.auto_fever, cfg.good_combo,
            cfg.all_perfect, cfg.timing_mode, cfg.note_speed, cfg.note_vis, cfg.hide_game_hud, cfg.debug_menu);
}

void p4d_cheats_set_config(const P4dCheatConfig *cfg) {
    if (!cfg) return;
    pthread_mutex_lock(&g_cheat_lock);
    g_cfg = *cfg;
    if (g_cfg.timing_mode < 0 || g_cfg.timing_mode > 3) g_cfg.timing_mode = 0;
    if (g_cfg.note_speed < 0 || g_cfg.note_speed > 4) g_cfg.note_speed = 0;
    if (g_cfg.note_vis < 0 || g_cfg.note_vis > 3) g_cfg.note_vis = 0;
    g_timing_applied = -1;
    pthread_mutex_unlock(&g_cheat_lock);
}

int p4d_cheats_probe_gameplay(uint32_t *out_dp, uint32_t *out_mns) {
    if (out_dp) *out_dp = 0;
    if (out_mns) *out_mns = 0;
    const uint32_t head_va = p4d_version_addrs()->process_mgr_head;
    if (!cheat_addr_valid(head_va, 4u)) return 0;

    uint32_t node = c_rd32(head_va);
    for (int steps = 0; steps < 128 && node != 0; steps++) {
        if ((node & 3u) != 0 || !cheat_addr_valid(node, 0x1cu)) break;
        uint32_t meta = c_rd32(node + 0x0cu);
        uint32_t next = c_rd32(node + 0x10u);
        if (meta && (meta & 3u) == 0 && cheat_addr_valid(meta, 0x18u)) {
            uint32_t name_va = c_rd32(meta + 0x14u);
            if (name_va && cheat_addr_valid(name_va, 13u) &&
                memcmp(recomp_mem + name_va, "DanceProcess", 13) == 0) {
                uint32_t dp = c_rd32(node + 0x08u);
                if (dp && (dp & 3u) == 0 && cheat_addr_valid(dp, 0x1dc0u > 0 ? 0x1d8u : 0x1c4u)) {
                    uint32_t st = c_rd32(dp);
                    uint8_t replay = recomp_mem[dp + 0xefu];
                    uint32_t mns_node = c_rd32(dp + 0x1c0u);
                    uint32_t mns = 0;
                    uint32_t mns_flags = 0;
                    if (mns_node && (mns_node & 3u) == 0 && cheat_addr_valid(mns_node, 12u)) {
                        mns = c_rd32(mns_node + 8u);
                        if (mns && (mns & 3u) == 0 && cheat_addr_valid(mns, 8u)) {
                            mns_flags = c_rd32(mns + 4u);
                        } else {
                            mns = 0;
                        }
                    }
                    if (out_dp) *out_dp = dp;
                    if (out_mns) *out_mns = mns;
                    return (st == 11u && replay == 0u && (mns_flags & 0x202u) == 0u) ? 1 : 0;
                }
                break;
            }
        }
        node = next;
    }
    return 0;
}

static void apply_timing_table(int mode) {
    const uint32_t tbl_va = p4d_version_addrs()->timing_tbl;
    if (!cheat_addr_valid(tbl_va, 96u * 4u)) return;
    if (!g_timing_saved) {
        memcpy(g_orig_timing, recomp_mem + tbl_va, sizeof(g_orig_timing));
        g_timing_saved = 1;
    }
    if (g_timing_applied == mode) return;

    float cur[96];
    memcpy(cur, g_orig_timing, sizeof(cur));
    if (mode == 1) {
        /* Symmetric: equalize Perfect/Great late windows to match |early| */
        for (int m = 0; m < 4; m++) {
            for (int tier = 0; tier <= 1; tier++) {
                for (int nt = 0; nt < 3; nt++) {
                    int idx = m * 24 + tier * 6 + nt * 2;
                    float e = cur[idx], l = cur[idx + 1];
                    if (e < 0.0f && fabsf(e) > l) cur[idx + 1] = fabsf(e);
                }
            }
        }
    } else if (mode == 2) {
        /* Easy / Touch: +50% on tiers 0..2, plus symmetric Perfect */
        for (int m = 0; m < 4; m++) {
            for (int tier = 0; tier <= 2; tier++) {
                for (int nt = 0; nt < 3; nt++) {
                    int idx = m * 24 + tier * 6 + nt * 2;
                    float e = cur[idx] * 1.5f;
                    float l = cur[idx + 1] * 1.5f;
                    if (tier == 0 && e < 0.0f && fabsf(e) > l) l = fabsf(e);
                    cur[idx] = e;
                    cur[idx + 1] = l;
                }
            }
        }
    } else if (mode == 3) {
        /* Strict: -25% on tiers 0..1 */
        for (int m = 0; m < 4; m++) {
            for (int tier = 0; tier <= 1; tier++) {
                for (int nt = 0; nt < 3; nt++) {
                    int idx = m * 24 + tier * 6 + nt * 2;
                    cur[idx] *= 0.75f;
                    cur[idx + 1] *= 0.75f;
                }
            }
        }
    }
    memcpy(recomp_mem + tbl_va, cur, sizeof(cur));
    g_timing_applied = mode;
}

void p4d_cheats_tick(void) {
    P4dCheatConfig cfg;
    pthread_mutex_lock(&g_cheat_lock);
    cfg = g_cfg;
    pthread_mutex_unlock(&g_cheat_lock);

    uint32_t dp = 0, mns = 0;
    int in_gp = p4d_cheats_probe_gameplay(&dp, &mns);
    __atomic_store_n(&g_in_gameplay, in_gp, __ATOMIC_RELAXED);

    apply_timing_table(cfg.timing_mode);

    if (!in_gp || !mns || !cheat_addr_valid(mns, 0x2c0u)) {
        if (!in_gp) { g_last_speed_mns = 0; g_base_speed = 0.0f; g_last_speed_mode = 0; }
        return;
    }

    uint32_t mods = c_rd32(mns + 0x1f0u);
    uint32_t orig_mods = mods;
    if (cfg.nofail)     mods |= 0x02u;
    if (cfg.auto_fever) mods |= 0x20u;
    if (cfg.good_combo) mods |= 0x40u;

    if (cfg.note_vis > 0) {
        mods &= ~0x00190000u;
        if (cfg.note_vis == 1)      mods |= 0x00010000u; /* Hidden */
        else if (cfg.note_vis == 2) mods |= 0x00080000u; /* Sudden */
        else if (cfg.note_vis == 3) mods |= 0x00100000u; /* Fade */
    }
    if (mods != orig_mods) c_wr32(mns + 0x1f0u, mods);

    if (cfg.max_hype) {
        c_wrf(mns + 0x288u, 1.0f);
    }
    if (cfg.auto_fever) {
        uint32_t rings = c_rd32(mns + 0x260u);
        if (rings < 3u) c_wr32(mns + 0x260u, 3u);
    }

    /* Note speed multiplier (smaller mns+0x1e0 = faster notes; no audio/judge desync) */
    if (mns != g_last_speed_mns) {
        g_last_speed_mns = mns;
        g_base_speed = c_rdf(mns + 0x1e0u);
        g_last_speed_mode = 0;
    }
    if (g_base_speed > 0.05f && g_base_speed < 20.0f && cfg.note_speed != g_last_speed_mode) {
        static const float mults[5] = { 1.0f, 0.75f, 1.25f, 1.50f, 2.00f };
        c_wrf(mns + 0x1e0u, g_base_speed / mults[cfg.note_speed]);
        g_last_speed_mode = cfg.note_speed;
    }

    /* Hide native game HUD (danceUIfield) */
    if (dp && cheat_addr_valid(dp + 0x1d4u, 4u)) {
        uint32_t ui_node = c_rd32(dp + 0x1d4u);
        if (ui_node && (ui_node & 3u) == 0 && cheat_addr_valid(ui_node, 12u)) {
            uint32_t ui_data = c_rd32(ui_node + 8u);
            if (ui_data && (ui_data & 3u) == 0 && cheat_addr_valid(ui_data, 8u)) {
                uint32_t uf = c_rd32(ui_data + 4u);
                if (cfg.hide_game_hud) uf |= 0x04u;
                else uf &= ~0x04u;
                c_wr32(ui_data + 4u, uf);
            }
        }
    }
}

int p4d_cheats_should_drop_30(void) {
    int fix30;
    pthread_mutex_lock(&g_cheat_lock);
    fix30 = g_cfg.fix_menu_30;
    pthread_mutex_unlock(&g_cheat_lock);
    if (!fix30) return 0;
    return __atomic_load_n(&g_in_gameplay, __ATOMIC_RELAXED) == 0;
}

void p4d_cheats_hook_judge(Cpu *c) {
    if (!c) return;
    if (!g_cfg.all_perfect) return;
    /* Entry of fn_810b3ea2(r0, r1, r2): r0==1 is note judgment, r1&0xffff = 1..4 (1=Perfect) */
    if (c->r[0] == 1u) {
        uint32_t j = c->r[1] & 0xffffu;
        if (j >= 2u && j <= 4u) {
            c->r[1] = (c->r[1] & 0xffff0000u) | 1u;
        }
    }
}

int p4d_cheats_hook_debug_menu(Cpu *c) {
    if (!c || !g_cfg.debug_menu) return 0;
    const P4dVersionAddrs *va = p4d_version_addrs();
    if (cheat_addr_valid(va->debug_menu_flag, 4u)) {
        c_wr32(va->debug_menu_flag, 1u); /* mark DEBUG MENU visible */
    }
    GuestFn fn = guest_lookup(va->debug_menu_fn);
    if (fn) fn(c);
    return 1;
}

int p4d_cheats_apply_save_action(int action) {
    const P4dVersionAddrs *va = p4d_version_addrs();
    /* Verify mirror pointers before touching system.bin in BSS */
    if (!cheat_addr_valid(va->save_sys_ptr, 4u) || !cheat_addr_valid(va->save_money_ptr, 4u)) return -1;
    if (c_rd32(va->save_sys_ptr) != va->save_sys_base || c_rd32(va->save_money_ptr) != va->save_money_base) return -1;
    if (!cheat_addr_valid(va->save_sys_base, 0x00800u)) return -1;

    if (action == 1) {
        /* +1,000,000 P$ (cap 99,999,999) + total earned */
        uint32_t cur = c_rd32(va->save_money_base + 8u);
        uint32_t tot = c_rd32(va->save_money_base + 12u);
        uint32_t add = 1000000u;
        uint32_t nxt = (cur > 99999999u - add) ? 99999999u : cur + add;
        uint32_t dt = (nxt > cur) ? (nxt - cur) : 0u;
        c_wr32(va->save_money_base + 8u, nxt);
        c_wr32(va->save_money_base + 12u, (tot > 0xffffffffu - dt) ? 0xffffffffu : tot + dt);
        fprintf(stderr, "[CHEATS] P$ %u -> %u\n", cur, nxt);
        return 1;
    } else if (action == 2) {
        /* Unlock 41 songs (bit 0x100 + id) */
        for (uint32_t id = 0; id < 41u; id++) set_bit_u8(va->save_sys_base, 0x100u + id);
        /* Unlock diffs / All Night (0x618 + (song<<3) + slot; diff 0xb requires song 0x1a) */
        for (uint32_t s = 0; s < 42u; s++) {
            for (uint32_t slot = 0; slot < 4u; slot++) {
                set_bit_u8(va->save_sys_base, 0x618u + (s << 3) + slot);
            }
        }
        /* Unlock 18 items, 211 costumes, 379 accessories, 12 characters */
        for (uint32_t i = 0; i < 18u; i++)  set_bit_u8(va->save_sys_base, 0x200u + i);
        for (uint32_t i = 0; i < 211u; i++) set_bit_u8(va->save_sys_base, 0x240u + i);
        for (uint32_t i = 0; i < 379u; i++) set_bit_u8(va->save_sys_base, 0x340u + i);
        for (uint32_t i = 0; i < 12u; i++)  set_bit_u8(va->save_sys_base, 0x780u + i);
        fprintf(stderr, "[CHEATS] Unlocked songs/diffs/items/costumes/acc/chars in RAM\n");
        return 1;
    }
    return 0;
}
