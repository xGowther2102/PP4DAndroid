#include "p4d_loader.h"
#include "p4d_nidmap.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>

#define P4D_VAR_SLOT 0x1000u
#define P4D_MAX_SEGS 32
#define P4D_MAX_LOADS 8
#define P4D_MAX_LINKED_VARS 128

typedef struct {
    uint32_t type, off, vaddr, paddr, filesz, memsz;
} ElfSeg;

typedef struct {
    char lib[64];
    uint32_t nid;
    uint32_t addr;
} LinkedVar;

typedef struct {
    uint8_t *raw;
    size_t raw_sz;
    const uint8_t *elf;
    size_t elf_sz;
    ElfSeg segs[P4D_MAX_SEGS];
    size_t nsegs;
    ElfSeg loads[P4D_MAX_LOADS];
    size_t nloads;
    uint8_t *mem[P4D_MAX_LOADS];
    uint32_t mi_off;
    uint32_t delta;
    uint32_t base;
    uint32_t var_base;
    int is_module;
    char path[1024];
} LoadedMod;

static uint16_t rd16(const uint8_t *p) {
    return (uint16_t)p[0] | ((uint16_t)p[1] << 8);
}

static uint32_t rd32(const uint8_t *p) {
    return (uint32_t)p[0] | ((uint32_t)p[1] << 8) | ((uint32_t)p[2] << 16) | ((uint32_t)p[3] << 24);
}

static void wr16(uint8_t *p, uint16_t v) {
    p[0] = (uint8_t)(v & 0xffu);
    p[1] = (uint8_t)((v >> 8) & 0xffu);
}

static void wr32(uint8_t *p, uint32_t v) {
    p[0] = (uint8_t)(v & 0xffu);
    p[1] = (uint8_t)((v >> 8) & 0xffu);
    p[2] = (uint8_t)((v >> 16) & 0xffu);
    p[3] = (uint8_t)((v >> 24) & 0xffu);
}

static uint8_t *read_whole_file(const char *path, size_t *out_sz) {
    FILE *f = fopen(path, "rb");
    if (!f) {
        fprintf(stderr, "p4d_loader: cannot open %s\n", path);
        return NULL;
    }
    if (fseek(f, 0, SEEK_END) != 0) { fclose(f); return NULL; }
    long sz = ftell(f);
    if (sz <= 0) { fclose(f); return NULL; }
    rewind(f);
    uint8_t *buf = (uint8_t *)malloc((size_t)sz);
    if (!buf) { fclose(f); return NULL; }
    if (fread(buf, 1, (size_t)sz, f) != (size_t)sz) { free(buf); fclose(f); return NULL; }
    fclose(f);
    *out_sz = (size_t)sz;
    return buf;
}

static int va_to_off(const LoadedMod *m, uint32_t va, uint32_t *out_off) {
    for (size_t i = 0; i < m->nsegs; i++) {
        const ElfSeg *s = &m->segs[i];
        if (s->type == 1 && va >= s->vaddr && va < s->vaddr + s->filesz) {
            *out_off = s->off + (va - s->vaddr);
            return 0;
        }
    }
    return -1;
}

static int mod_u32(const LoadedMod *m, uint32_t va, uint32_t *out) {
    uint32_t o;
    if (va_to_off(m, va, &o) != 0 || (size_t)o + 4 > m->elf_sz) return -1;
    *out = rd32(m->elf + o);
    return 0;
}

static const char *mod_str(const LoadedMod *m, uint32_t va) {
    uint32_t o;
    if (!va || va_to_off(m, va, &o) != 0 || o >= m->elf_sz) return "";
    return (const char *)(m->elf + o);
}

static void format_nid_name(const char *lib, uint32_t nid, char out[60]) {
    const char *n = p4d_nid_lookup(lib, nid);
    if (n) {
        size_t len = strlen(n);
        if (len > 59) len = 59;
        memcpy(out, n, len);
        out[len] = 0;
    } else {
        snprintf(out, 60, "%s_%08X", lib, nid);
    }
}

static void patch_thumb_mov16(uint8_t *buf, uint32_t off, uint32_t val16) {
    uint16_t hw1 = rd16(buf + off);
    uint16_t hw2 = rd16(buf + off + 2);
    hw1 = (uint16_t)((hw1 & ~0x040fu) | ((val16 >> 12) & 0xfu) | (((val16 >> 11) & 1u) << 10));
    hw2 = (uint16_t)((hw2 & ~0x70ffu) | (((val16 >> 8) & 7u) << 12) | (val16 & 0xffu));
    wr16(buf + off, hw1);
    wr16(buf + off + 2, hw2);
}

