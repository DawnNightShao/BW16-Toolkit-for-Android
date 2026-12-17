/*
 * BW16 (RTL8720DN) Dual-Control (USB Serial + BLE UART) 2.4G/5G Wi-Fi Scanner
 *
 * Commands (via USB Serial 115200 or Android BLE Serial Terminal):
 *   help       - Show command list
 *   scan       - Scan both 2.4GHz & 5GHz Wi-Fi networks
 *   scan 2g    - Scan and show 2.4GHz networks only
 *   scan 5g    - Scan and show 5GHz networks only
 *   auto on    - Enable auto-scan every 10 seconds
 *   auto off   - Disable auto-scan
 *   info       - Show device MAC & status
 */

#include <WiFi.h>
#include "BLEDevice.h"

extern "C" {
#include "wifi_conf.h"
}

// Nordic UART Service (NUS) UUIDs - compatible with Android "Serial Bluetooth Terminal"
#define UART_SERVICE_UUID      "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_RX "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_TX "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"

#define BLE_DEV_NAME    "BW16-WiFi-Scan"
#define BLE_BUF_SIZE    240
#define BLE_CHUNK_LEN   20
#define MAX_AP_RECORDS  64

struct ApRecord {
    char ssid[33];
    uint8_t bssid[6];
    int32_t rssi;
    uint8_t channel;
    uint32_t security;
};

static ApRecord g_aps[MAX_AP_RECORDS];
static volatile int g_apCount = 0;
static volatile bool g_scanDone = false;

BLEService UartService(UART_SERVICE_UUID);
BLECharacteristic RxChar(CHARACTERISTIC_UUID_RX);
BLECharacteristic TxChar(CHARACTERISTIC_UUID_TX);
BLEAdvertData advData;
BLEAdvertData scnData;

volatile bool g_bleNotify = false;
String g_bleCmdQueue = "";
String g_serialBuf = "";

bool g_autoScan = false;
uint32_t g_lastAutoMs = 0;
const uint32_t AUTO_SCAN_INTERVAL_MS = 10000;

void sendOutput(const String& text) {
    Serial.print(text);

    if (BLE.connected(0) && g_bleNotify) {
        int len = text.length();
        for (int i = 0; i < len; i += BLE_CHUNK_LEN) {
            int rem = len - i;
            int chunkLen = (rem < BLE_CHUNK_LEN) ? rem : BLE_CHUNK_LEN;
            String chunk = text.substring(i, i + chunkLen);
            TxChar.writeString(chunk);
            TxChar.notify(0);
            delay(15);
        }
    }
}

void sendLine(const String& line = "") {
    sendOutput(line + "\r\n");
}

const char* securityToStr(uint32_t sec) {
    switch (sec) {
        case SECURITY_OPEN:            return "OPEN";
        case SECURITY_WEP_PSK:         return "WEP";
        case SECURITY_WPA_TKIP_PSK:    return "WPA-TKIP";
        case SECURITY_WPA_AES_PSK:     return "WPA-AES";
        case SECURITY_WPA2_AES_PSK:    return "WPA2-AES";
        case SECURITY_WPA2_TKIP_PSK:   return "WPA2-TKIP";
        case SECURITY_WPA2_MIXED_PSK:  return "WPA2-MIX";
        case SECURITY_WPA_WPA2_MIXED:  return "WPA/WPA2";
        case SECURITY_WPA3_AES_PSK:    return "WPA3";
        case SECURITY_WPA2_WPA3_MIXED: return "WPA2/WPA3";
        default:                       return "OTHER";
    }
}

rtw_result_t scanResultHandler(rtw_scan_handler_result_t* malloced_scan_result) {
    if (malloced_scan_result->scan_complete != RTW_TRUE) {
        rtw_scan_result_t* rec = &malloced_scan_result->ap_details;
        if (g_apCount < MAX_AP_RECORDS) {
            ApRecord& ap = g_aps[g_apCount];
            int ssidLen = rec->SSID.len;
            if (ssidLen > 32) ssidLen = 32;
            memcpy(ap.ssid, rec->SSID.val, ssidLen);
            ap.ssid[ssidLen] = '\0';
            if (ssidLen == 0) {
                strcpy(ap.ssid, "<Hidden>");
            }
            memcpy(ap.bssid, rec->BSSID.octet, 6);
            ap.rssi = rec->signal_strength;
            ap.channel = rec->channel;
            ap.security = rec->security;
            g_apCount++;
        }
    } else {
        g_scanDone = true;
    }
    return RTW_SUCCESS;
}

