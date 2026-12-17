#ifndef WIFI_CUST_TX_H
#define WIFI_CUST_TX_H

#include <Arduino.h>

#ifndef WLAN0_NAME
#define WLAN0_NAME "wlan0"
#endif

typedef struct __attribute__((packed, aligned(4))) {
    uint16_t frame_control = 0x00C0; // Deauthentication
    uint16_t duration = 0xFFFF;
    uint8_t destination[6];
    uint8_t source[6];
    uint8_t access_point[6];
    const uint16_t sequence_number = 0;
    uint16_t reason = 0x0006;
} DeauthFrame;

typedef struct __attribute__((packed, aligned(4))) {
    uint16_t frame_control = 0x00A0; // Disassociation
    uint16_t duration = 0x0000;
    uint8_t destination[6];
    uint8_t source[6];
    uint8_t bssid[6];
    const uint16_t sequence_number = 0;
    uint16_t reason = 0x0008;
} DisassocFrame;

typedef struct __attribute__((packed, aligned(4))) {
    uint16_t frame_control = 0x0080; // Beacon
    uint16_t duration = 0;
    uint8_t destination[6];
    uint8_t source[6];
    uint8_t access_point[6];
    const uint16_t sequence_number = 0;
    const uint64_t timestamp = 0;
    uint16_t beacon_interval = 0x0064;
    uint16_t ap_capabilities = 0x0021;
    const uint8_t ssid_tag = 0;
    uint8_t ssid_length = 0;
    uint8_t ssid[255];
} BeaconFrame;

typedef struct __attribute__((packed, aligned(4))) {
    uint16_t frame_control = 0x0050; // Probe Response
    uint16_t duration = 0;
    uint8_t destination[6];
    uint8_t source[6];
    uint8_t access_point[6];
    const uint16_t sequence_number = 0;
    const uint64_t timestamp = 0;
    uint16_t beacon_interval = 0x0064;
    uint16_t ap_capabilities = 0x0021;
    const uint8_t ssid_tag = 0;
    uint8_t ssid_length = 0;
    uint8_t ssid[255];
} ProbeRespFrame;

typedef struct __attribute__((packed, aligned(4))) {
    uint16_t frame_control = 0x00B0; // Authentication
    uint16_t duration = 0;
    uint8_t destination[6];
    uint8_t source[6];
    uint8_t bssid[6];
    const uint16_t sequence_number = 0;
    uint16_t auth_algorithm = 0x0000;
    uint16_t auth_sequence = 0x0001;
    uint16_t status_code = 0x0000;
} AuthReqFrame;

typedef struct __attribute__((packed, aligned(4))) {
    uint16_t frame_control = 0x0000; // Association Request
    uint16_t duration = 0;
    uint8_t destination[6];
    uint8_t source[6];
    uint8_t bssid[6];
    const uint16_t sequence_number = 0;
    uint16_t capability = 0x0431;
    uint16_t listen_interval = 0x000A;
    const uint8_t ssid_tag = 0x00;
    uint8_t ssid_length = 0;
    uint8_t ssid[32];
} AssocReqFrame;

extern uint8_t* rltk_wlan_info;
extern "C" void* alloc_mgtxmitframe(void* ptr);
extern "C" void update_mgntframe_attrib(void* ptr, void* frame_control);
extern "C" int dump_mgntframe(void* ptr, void* frame_control);

void wifi_tx_raw_frame(void* frame, size_t length);
void wifi_tx_deauth_frame(void* src_mac, void* dst_mac, uint16_t reason = 0x06);
void wifi_tx_beacon_frame(void* src_mac, void* dst_mac, const char* ssid);
size_t wifi_build_beacon_frame(void* src_mac, void* dst_mac, const char* ssid, BeaconFrame& out);
size_t wifi_build_probe_resp_frame(void* src_mac, void* dst_mac, const char* ssid, ProbeRespFrame& out);
void wifi_tx_probe_resp_frame(void* src_mac, void* dst_mac, const char* ssid);
size_t wifi_build_auth_req(void* sta_mac, void* bssid, AuthReqFrame& out);
void wifi_tx_auth_req(void* sta_mac, void* bssid);
size_t wifi_build_assoc_req(void* sta_mac, void* bssid, const char* ssid, AssocReqFrame& out);
void wifi_tx_assoc_req(void* sta_mac, void* bssid, const char* ssid);
void wifi_tx_broadcast_deauth(void* bssid, uint16_t reason, int burstCount, int interDelayUs);
void wifi_tx_broadcast_disassoc(void* bssid, uint16_t reason, int burstCount, int interDelayUs);

#endif