static void patch_arm_mov16(uint8_t *buf, uint32_t off, uint32_t val16) {
    uint32_t w = rd32(buf + off);
    w = (w & 0xfff0f000u) | ((val16 >> 12) << 16) | (val16 & 0xfffu);
    wr32(buf + off, w);
}

static void apply_one_rel(LoadedMod *m, uint32_t symseg, uint32_t typ, uint32_t datseg, uint32_t addend, uint32_t off) {
    if (symseg >= m->nloads || datseg >= m->nloads) return;
    uint32_t v = m->loads[symseg].vaddr + m->delta + addend;
    uint8_t *buf = m->mem[datseg];
    if (off + 4 > m->loads[datseg].memsz) return;
    if (typ == 2 || typ == 38) {
        wr32(buf + off, v);
    } else if (typ == 0x2f || typ == 0x30) {
        patch_thumb_mov16(buf, off, typ == 0x2f ? (v & 0xffffu) : (v >> 16));
    } else if (typ == 0x2b || typ == 0x2c) {
        patch_arm_mov16(buf, off, typ == 0x2b ? (v & 0xffffu) : (v >> 16));
    }
}

static int find_holder(const LoadedMod *m, uint32_t v, uint32_t *symseg, uint32_t *addend) {
    for (size_t i = 0; i < m->nloads; i++) {
        uint32_t va = m->loads[i].vaddr;
        if (v >= va && v < va + m->loads[i].memsz) {
            *symseg = (uint32_t)i;
            *addend = v - va;
            return 1;
        }
    }
    return 0;
}

static uint32_t raw_word_at(const LoadedMod *m, uint32_t datseg, uint32_t off) {
    const ElfSeg *seg = &m->loads[datseg];
    if (off + 4 <= seg->filesz && (size_t)seg->off + off + 4 <= m->elf_sz) {
        return rd32(m->elf + seg->off + off);
    }
    return 0;
}

