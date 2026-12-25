#ifndef P4D_LOADER_H
#define P4D_LOADER_H
#include <stdint.h>
#include <stddef.h>

typedef struct {
    void *user;
    void (*add_segment)(void *user, uint32_t vaddr, uint32_t size, const uint8_t *data, int has_bytes);
    void (*set_tls)(void *user, uint32_t tpl_addr, uint32_t filesz, uint32_t memsz);
    void (*add_var)(void *user, uint32_t slot_addr, const char *name);
    void (*vars_done)(void *user);
    void (*add_export)(void *user, uint32_t addr, const char *name);
    void (*set_pprm)(void *user, uint32_t addr);
    void (*add_msta)(void *user, uint32_t addr);
    void (*set_entry)(void *user, uint32_t entry);
} P4dLoaderSink;

/* Load and relocate PCSE00764 eboot.bin + libc.suprx + libgxm_es4.suprx.elf +
 * libgpu_es4.suprx.elf + libfios2.suprx directly from user dump directories.
 * Returns 0 on success, negative on error. */
int p4d_load_all(const char *game_dir, const char *fw_dir, const P4dLoaderSink *sink);

/* Same, accepting explicit paths for the 5 binaries (useful for tests/Android). */
typedef struct {
    const char *path;
    uint32_t base;
    uint32_t var_base;
    int is_module;
} P4dModuleSpec;

int p4d_load_modules(const P4dModuleSpec *specs, size_t count, const P4dLoaderSink *sink);

/* Returns e_entry (offset from PT_LOAD[0]) of the loaded eboot.bin (e.g. 0x222588 v1.00, 0x2290bc v1.01). */
uint32_t p4d_loader_game_e_entry(void);

#endif
