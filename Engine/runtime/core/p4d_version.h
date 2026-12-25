#ifndef P4D_VERSION_H
#define P4D_VERSION_H

#include <stdint.h>

#define P4D_V100_E_ENTRY 0x00222588u
#define P4D_V101_E_ENTRY 0x002290bcu

typedef struct P4dVersionAddrs {
    int is_v101;
    uint32_t e_entry;
    uint32_t process_mgr_head;
    uint32_t timing_tbl;
    uint32_t debug_menu_flag;
    uint32_t debug_menu_fn;
    uint32_t save_sys_ptr;
    uint32_t save_sys_base;
    uint32_t save_money_ptr;
    uint32_t save_money_base;
    uint32_t alert_tbl;
    uint32_t alert_sig0;
    uint32_t alert_sig27;
    uint32_t bind_cpk_fn;
} P4dVersionAddrs;

void p4d_version_init(uint32_t e_entry);
int p4d_version_is_v101(void);
const P4dVersionAddrs *p4d_version_addrs(void);

#endif /* P4D_VERSION_H */