static int relocate_mod(LoadedMod *m, uint32_t base) {
    uint32_t delta = base - m->loads[0].vaddr;
    m->base = base;
    m->delta = delta;
    if (!delta) return 0;

    for (size_t si = 0; si < m->nsegs; si++) {
        const ElfSeg *s = &m->segs[si];
        if (s->type != 0x60000000u) continue;
        if ((size_t)s->off + s->filesz > m->elf_sz) return -1;
        const uint8_t *d = m->elf + s->off;
        size_t len = s->filesz, o = 0;
        uint32_t off = 0, datseg = 0, symseg = 0, addend = 0, typ = 0, typ2 = 0;
        while (o + 4 <= len) {
            uint32_t w0 = rd32(d + o);
            uint32_t f = w0 & 0xfu;
            if (f == 0 && o + 12 <= len) {
                uint32_t w1 = rd32(d + o + 4);
                uint32_t w2 = rd32(d + o + 8);
                o += 12;
                symseg = (w0 >> 4) & 0xfu;
                typ = (w0 >> 8) & 0xffu;
                datseg = (w0 >> 16) & 0xfu;
                typ2 = (w0 >> 20) & 0xffu;
                addend = w1;
                off = w2;
                apply_one_rel(m, symseg, typ, datseg, addend, off);
                if (typ2) {
                    apply_one_rel(m, symseg, typ2, datseg, addend, off + 2u * ((w0 >> 28) & 0xfu));
                }
            } else if (f == 1 && o + 8 <= len) {
                uint32_t w1 = rd32(d + o + 4);
                o += 8;
                symseg = (w0 >> 4) & 0xfu;
                typ = (w0 >> 8) & 0xffu;
                datseg = (w0 >> 16) & 0xfu;
                typ2 = 0;
                addend = w1 >> 10;
                off = (w0 >> 20) | ((w1 & 0x3ffu) << 12);
                apply_one_rel(m, symseg, typ, datseg, addend, off);
            } else if (f == 2 && o + 8 <= len) {
                uint32_t w1 = rd32(d + o + 4);
                o += 8;
                symseg = (w0 >> 4) & 0xfu;
                typ = (w0 >> 8) & 0xffu;
                typ2 = 0;
                addend = w1;
                off += (w0 >> 16);
                apply_one_rel(m, symseg, typ, datseg, addend, off);
            } else if (f == 3 && o + 8 <= len) {
                uint32_t w1 = rd32(d + o + 4);
                o += 8;
                uint32_t thumb = (w0 >> 8) & 1u;
                typ = thumb ? 0x2fu : 0x2bu;
                typ2 = thumb ? 0x30u : 0x2cu;
                symseg = (w0 >> 4) & 0xfu;
                addend = w1 & 0x3fffffu;
                off += (w0 >> 9) & 0x3ffffu;
                apply_one_rel(m, symseg, typ, datseg, addend, off);
                apply_one_rel(m, symseg, typ2, datseg, addend, off + (w0 >> 27));
            } else if (f == 4) {
                o += 4;
                off += (w0 >> 4) & 0x7fffffu;
                apply_one_rel(m, symseg, typ, datseg, addend, off);
                apply_one_rel(m, symseg, typ2, datseg, addend, off + (w0 >> 27));
            } else if (f == 5) {
                o += 4;
                off += (w0 >> 4) & 0x1ffu;
                apply_one_rel(m, symseg, typ, datseg, addend, off);
                apply_one_rel(m, symseg, typ2, datseg, addend, off + ((w0 >> 13) & 0x1fu));
                off += (w0 >> 18) & 0x1ffu;
                apply_one_rel(m, symseg, typ, datseg, addend, off);
                apply_one_rel(m, symseg, typ2, datseg, addend, off + (w0 >> 27));
            } else if (f == 6 || f == 7 || f == 8 || f == 9) {
                o += 4;
                if (f == 6) {
                    off += (w0 >> 4);
                    uint32_t hs, ha;
                    if (find_holder(m, raw_word_at(m, datseg, off), &hs, &ha)) {
                        symseg = hs; addend = ha;
                        apply_one_rel(m, symseg, 2, datseg, addend, off);
                    }
                } else {
                    uint32_t bits = f == 7 ? 7u : (f == 8 ? 4u : 2u);
                    uint32_t mask = (1u << bits) - 1u;
                    uint32_t v = w0 >> 4;
                    while (v) {
                        off += (v & mask) * 4u;
                        v >>= bits;
                        uint32_t hs, ha;
                        if (find_holder(m, raw_word_at(m, datseg, off), &hs, &ha)) {
                            symseg = hs; addend = ha;
                            apply_one_rel(m, symseg, 2, datseg, addend, off);
                        }
                    }
                }
                typ = 2; typ2 = 0;
            } else {
                fprintf(stderr, "p4d_loader: %s unsupported reloc format %u\n", m->path, f);
                return -1;
            }
        }
    }
    return 0;
}

/* libfios2 lost-kick fix (ported from recompiler/guestfix.py, Vita3K-Plus GPL-2.0). */
static void apply_guestfix(LoadedMod *m) {
    static const int pat[] = {
        0x41,0xF2,0x7C,0x00,0x58,0xF8,0x00,0x20,0x40,0x46,0x39,0x1C,-1,-1,-1,-1,
        0x58,0xF8,0x04,0x00,0x01,0x30,0x48,0xF8,0x04,0x00,0x02,0xE0,0x28,0x1C,-1,-1,-1,-1,
        0x1E,0x20,0xC8,0xF2,0x82,0x00
    };
    static const int rep[] = {
        0x08,0xEB,0x04,0x06,0xB2,0x68,0x40,0x46,0x39,0x1C,0x00,0xBF,-1,-1,-1,-1,
        0x30,0x68,0x10,0xB1,0x01,0x30,0x30,0x60,0x00,0xBF
    };
    const size_t pat_n = sizeof(pat) / sizeof(pat[0]);
    const size_t rep_n = sizeof(rep) / sizeof(rep[0]);
    if (!m->nloads || m->loads[0].memsz < pat_n) return;
    uint8_t *code = m->mem[0];
    size_t sz = m->loads[0].memsz;
    size_t hits = 0, hit_at = 0;
    for (size_t i = 0; i + pat_n <= sz; i++) {
        if (code[i] != (uint8_t)pat[0]) continue;
        int ok = 1;
        for (size_t k = 1; k < pat_n; k++) {
            if (pat[k] >= 0 && code[i + k] != (uint8_t)pat[k]) { ok = 0; break; }
        }
        if (ok) { hits++; hit_at = i; if (hits > 1) return; }
    }
    if (hits == 1) {
        for (size_t k = 0; k < rep_n; k++) {
            if (rep[k] >= 0) code[hit_at + k] = (uint8_t)rep[k];
        }
        fprintf(stderr, "p4d_loader: guestfix applied to %s at +%#zx\n", m->path, hit_at);
    }
}

