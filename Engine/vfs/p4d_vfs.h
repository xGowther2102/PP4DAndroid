#ifndef P4D_VFS_H
#define P4D_VFS_H
#include <stddef.h>

/* Initialize VFS roots. Normalizes backslashes to forward slashes and ensures
 * save_dir/{savedata0,user00,addcont0} exist. */
void p4d_vfs_init(const char *game_dir, const char *save_dir);

/* Non-NULL once p4d_vfs_init() has been called. */
const char *p4d_vfs_app0(void);
const char *p4d_vfs_root(void);

/* Resolve a PS Vita path (app0:, savedata0:, addcont0:, ux0:, etc.) to a host path. */
const char *p4d_vfs_resolve(const char *vita_path, char *out, size_t out_sz);

#endif