void sortApsByRssi() {
    for (int i = 0; i < g_apCount - 1; i++) {
        for (int j = i + 1; j < g_apCount; j++) {
            if (g_aps[j].rssi > g_aps[i].rssi) {
                ApRecord tmp = g_aps[i];
                g_aps[i] = g_aps[j];
                g_aps[j] = tmp;
            }
        }
    }
}

void runWifiScan(int bandFilter) {
    // bandFilter: 0 = All (2.4G+5G), 2 = 2.4G only, 5 = 5G only
    g_apCount = 0;
    g_scanDone = false;

    sendLine("[*] Scanning 2.4G/5G Wi-Fi...");
    if (wifi_scan_networks(scanResultHandler, NULL) != RTW_SUCCESS) {
        sendLine("[!] Wi-Fi scan failed to start.");
        return;
    }

    uint32_t startMs = millis();
    while (!g_scanDone && (millis() - startMs < 8000)) {
        delay(50);
    }

    sortApsByRssi();

    int shown = 0;
    int count24 = 0;
    int count5 = 0;
    char buf[160];

    sendLine("----------------------------------------------------------------");
    sendLine("Idx | Band | CH  | RSSI | Security  | BSSID             | SSID");
    sendLine("----------------------------------------------------------------");

    for (int i = 0; i < g_apCount; i++) {
        bool is5g = (g_aps[i].channel >= 36);
        if (is5g) count5++; else count24++;

        if (bandFilter == 2 && is5g) continue;
        if (bandFilter == 5 && !is5g) continue;

        shown++;
        snprintf(buf, sizeof(buf),
                 "%2d  | %s | %3d | %4ld | %-9s | %02X:%02X:%02X:%02X:%02X:%02X | %s",
                 shown,
                 is5g ? "5G  " : "2.4G",
                 g_aps[i].channel,
                 (long)g_aps[i].rssi,
                 securityToStr(g_aps[i].security),
                 g_aps[i].bssid[0], g_aps[i].bssid[1], g_aps[i].bssid[2],
                 g_aps[i].bssid[3], g_aps[i].bssid[4], g_aps[i].bssid[5],
                 g_aps[i].ssid);
        sendLine(String(buf));
    }

    sendLine("----------------------------------------------------------------");
    snprintf(buf, sizeof(buf), "Total: %d APs (2.4G: %d, 5G: %d), Shown: %d",
             g_apCount, count24, count5, shown);
    sendLine(String(buf));
}

void printHelp() {
    sendLine("=== BW16 Dual-Band (2.4G/5G) Wi-Fi Scanner ===");
    sendLine("Commands:");
    sendLine("  help      - Show this help");
    sendLine("  scan      - Scan all 2.4G + 5G networks");
    sendLine("  scan 2g   - Scan 2.4GHz networks only");
    sendLine("  scan 5g   - Scan 5GHz networks only");
    sendLine("  auto on   - Auto-scan every 10s");
    sendLine("  auto off  - Stop auto-scan");
    sendLine("  info      - Device MAC, BLE & status");
}

void printInfo() {
    byte mac[6];
    WiFi.macAddress(mac);
    char buf[96];
    snprintf(buf, sizeof(buf), "Wi-Fi MAC : %02X:%02X:%02X:%02X:%02X:%02X",
             mac[0], mac[1], mac[2], mac[3], mac[4], mac[5]);
    sendLine(String(buf));
    sendLine(String("BLE Name  : ") + BLE_DEV_NAME);
    sendLine(String("BLE State : ") + (BLE.connected(0) ? "Connected" : "Advertising"));
    sendLine(String("Auto Scan : ") + (g_autoScan ? "ON (10s)" : "OFF"));
}