static uint32_t g_game_e_entry = 0;

uint32_t p4d_loader_game_e_entry(void) {
    return g_game_e_entry;
}

static int file_exists_r(const char *path) {
    struct stat st;
    return path && stat(path, &st) == 0 && S_ISREG(st.st_mode);
}

static void derive_patch_dir(const char *game_dir, char *out, size_t out_sz) {
    char tmp[1024];
    snprintf(tmp, sizeof(tmp), "%s", game_dir);
    size_t n = strlen(tmp);
    while (n > 1 && (tmp[n - 1] == '/' || tmp[n - 1] == '\\')) tmp[--n] = '\0';
    char *sl = strrchr(tmp, '/');
    char *bs = strrchr(tmp, '\\');
    if (bs && (!sl || bs > sl)) sl = bs;
    if (sl && sl != tmp) {
        *sl = '\0';
        snprintf(out, out_sz, "%s/patch/PCSE00764", tmp);
    } else {
        out[0] = '\0';
    }
}

static int parse_mod(LoadedMod *m, const P4dModuleSpec *spec) {
    memset(m, 0, sizeof(*m));
    snprintf(m->path, sizeof(m->path), "%s", spec->path);
    m->base = spec->base;
    m->var_base = spec->var_base;
    m->is_module = spec->is_module;

    m->raw = read_whole_file(spec->path, &m->raw_sz);
    if (!m->raw) return -1;

    if (m->raw_sz >= 0x100 && memcmp(m->raw, "SCE\0", 4) == 0) {
        uint32_t hdr_len = rd32(m->raw + 0x10);
        if (hdr_len >= m->raw_sz || m->raw_sz - hdr_len < 0x34) {
            fprintf(stderr, "p4d_loader: invalid FSELF hdr_len %#x in %s\n", hdr_len, spec->path);
            return -1;
        }
        m->elf = m->raw + hdr_len;
        m->elf_sz = m->raw_sz - hdr_len;
    } else {
        m->elf = m->raw;
        m->elf_sz = m->raw_sz;
    }

    if (m->elf_sz < 0x34 || memcmp(m->elf, "\x7f""ELF", 4) != 0) {
        fprintf(stderr, "p4d_loader: not an ELF/FSELF plaintext: %s\n", spec->path);
        return -1;
    }

    uint32_t e_entry = rd32(m->elf + 0x18);
    if (!m->is_module) g_game_e_entry = e_entry;
    uint32_t e_phoff = rd32(m->elf + 0x1c);
    uint16_t phent = rd16(m->elf + 0x2a);
    uint16_t phnum = rd16(m->elf + 0x2c);
    if (phnum > P4D_MAX_SEGS || (size_t)e_phoff + (size_t)phnum * phent > m->elf_sz) {
        fprintf(stderr, "p4d_loader: invalid phdr table in %s\n", spec->path);
        return -1;
    }
    for (uint16_t i = 0; i < phnum; i++) {
        const uint8_t *ph = m->elf + e_phoff + (size_t)i * phent;
        ElfSeg *s = &m->segs[m->nsegs++];
        s->type = rd32(ph + 0);
        s->off = rd32(ph + 4);
        s->vaddr = rd32(ph + 8);
        s->paddr = rd32(ph + 12);
        s->filesz = rd32(ph + 16);
        s->memsz = rd32(ph + 20);
        if (s->type == 1) {
            if (m->nloads >= P4D_MAX_LOADS) return -1;
            if ((size_t)s->off + s->filesz > m->elf_sz || s->memsz < s->filesz) return -1;
            m->loads[m->nloads++] = *s;
        }
    }
    if (!m->nloads) return -1;

    uint32_t mi_seg = e_entry >> 30;
    if (mi_seg >= m->nsegs) return -1;
    m->mi_off = m->segs[mi_seg].off + (e_entry & 0x3fffffffu);
    if ((size_t)m->mi_off + 0x44 > m->elf_sz) return -1;

    for (size_t i = 0; i < m->nloads; i++) {
        m->mem[i] = (uint8_t *)calloc(1, m->loads[i].memsz ? m->loads[i].memsz : 1);
        if (!m->mem[i]) return -1;
        if (m->loads[i].filesz) {
            memcpy(m->mem[i], m->elf + m->loads[i].off, m->loads[i].filesz);
        }
    }

    if (relocate_mod(m, spec->base) != 0) return -1;
    apply_guestfix(m);
    return 0;
}

