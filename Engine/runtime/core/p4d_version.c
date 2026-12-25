#include "p4d_version.h"

static const P4dVersionAddrs kV100 = {
    .is_v101          = 0,
    .e_entry          = P4D_V100_E_ENTRY,
    .process_mgr_head = 0x81445378u + 4u,
    .timing_tbl       = 0x8129e098u,
    .debug_menu_flag  = 0x812a9988u + 0x40u,
    .debug_menu_fn    = 0x8110eca4u,
    .save_sys_ptr     = 0x81445d70u,
    .save_sys_base    = 0x81451378u,
    .save_money_ptr   = 0x8127c3e8u,
    .save_money_base  = 0x814518b8u,
    .alert_tbl        = 0x8127ad38u,
    .alert_sig0       = 0x8127a59cu,
    .alert_sig27      = 0x8127ad10u,
    .bind_cpk_fn      = 0x8110f60cu,
};

static const P4dVersionAddrs kV101 = {
    .is_v101          = 1,
    .e_entry          = P4D_V101_E_ENTRY,
    .process_mgr_head = 0x8144e960u + 4u,
    .timing_tbl       = 0x812a65b0u,
    .debug_menu_flag  = 0x812b1f3cu + 0x40u,
    .debug_menu_fn    = 0x81115664u,
    .save_sys_ptr     = 0x8144f358u,
    .save_sys_base    = 0x8145a960u,
    .save_money_ptr   = 0x81284688u,
    .save_money_base  = 0x8145aea0u,
    .alert_tbl        = 0x81282d88u,
    .alert_sig0       = 0x8128259cu,
    .alert_sig27      = 0x81282d10u,
    .bind_cpk_fn      = 0x81115fccu,
};

static const P4dVersionAddrs *g_active = &kV100;

void p4d_version_init(uint32_t e_entry) {
    g_active = (e_entry == P4D_V101_E_ENTRY) ? &kV101 : &kV100;
}

int p4d_version_is_v101(void) {
    return g_active->is_v101;
}

const P4dVersionAddrs *p4d_version_addrs(void) {
    return g_active;
}
