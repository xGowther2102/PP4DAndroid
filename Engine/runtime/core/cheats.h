#ifndef P4D_CHEATS_H
#define P4D_CHEATS_H

#include <stdint.h>
#include "hle.h"

typedef struct P4dCheatConfig {
    int fix_menu_30;
    int nofail;
    int max_hype;
    int auto_fever;
    int good_combo;
    int all_perfect;
    int timing_mode;   /* 0=Orig, 1=Symmetric, 2=Easy +50%, 3=Strict -25% */
    int note_speed;    /* 0=Normal, 1=0.75x, 2=1.25x, 3=1.50x, 4=2.00x */
    int note_vis;      /* 0=Normal, 1=Hidden, 2=Sudden, 3=Fade */
    int hide_game_hud;
    int debug_menu;
} P4dCheatConfig;

void p4d_cheats_init_from_env(void);
void p4d_cheats_set_config(const P4dCheatConfig *cfg);
int p4d_cheats_probe_gameplay(uint32_t *out_dp, uint32_t *out_mns);
void p4d_cheats_tick(void);
int p4d_cheats_should_drop_30(void);
void p4d_cheats_hook_judge(Cpu *c);
int p4d_cheats_hook_debug_menu(Cpu *c);
int p4d_cheats_apply_save_action(int action);

#endif /* P4D_CHEATS_H */