static void free_mod(LoadedMod *m) {
    for (size_t i = 0; i < m->nloads; i++) free(m->mem[i]);
    free(m->raw);
    memset(m, 0, sizeof(*m));
}

static int find_linked_var(const LinkedVar *vars, size_t nvars, const char *lib, uint32_t nid, uint32_t *out_addr) {
    for (size_t i = 0; i < nvars; i++) {
        if (vars[i].nid == nid && strcmp(vars[i].lib, lib) == 0) {
            *out_addr = vars[i].addr;
            return 1;
        }
    }
    return 0;
}

static void collect_exports(const LoadedMod *m, LinkedVar *lvars, size_t *nlvars, uint32_t *out_pprm, uint32_t *out_msta, int is_main, const P4dLoaderSink *sink) {
    uint32_t top = rd32(m->elf + m->mi_off + 0x24);
    uint32_t end = rd32(m->elf + m->mi_off + 0x28);
    uint32_t o = m->loads[0].off + top;
    uint32_t o_end = m->loads[0].off + end;

    while (o + 2 <= o_end && (size_t)o + 0x20 <= m->elf_sz) {
        uint16_t sz = rd16(m->elf + o);
        if (!sz) break;
        uint16_t nfunc = rd16(m->elf + o + 6);
        uint16_t nvar = rd16(m->elf + o + 8);
        uint32_t name_p = rd32(m->elf + o + 0x14);
        uint32_t nid_tab = rd32(m->elf + o + 0x18);
        uint32_t ent_tab = rd32(m->elf + o + 0x1c);
        const char *lib = name_p ? mod_str(m, name_p) : "";

        for (uint32_t i = 0; i < (uint32_t)nfunc + (uint32_t)nvar; i++) {
            uint32_t nid = 0, ent = 0;
            if (mod_u32(m, nid_tab + 4u * i, &nid) != 0) break;
            if (mod_u32(m, ent_tab + 4u * i, &ent) != 0) break;
            uint32_t addr = ent + m->delta;
            int is_var = (i >= nfunc);

            if (is_var) {
                if (lvars && nlvars && *nlvars < P4D_MAX_LINKED_VARS) {
                    LinkedVar *lv = &lvars[(*nlvars)++];
                    snprintf(lv->lib, sizeof(lv->lib), "%s", lib);
                    lv->nid = nid;
                    lv->addr = addr;
                }
                if (is_main && nid == 0x70FBA1E7u && out_pprm) {
                    *out_pprm = addr;
                }
            } else {
                if (nid == 0x935CD196u && out_msta) {
                    *out_msta = addr;
                }
                if (sink && sink->add_export && m->is_module && lib[0] != 0) {
                    char nm[60];
                    format_nid_name(lib, nid, nm);
                    sink->add_export(sink->user, addr, nm);
                }
            }
        }
        o += sz;
    }
}