void handleCommand(String cmd) {
    cmd.trim();
    cmd.toLowerCase();
    if (cmd.length() == 0) return;

    if (cmd == "help" || cmd == "?") {
        printHelp();
    } else if (cmd == "scan") {
        runWifiScan(0);
    } else if (cmd == "scan 2g" || cmd == "scan 2.4g") {
        runWifiScan(2);
    } else if (cmd == "scan 5g") {
        runWifiScan(5);
    } else if (cmd == "auto on") {
        g_autoScan = true;
        g_lastAutoMs = millis();
        sendLine("[*] Auto-scan enabled (10s interval).");
    } else if (cmd == "auto off") {
        g_autoScan = false;
        sendLine("[*] Auto-scan disabled.");
    } else if (cmd == "info") {
        printInfo();
    } else {
        sendLine("[?] Unknown command: " + cmd + " (type 'help')");
    }
}

void bleWriteCB(BLECharacteristic* chr, uint8_t connID) {
    (void)connID;
    if (chr->getDataLen() > 0) {
        g_bleCmdQueue += chr->readString();
        if (!g_bleCmdQueue.endsWith("\n")) {
            g_bleCmdQueue += "\n";
        }
    }
}

void bleNotifCB(BLECharacteristic* chr, uint8_t connID, uint16_t cccd) {
    (void)chr;
    (void)connID;
    g_bleNotify = (cccd & GATT_CLIENT_CHAR_CONFIG_NOTIFY) != 0;
}

void setupBleUart() {
    advData.addFlags(GAP_ADTYPE_FLAGS_LIMITED | GAP_ADTYPE_FLAGS_BREDR_NOT_SUPPORTED);
    advData.addCompleteName(BLE_DEV_NAME);
    scnData.addCompleteServices(BLEUUID(UART_SERVICE_UUID));

    RxChar.setWriteProperty(true);
    RxChar.setWritePermissions(GATT_PERM_WRITE);
    RxChar.setWriteCallback(bleWriteCB);
    RxChar.setBufferLen(BLE_BUF_SIZE);

    TxChar.setReadProperty(true);
    TxChar.setReadPermissions(GATT_PERM_READ);
    TxChar.setNotifyProperty(true);
    TxChar.setCCCDCallback(bleNotifCB);
    TxChar.setBufferLen(BLE_BUF_SIZE);

    UartService.addCharacteristic(RxChar);
    UartService.addCharacteristic(TxChar);

    BLE.init();
    BLE.configAdvert()->setAdvData(advData);
    BLE.configAdvert()->setScanRspData(scnData);
    BLE.configServer(1);
    BLE.addService(UartService);
    BLE.beginPeripheral();
}

void setup() {
    Serial.begin(115200);
    delay(300);

    // Initialize Wi-Fi driver in STA mode
    WiFi.status();

    // Initialize BLE UART Service
    setupBleUart();

    sendLine("");
    sendLine("BW16 2.4G/5G Wi-Fi Scanner Ready! (USB 115200 + BLE: " BLE_DEV_NAME ")");
    printHelp();
}

void loop() {
    while (Serial.available()) {
        char c = (char)Serial.read();
        if (c == '\r' || c == '\n') {
            if (g_serialBuf.length() > 0) {
                String cmd = g_serialBuf;
                g_serialBuf = "";
                handleCommand(cmd);
            }
        } else {
            g_serialBuf += c;
        }
    }

    if (g_bleCmdQueue.length() > 0) {
        int nlIdx = g_bleCmdQueue.indexOf('\n');
        if (nlIdx >= 0) {
            String cmd = g_bleCmdQueue.substring(0, nlIdx);
            g_bleCmdQueue = g_bleCmdQueue.substring(nlIdx + 1);
            handleCommand(cmd);
        }
    }

    if (g_autoScan && (millis() - g_lastAutoMs >= AUTO_SCAN_INTERVAL_MS)) {
        g_lastAutoMs = millis();
        runWifiScan(0);
    }

    delay(20);
}
