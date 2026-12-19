# BW16 Dual-Band Wireless Toolkit

基于 **Ai-Thinker BW16 (RTL8720DN)** 的无屏幕 2.4G/5G 双频无线诊断与安全测试工具，支持 **USB 串口 (115200)** 与 **BLE 蓝牙 (`BW16-WiFi-Scan`)** 双通道控制，配套即开即用的网页控制台（支持 Web Serial / Web Bluetooth）。

> **免责声明**：本项目仅供授权网络诊断、安全研究与教学实验使用，请勿用于任何未授权的第三方网络或设备。

---

## 目录结构

```text
bw16/
├── bw16_scanner/            # BW16 (RTL8720DN) Arduino 固件源码
│   ├── bw16_scanner.ino     # 主程序与双通道指令引擎
│   ├── wifi_cust_tx.h/.cpp  # 802.11 原始管理帧构建与发射
│   ├── handshake_capture.h  # EAPOL 4 次握手帧解析与静态捕获缓冲
│   ├── DNSServer.h/.cpp     # 基于 lwIP UDP 的轻量级本地 DNS 服务
│   └── web_pages.h          # Captive Portal (3 套样式) 与内置 WebUI 页面
├── web_tester/
│   └── index.html           # 网页端控制台（简单模式 / 专业模式，无需后端）
└── android_app/             # Android 原生控制台客户端（全功能同步 + .pcap 导出）
```

---

## 预编译下载 (Releases)