static int patch_var_refs(LoadedMod *m, uint32_t table_va, uint32_t slot) {
    uint32_t h = 0;
    if (mod_u32(m, table_va, &h) != 0) return -1;
    uint32_t table_off = 0;
    if (va_to_off(m, table_va, &table_off) != 0) return -1;
    uint32_t cnt = h >> 7;
    for (uint32_t j = 0; j < cnt; j++) {
        uint32_t off_e = table_off + 4u + 8u * j;
        if ((size_t)off_e + 8 > m->elf_sz) return -1;
        uint32_t w0 = rd32(m->elf + off_e);
        uint32_t w1 = rd32(m->elf + off_e + 4);
        uint32_t typ = (w0 >> 8) & 0xffu;
        uint32_t seg_idx = (w0 >> 4) & 0xfu;
        uint32_t addend = w0 >> 16;
        if (seg_idx >= m->nloads) return -1;
        uint32_t at = m->loads[seg_idx].vaddr + w1 + m->delta;
        int patched = 0;
        for (size_t li = 0; li < m->nloads; li++) {
            uint32_t start = m->loads[li].vaddr + m->delta;
            if (at >= start && at < start + m->loads[li].memsz) {
                uint32_t o = at - start;
                uint32_t val = slot + addend;
                if (o + 4 > m->loads[li].memsz) return -1;
                if (typ == 2) {
                    wr32(m->mem[li] + o, val);
                } else if (typ == 0x2f || typ == 0x30) {
                    patch_thumb_mov16(m->mem[li], o, typ == 0x2f ? (val & 0xffffu) : (val >> 16));
                } else if (typ == 0x2b || typ == 0x2c) {
                    patch_arm_mov16(m->mem[li], o, typ == 0x2b ? (val & 0xffffu) : (val >> 16));
                } else {
                    fprintf(stderr, "p4d_loader: unhandled var_ref type %#x at %#x\n", typ, at);
                }
                patched = 1;
                break;
            }
        }
        if (!patched) return -1;
    }
    return 0;
}

static int patch_imports_and_emit(LoadedMod *m, const LinkedVar *lvars, size_t nlvars, const P4dLoaderSink *sink) {
    char var_names[64][60];
    uint32_t n_vars = 0;

    uint32_t top = rd32(m->elf + m->mi_off + 0x2c);
    uint32_t end = rd32(m->elf + m->mi_off + 0x30);
    uint32_t o = m->loads[0].off + top;
    uint32_t o_end = m->loads[0].off + end;

    while (o + 2 <= o_end && (size_t)o + 0x24 <= m->elf_sz) {
        uint16_t sz = rd16(m->elf + o);
        if (!sz) break;
        uint16_t nvar = rd16(m->elf + o + 8);
        uint32_t lib_name_p, var_nid_tab, var_ent_tab;
        if (sz == 0x34) {
            lib_name_p = rd32(m->elf + o + 0x14);
            var_nid_tab = rd32(m->elf + o + 0x24);
            var_ent_tab = rd32(m->elf + o + 0x28);
        } else {
            lib_name_p = rd32(m->elf + o + 0x10);
            var_nid_tab = rd32(m->elf + o + 0x1c);
            var_ent_tab = rd32(m->elf + o + 0x20);
        }
        const char *lib = mod_str(m, lib_name_p);
        for (uint32_t i = 0; i < nvar; i++) {
            uint32_t nid = 0, table_va = 0;
            if (mod_u32(m, var_nid_tab + 4u * i, &nid) != 0) return -1;
            if (mod_u32(m, var_ent_tab + 4u * i, &table_va) != 0) return -1;
            uint32_t slot = 0;
            if (!find_linked_var(lvars, nlvars, lib, nid, &slot)) {
                if (n_vars >= 64) return -1;
                slot = m->var_base + P4D_VAR_SLOT * n_vars;
                format_nid_name(lib, nid, var_names[n_vars]);
                n_vars++;
            }
            if (patch_var_refs(m, table_va, slot) != 0) return -1;
        }
        o += sz;
    }

    for (size_t i = 0; i < m->nloads; i++) {
        uint32_t va = m->loads[i].vaddr + m->delta;
        if (sink->add_segment) sink->add_segment(sink->user, va, m->loads[i].memsz, m->mem[i], 1);
    }
    if (n_vars && sink->add_segment) {
        sink->add_segment(sink->user, m->var_base, P4D_VAR_SLOT * n_vars, NULL, 0);
    }

    uint32_t tls_start = rd32(m->elf + m->mi_off + 0x38);
    uint32_t tls_filesz = rd32(m->elf + m->mi_off + 0x3c);
    uint32_t tls_memsz = rd32(m->elf + m->mi_off + 0x40);
    if (tls_memsz && sink->set_tls) {
        sink->set_tls(sink->user, m->loads[0].vaddr + m->delta + tls_start, tls_filesz, tls_memsz);
    }

    if (n_vars) {
        for (uint32_t i = 0; i < n_vars; i++) {
            if (sink->add_var) sink->add_var(sink->user, m->var_base + P4D_VAR_SLOT * i, var_names[i]);
        }
        if (sink->vars_done) sink->vars_done(sink->user);
    }

    uint32_t pprm = 0, msta = 0;
    collect_exports(m, NULL, NULL, &pprm, &msta, !m->is_module, sink);
    if (!m->is_module) {
        if (pprm && sink->set_pprm) sink->set_pprm(sink->user, pprm);
        if (msta && sink->set_entry) sink->set_entry(sink->user, msta);
    } else {
        if (msta && sink->add_msta) sink->add_msta(sink->user, msta);
    }
    return 0;
}

