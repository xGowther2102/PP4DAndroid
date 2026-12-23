#ifndef P4D_MODS_H
#define P4D_MODS_H

#include "hle.h"

/* Returns validated host path from RECOMP_MOD_CPK, or NULL if no mod CPK is active. */
const char *p4d_mods_cpk_path(void);

/* Mounts app0:/mods_merged.cpk on binder *(0x812a7e88) BEFORE data.cpk (FIFO order). */
void p4d_mods_bind_cpk(Cpu *c);

/* Replaces c->r[0] with translated guest UTF-8 string if present in RECOMP_MOD_STRINGS. */
void p4d_mods_translate_eboot(Cpu *c);

/* Maps Spanish UTF-8 2-byte chars (C2/C3) directly to font0.fnt slots 388..403 (0x8384..0x8393). */
int p4d_mods_lookup_es_utf8(Cpu *c);

#endif /* P4D_MODS_H */