可直接前往 [Releases](https://github.com/DawnNightShao/BW16-Toolkit-for-Android/releases) 下载 `v1.0.0` 预编译产物：
- **`bw16_scanner_km0_km4_image2.bin`**：BW16 (RTL8720DN) 最新编译固件镜像
- **`BW16-Scanner-v1.0.0.apk`**：Android 客户端安装包（支持 BLE / USB OTG 串口、目标点选、逻辑锁与 `.pcap` 导出）
- **`web_tester.html`**：独立网页端控制台（Chrome / Edge 直接打开即可使用）

---

## 核心功能

### 1. Wi-Fi 扫描与监视
- **快速扫描 (`scan [2g|5g]`)** & **自动扫描 (`auto on|off`)**：支持 2.4G / 5G 双频 AP 扫描与信号排序。
- **深度扫描 (`deepscan [2g|5g]`)**：混杂模式逐信道扫描，发现隐藏 SSID 与弱信号热点。
- **信道监视器 (`monitor [ch|2g|5g|all]`)**：实时统计各信道总包数、管理帧、数据帧、控制帧与异常解除认证帧，网页端自动绘制柱状图并给出最空闲/最拥堵信道提示。
- **攻击帧检测 (`detect [ch|2g|5g|all]` / `detect summary`)**：实时监听 Deauth / Disassoc 管理帧告警，并统计疑似受攻击的 AP。

### 2. 无线测试与诊断（授权实验用）
- **解除认证 / 解除关联测试 (`deauth start` / `disassoc start`)**：向已选目标发送管理帧测试（WPA3 强制启用 PMF 管理帧保护，对 WPA3 网络免疫）。
- **信标帧广播 (`beacon random|clone|custom`)**：支持随机 SSID 洪水、克隆选中 AP、或自定义 SSID/信道广播，并实时回报当前广播名称与信道。
- **信道干扰 (`interfere start`)**：多信道克隆目标 Beacon 与 Probe Response 帧。
- **广播黑洞 (`bbh start`)**：全信道发送篡改 SSID 的信标与探测响应帧。
- **AP 负载测试 (`dos start`)**：随机 MAC 发送开放认证与关联请求帧。

### 3. 握手包抓取、Captive Portal 与 WebUI
- **WPA/WPA2 握手包抓取 (`capture start [active|passive|high]`)**：支持主动、被动、高效 3 种模式，同时捕获目标 **Beacon 帧** 与 **EAPOL M1–M4** 握手帧，支持网页端一键打包下载标准 `.pcap` 文件。
- **Captive Portal (`portal start [1-3] [ssid] [ch]`)**：内置 3 套认证页样式（路由器安全验证 / 固件升级向导 / WLAN 认证门户）与本地 DNS 重定向（`192.168.1.1`），支持 `portal passwords` 查看提交记录。
- **内置 WebUI (`webui start`)**：开启 `BW16-WebUI`（密码 `1234567890`），支持连接 AP 后在 `http://192.168.1.1/download` 直接下载 `.pcap` 握手包。

### 4. BLE 蓝牙广播测试
- **自定义 BLE 信标 (`ble beacon <name>`)** 与 **多平台弹窗测试 (`ble spam <all|apple|android|win|samsung>`)**。
- 支持 `ble stop` 一键恢复正常 `BW16-WiFi-Scan` BLE UART 串口服务。

---

## 网页控制台 ([web_tester/index.html](web_tester/index.html))

使用桌面版 **Chrome** 或 **Edge** 直接打开 `web_tester/index.html` 即可使用，提供两种模式一键切换：
- **简单模式（傻瓜向导）**：3 步引导流程（连接设备 → 扫描点选目标 → 场景化一键卡片），每张卡片自带独立「停止」按钮与运行状态指示。
- **专业模式（完整控制台）**：包含 5 个专业标签页、完整参数控制、自定义指令输入与原始终端日志。
- **安全与逻辑锁**：未连接设备、未选择目标 AP、未捕获握手帧或任务未运行时，对应按钮自动锁定防误触。

---

## Android 客户端 ([android_app](android_app))

- 支持 **BLE (`BW16-WiFi-Scan`)** 与 **USB OTG 串口** 双通道控制。
- 同步集成快速/深度扫描、点击卡片勾选目标、全局状态栏、四层逻辑锁、全套无线测试按钮、自定义指令输入以及 `.pcap` 握手包导出（保存到应用下载目录）。
- 命令行编译（需 JDK 17、Android SDK 与 Gradle 8.7）：
  ```powershell
  cd .\android_app
  gradle assembleDebug
  ```

---

## 编译与烧录

### 环境要求
- **开发板包**：Realtek AmebaD **3.1.7**（Board Manager URL: `https://github.com/ambiot/ambd_arduino/raw/master/Arduino_package/package_realtek.com_amebad_index.json`）
- **目标板型 (FQBN)**：`realtek:AmebaD:Ai-Thinker_BW16`

### 使用 `arduino-cli` 编译与烧录
```powershell
# 编译固件
arduino-cli compile --fqbn realtek:AmebaD:Ai-Thinker_BW16 .\bw16_scanner

# 按住 BW16-Kit 上的 Burn 按键不放 -> 按一下 RST 松开 -> 松开 Burn 进入下载模式，然后烧录（以 COM6 为例）
arduino-cli upload -p COM6 --fqbn realtek:AmebaD:Ai-Thinker_BW16 .\bw16_scanner
```
烧录完成后按一下 **RST** 重启即可使用。

---

## 常用指令速查

| 指令 | 说明 |
| :--- | :--- |
| `scan [2g\|5g]` / `deepscan [2g\|5g]` | 快速扫描 / 逐信道深度扫描 |
| `select <1,2,..|clear>` / `targets` | 选择目标 AP / 查看已选目标 |
| `monitor [ch\|2g\|5g\|all]` | 启动信道数据包速率监视 |
| `detect [ch\|2g\|5g\|all]` / `detect summary` | 启动攻击帧检测 / 查看统计汇总 |
| `deauth start` / `disassoc start` | 对已选目标发送解除认证 / 解除关联帧 |
| `beacon random\|clone\|custom <ssid> [ch]` | 随机 / 克隆 / 自定义 SSID 信标广播 |
| `interfere start` / `bbh start` / `dos start` | 信道干扰 / 广播黑洞 / Auth-Assoc 测试 |
| `capture start [active\|passive\|high]` / `dump` | 抓取握手包 / 导出 Beacon+EAPOL 帧 |
| `portal start [1-3] [ssid] [ch]` / `passwords` | 启动多样式 Captive Portal / 查看记录 |
| `webui start\|stop` | 启动或停止 `BW16-WebUI` AP |
| `ble beacon <name>` / `ble spam <...>` / `ble stop` | BLE 广播测试与恢复 UART 广播 |
| `stop` / `info` / `help` | 停止当前任务 / 设备与内存状态 / 帮助 |

---

## 参考与鸣谢
- 功能设计与 802.11 帧注入思路参考自 [FlyingIceyyds/BW16-Tools](https://github.com/FlyingIceyyds/BW16-Tools)。