int p4d_load_modules(const P4dModuleSpec *specs, size_t count, const P4dLoaderSink *sink) {
    if (!specs || !count || !sink) return -1;
    LoadedMod *mods = (LoadedMod *)calloc(count, sizeof(LoadedMod));
    if (!mods) return -1;

    int rc = 0;
    LinkedVar lvars[P4D_MAX_LINKED_VARS];
    size_t nlvars = 0;

    /* Pass 1: parse, relocate, guestfix, collect exported variables + SceLibcParam. */
    for (size_t i = 0; i < count; i++) {
        if (parse_mod(&mods[i], &specs[i]) != 0) { rc = -1; goto out; }
        uint32_t pprm = 0, msta = 0;
        collect_exports(&mods[i], lvars, &nlvars, &pprm, &msta, !mods[i].is_module, NULL);
        if (!mods[i].is_module && pprm && nlvars < P4D_MAX_LINKED_VARS) {
            uint32_t libc_param = 0;
            if (mod_u32(&mods[i], (pprm - mods[i].delta) + 0x2cu, &libc_param) == 0) {
                LinkedVar *lv = &lvars[nlvars++];
                snprintf(lv->lib, sizeof(lv->lib), "SceLibcParam");
                lv->nid = 0xDF084DFAu;
                lv->addr = libc_param + mods[i].delta;
            }
        }
    }

    /* Pass 2: patch var_refs against linked_vars and emit segments/metadata. */
    for (size_t i = 0; i < count; i++) {
        if (patch_imports_and_emit(&mods[i], lvars, nlvars, sink) != 0) { rc = -1; goto out; }
    }

out:
    for (size_t i = 0; i < count; i++) free_mod(&mods[i]);
    free(mods);
    return rc;
}

int p4d_load_all(const char *game_dir, const char *fw_dir, const P4dLoaderSink *sink) {
    if (!game_dir || !fw_dir || !sink) return -1;
    char patch_dir[1024];
    derive_patch_dir(game_dir, patch_dir, sizeof(patch_dir));

    char p_eboot[1024], p_libc[1024], p_gxm[1024], p_gpu[1024], p_fios[1024];
    char cand[1152];
    snprintf(p_eboot, sizeof(p_eboot), "%s/eboot.bin", game_dir);
    snprintf(p_libc, sizeof(p_libc), "%s/sce_module/libc.suprx", game_dir);
    snprintf(p_gxm, sizeof(p_gxm), "%s/libgxm_es4.suprx.elf", fw_dir);
    snprintf(p_gpu, sizeof(p_gpu), "%s/libgpu_es4.suprx.elf", fw_dir);
    snprintf(p_fios, sizeof(p_fios), "%s/sce_module/libfios2.suprx", game_dir);

    if (patch_dir[0]) {
        snprintf(cand, sizeof(cand), "%s/eboot.bin", patch_dir);
        if (file_exists_r(cand)) {
            snprintf(p_eboot, sizeof(p_eboot), "%s", cand);
            fprintf(stderr, "p4d_loader: using patch eboot.bin from %s\n", p_eboot);
        }
        snprintf(cand, sizeof(cand), "%s/sce_module/libc.suprx", patch_dir);
        if (file_exists_r(cand)) snprintf(p_libc, sizeof(p_libc), "%s", cand);
        snprintf(cand, sizeof(cand), "%s/sce_module/libfios2.suprx", patch_dir);
        if (file_exists_r(cand)) snprintf(p_fios, sizeof(p_fios), "%s", cand);
    }

    const P4dModuleSpec specs[5] = {
        { p_eboot, 0x81000000u, 0xfff00000u, 0 },
        { p_libc,  0x88000000u, 0xfff80000u, 1 },
        { p_gxm,   0x89000000u, 0xfff88000u, 1 },
        { p_gpu,   0x8a000000u, 0xfff90000u, 1 },
        { p_fios,  0x8b000000u, 0xfff98000u, 1 },
    };
    return p4d_load_modules(specs, 5, sink);
}
