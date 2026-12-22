#ifndef P4D_H
#define P4D_H
#include <stdint.h>

#ifdef _WIN32
  #ifdef P4D_BUILD_DLL
    #define P4D_API __declspec(dllexport)
  #else
    #define P4D_API __declspec(dllimport)
  #endif
#else
  #define P4D_API __attribute__((visibility("default")))
#endif

#ifdef __cplusplus
extern "C" {
#endif

typedef struct {
    const char *game_dir;   /* PCSE00764 dir: eboot.bin, data/, sce_module/, sce_sys/ */
    const char *fw_dir;     /* FW 3.74 dir: libgxm_es4.suprx.elf, libgpu_es4.suprx.elf */
    const char *save_dir;   /* writable dir: savedata0/, user00/, addcont0/, cache */
    int target_fps;         /* 60 default (<=0 uses 60) */
    int movie_30;           /* 1 default: auto-drop to 30 fps while FMVs decode */
    int headless;           /* 0 windowed, 1 headless GPU */
    uint64_t max_frames;    /* 0 unlimited */
    const char *shot_path;  /* optional RECOMP_SHOT prefix */
} P4dConfig;

P4D_API int p4d_run(const P4dConfig *cfg);

#ifdef __cplusplus
}
#endif
#endif
