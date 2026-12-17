#ifndef HANDSHAKE_CAPTURE_H
#define HANDSHAKE_CAPTURE_H

#include <Arduino.h>

#define HS_MAX_FRAMES      4
#define HS_MAX_FRAME_LEN   384
#define HS_MAX_CLIENTS     8

struct HsFrame {
    uint16_t length;
    uint8_t data[HS_MAX_FRAME_LEN];
};

struct HsState {
    bool active;
    bool completed;
    uint8_t targetBssid[6];
    uint8_t targetChannel;
    char targetSsid[33];
    uint8_t clientMacs[HS_MAX_CLIENTS][6];
    uint8_t clientCount;
    bool hasBeacon;
    HsFrame beaconFrame;
    bool hasM1;
    bool hasM2;
    bool hasM3;
    bool hasM4;
    HsFrame frames[HS_MAX_FRAMES]; // 0=M1, 1=M2, 2=M3, 3=M4
    uint32_t lastDeauthMs;
};

static HsState g_hs;

static inline bool hsMacEq(const uint8_t* a, const uint8_t* b) {
    for (int i = 0; i < 6; i++) {
        if (a[i] != b[i]) return false;
    }
    return true;
}

static inline void hsReset(const uint8_t* bssid, uint8_t ch, const char* ssid) {
    memset(&g_hs, 0, sizeof(g_hs));
    if (bssid) memcpy(g_hs.targetBssid, bssid, 6);
    g_hs.targetChannel = ch;
    if (ssid) {
        strncpy(g_hs.targetSsid, ssid, 32);
        g_hs.targetSsid[32] = '\0';
    }
}

static inline void hsAddClient(const uint8_t* mac) {
    if (!mac) return;
    if ((mac[0] & 0x01) != 0) return;
    if (hsMacEq(mac, g_hs.targetBssid)) return;
    for (uint8_t i = 0; i < g_hs.clientCount; i++) {
        if (hsMacEq(g_hs.clientMacs[i], mac)) return;
    }
    if (g_hs.clientCount < HS_MAX_CLIENTS) {
        memcpy(g_hs.clientMacs[g_hs.clientCount], mac, 6);
        g_hs.clientCount++;
    }
}

static inline bool hsExtractDataAddrs(const uint8_t* buf, unsigned int len,
                                      const uint8_t*& da, const uint8_t*& sa, const uint8_t*& bssid) {
    if (len < 24) return false;
    uint16_t fc = (uint16_t)buf[0] | ((uint16_t)buf[1] << 8);
    uint8_t type = (fc >> 2) & 0x03;
    if (type != 2) return false;
    bool toDS = (fc & (1 << 8)) != 0;
    bool fromDS = (fc & (1 << 9)) != 0;
    const uint8_t* addr1 = buf + 4;
    const uint8_t* addr2 = buf + 10;
    const uint8_t* addr3 = buf + 16;

    if (!toDS && fromDS) {
        da = addr1; bssid = addr2; sa = addr3;
    } else if (toDS && !fromDS) {
        bssid = addr1; sa = addr2; da = addr3;
    } else {
        da = addr1; sa = addr2; bssid = addr3;
    }
    return true;
}

static inline void hsProcessPacket(const uint8_t* buf, unsigned int len) {
    if (!g_hs.active || !buf || len < 24) return;

    uint16_t fc = (uint16_t)buf[0] | ((uint16_t)buf[1] << 8);
    uint8_t type = (fc >> 2) & 0x03;
    uint8_t subtype = (fc >> 4) & 0x0F;

    // Capture one Beacon frame of target BSSID so .pcap has ESSID
    if (type == 0 && subtype == 8 && !g_hs.hasBeacon && len >= 38 && len <= HS_MAX_FRAME_LEN) {
        if (hsMacEq(buf + 16, g_hs.targetBssid)) {
            g_hs.beaconFrame.length = (uint16_t)len;
            memcpy(g_hs.beaconFrame.data, buf, len);
            g_hs.hasBeacon = true;
        }
        return;
    }

    if (type != 2) return;

    const uint8_t *da = nullptr, *sa = nullptr, *bssid = nullptr;
    if (!hsExtractDataAddrs(buf, len, da, sa, bssid)) return;
    if (!hsMacEq(bssid, g_hs.targetBssid)) return;

    if (hsMacEq(sa, g_hs.targetBssid)) hsAddClient(da);
    else hsAddClient(sa);

    unsigned int hdrLen = 24;
    if ((fc & (1 << 8)) && (fc & (1 << 9))) hdrLen += 6;
    if (subtype & 0x08) hdrLen += 2;
    if (fc & 0x8000) hdrLen += 4;

    if (len < hdrLen + 8 + 4) return;

    const uint8_t* llc = buf + hdrLen;
    if (llc[0] != 0xAA || llc[1] != 0xAA || llc[2] != 0x03 ||
        llc[6] != 0x88 || llc[7] != 0x8E) {
        return;
    }

    const uint8_t* eapol = llc + 8;
    unsigned int eapolLen = len - (hdrLen + 8);
    if (eapolLen < 99) return;
    if (eapol[1] != 0x03) return;

    uint16_t keyInfo = ((uint16_t)eapol[5] << 8) | eapol[6];
    bool hasAck     = (keyInfo & (1 << 7)) != 0;
    bool hasMic     = (keyInfo & (1 << 8)) != 0;
    bool hasSecure  = (keyInfo & (1 << 9)) != 0;
    bool hasInstall = (keyInfo & (1 << 6)) != 0;

    int slot = -1;
    if (hasAck && !hasMic && !hasInstall) {
        slot = 0; g_hs.hasM1 = true;
    } else if (!hasAck && hasMic && !hasInstall && !hasSecure) {
        slot = 1; g_hs.hasM2 = true;
    } else if (hasAck && hasMic && hasInstall) {
        slot = 2; g_hs.hasM3 = true;
    } else if (!hasAck && hasMic && !hasInstall && hasSecure) {
        slot = 3; g_hs.hasM4 = true;
    }

    if (slot >= 0 && len <= HS_MAX_FRAME_LEN) {
        g_hs.frames[slot].length = (uint16_t)len;
        memcpy(g_hs.frames[slot].data, buf, len);
        if (g_hs.hasM1 && g_hs.hasM2) {
            g_hs.completed = true;
        }
    }
}

#endif
