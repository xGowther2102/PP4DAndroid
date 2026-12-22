/* Minimal no-op stubs for pruned Nativ modules (overlay/ImGui, FSR, framegen, debug). */
#include "overlay.h"
#include "fsr.h"
#include "framegen.h"
#include "gfx_capture.h"
#include "gfx_coverage.h"

/* ---- overlay.h (ImGui menu/cards/toasts removed in libp4d monocapa) ---- */
void overlay_toast_titled(const char *title, const char *body, double seconds) { (void)title; (void)body; (void)seconds; }
void overlay_toast(const char *msg, double seconds) { (void)msg; (void)seconds; }
int overlay_dialog_active(void) { return 0; }
int overlay_init(SDL_GPUDevice *device, SDL_Window *window, SDL_GPUTextureFormat color_fmt) { (void)device; (void)window; (void)color_fmt; return 0; }
void overlay_shutdown(void) {}
int overlay_is_open(void) { return 0; }
int overlay_layout_ask(void) { return 1; }
void overlay_open(void) {}
void overlay_close(void) {}
int overlay_cancel_rebind(void) { return 0; }
void overlay_toggle(void) {}
void overlay_set_paused(int on) { (void)on; }
int overlay_game_paused(void) { return 0; }
int overlay_mouse_captured(void) { return 0; }
void overlay_bar_dismiss(void) {}
int overlay_wants_quit(void) { return 0; }
int overlay_quit_confirm(void) { return 0; }
int overlay_wants_capture(void) { return 0; }
void overlay_process_event(const SDL_Event *event) { (void)event; }
void overlay_frame(SDL_GPUCommandBuffer *cmd, SDL_GPUTexture *target, uint32_t w, uint32_t h, double dt_s) { (void)cmd; (void)target; (void)w; (void)h; (void)dt_s; }
void overlay_touch_cursor(int on) { (void)on; }
void overlay_marks(SDL_GPUCommandBuffer *cmd, SDL_GPUTexture *target, uint32_t w, uint32_t h, double dt_s, const OverlayMark *marks, int n, const float rear_rect[4]) {
    (void)cmd; (void)target; (void)w; (void)h; (void)dt_s; (void)marks; (void)n; (void)rear_rect;
}
int overlay_draws_hud(void) { return 0; }
void overlay_render_forced(SDL_GPUDevice *device, SDL_GPUTexture *target, uint32_t w, uint32_t h, const char *ui) {
    (void)device; (void)target; (void)w; (void)h; (void)ui;
}

/* ---- fsr.h ---- */
int fsr_dispatch(SDL_GPUDevice *dev, SDL_GPUCommandBuffer **cmd, const FsrFrame *f) { (void)dev; (void)cmd; (void)f; return 0; }
const char *fsr_profile(void) { return ""; }
void fsr_keep_input(int keep) { (void)keep; }
void fsr_dump(SDL_GPUDevice *dev, const char *prefix) { (void)dev; (void)prefix; }

/* ---- framegen.h ---- */
int fg_wanted(void) { return 0; }
int fg_game_motion(void) { return 0; }
void fg_frame(SDL_GPUDevice *dev, SDL_GPUCommandBuffer *cmd, SDL_GPUTexture *src, uint32_t w, uint32_t h, uint32_t levels) {
    (void)dev; (void)cmd; (void)src; (void)w; (void)h; (void)levels;
}
SDL_GPUTexture *fg_make(SDL_GPUDevice *dev, SDL_GPUCommandBuffer *cmd, float t) { (void)dev; (void)cmd; (void)t; return NULL; }
void fg_forget(void) {}
void fg_vectors(SDL_GPUTexture *mv, uint32_t w, uint32_t h, int flip) { (void)mv; (void)w; (void)h; (void)flip; }

/* ---- debug/ ---- */
int verify_external(Cpu *c, uint32_t addr) { (void)c; (void)addr; return 0; }
void verify_trace(Cpu *c, uint32_t addr) { (void)c; (void)addr; }
void verify_summary(void) {}
void coverage_write(void) {}
void watch_summary(void) {}

void gfxcap_scene(const GfxTarget *t) { (void)t; }
void gfxcap_draw(const GfxDraw *d) { (void)d; }
void gfxcap_end_scene(void) {}
void gfxcap_request(void) {}
void gfxcap_present(uint32_t base, uint32_t width, uint32_t height, uint32_t pitch, uint32_t format) {
    (void)base; (void)width; (void)height; (void)pitch; (void)format;
}
int gfxcap_active(void) { return 0; }

int gfxcov_on(void) { return 0; }
void gfxcov_api(const char *name, HleFn fn, Cpu *c, int module) { (void)name; (void)fn; (void)c; (void)module; }
void gfxcov_scene(const GfxTarget *t) { (void)t; }
void gfxcov_draw(const GfxDraw *d) { (void)d; }
void gfxcov_present(uint32_t format) { (void)format; }
void gfxcov_write(void) {}
void gfxcov_gap(const char *key, const char *value, int partial, const char *note) { (void)key; (void)value; (void)partial; (void)note; }
void gfxcov_state(const char *key, const char *value, const char *note) { (void)key; (void)value; (void)note; }

int waitstats_on(void) { return 0; }
uint64_t waitstats_now(void) { return 0; }
void waitstats_begin(uint64_t t0) { (void)t0; }
void waitstats_lock(uint64_t t0) { (void)t0; }
void waitstats_held(uint64_t t0) { (void)t0; }
void waitstats_wait(uint64_t t0, uint64_t woken_at) { (void)t0; (void)woken_at; }
void waitstats_sleep(uint64_t t0) { (void)t0; }
void waitstats_name(const char *n) { (void)n; }
void waitstats_present(void) {}
void stallprof_present(void) {}
void memscan_frame(uint64_t frame) { (void)frame; }
