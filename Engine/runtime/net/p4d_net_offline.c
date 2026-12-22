/* Offline network/PSN/HTTP/SSL stubs for libp4d (PCSE00764 never requires online play). */
#include "hle.h"
#include "net.h"

#define SCE_NP_ERROR_SIGNED_OUT 0x80550006u

static void h_ok(Cpu *c) { RET(0); }
static void h_signed_out(Cpu *c) { RET(SCE_NP_ERROR_SIGNED_OUT); }
static void h_netctl_state(Cpu *c) { if (A0) WR32(A0, 0); RET(0); } /* DISCONNECTED */
static void h_np_check_cb(Cpu *c) { RET(0); }
static void h_np_flag_zero(Cpu *c) { if (A0) WR32(A0, 0); RET(0); }
static void h_np_reg_cb(Cpu *c) { RET(0); }

int net_redirect_lookup(const char *host, char *target, int tsize, int *port) { (void)host; (void)target; (void)tsize; (void)port; return 0; }
int net_blocked(const char *host) { (void)host; return 1; }
int net_socket_fd(uint32_t id) { (void)id; return -1; }
void net_portmap_add(const char *ip, unsigned from, unsigned to) { (void)ip; (void)from; (void)to; }
void net_set_guest_errno(int host_errno) { (void)host_errno; }
int matching_local(void) { return 0; }
int net_online(void) { return 0; }
const char *net_online_needs(void) { return NULL; }
void http_local_server(const char *host, HttpLocalFn fn) { (void)host; (void)fn; }

const HleEntry hle_net[] = {
    { "sceNetInit", h_ok },
    { "sceNetTerm", h_ok },
    { "sceNetCtlInit", h_ok },
    { "sceNetCtlTerm", h_ok },
    { "sceNetCtlInetGetState", h_netctl_state },
    { 0, 0 }
};

const HleEntry hle_http[] = {
    { "sceHttpInit", h_ok },
    { "sceHttpTerm", h_ok },
    { "sceSslInit", h_ok },
    { "sceSslTerm", h_ok },
    { 0, 0 }
};

const HleEntry hle_np_offline[] = {
    { "sceNpInit", h_ok },
    { "sceNpTerm", h_ok },
    { "sceNpCheckCallback", h_np_check_cb },
    { "sceNpManagerGetNpId", h_signed_out },
    { "sceNpRegisterServiceStateCallback", h_np_reg_cb },
    { "sceNpManagerGetChatRestrictionFlag", h_np_flag_zero },
    { "sceNpManagerGetContentRatingFlag", h_np_flag_zero },
    { 0, 0 }
};

const HleEntry hle_np[] = { { 0, 0 } };
const HleEntry hle_ssl_local[] = { { 0, 0 } };
