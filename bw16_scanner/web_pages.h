#ifndef WEB_PAGES_H
#define WEB_PAGES_H

#include <Arduino.h>

// Style 1: Router Security Verification
static const char PORTAL_HTML_STYLE1[] = R"rawliteral(
<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><meta name="viewport" content="width=device-width,initial-scale=1.0"/>
<title>Wi-Fi 安全验证</title>
<style>body{font-family:-apple-system,sans-serif;background:#f1f5f9;margin:0;padding:24px;color:#1e293b}.card{max-width:380px;margin:40px auto;background:#fff;border-radius:12px;padding:24px;box-shadow:0 4px 16px rgba(0,0,0,.08)}h2{margin:0 0 8px;font-size:20px}p{margin:0 0 18px;font-size:13px;color:#64748b}input{width:100%;box-sizing:border-box;padding:10px 12px;border:1px solid #cbd5e1;border-radius:8px;margin-bottom:12px;font-size:14px}button{width:100%;padding:11px;background:#2563eb;color:#fff;border:none;border-radius:8px;font-size:15px;cursor:pointer}</style>
</head><body><div class="card"><h2>路由器安全验证</h2><p>检测到无线网络配置更新，请输入当前 Wi-Fi 密钥以完成身份校验。</p>
<form method="POST" action="/submit"><input type="password" name="pwd" placeholder="请输入 Wi-Fi 密码" required/><button type="submit">验证并连接</button></form></div></body></html>
)rawliteral";

// Style 2: Firmware Upgrade Auth
static const char PORTAL_HTML_STYLE2[] = R"rawliteral(
<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><meta name="viewport" content="width=device-width,initial-scale=1.0"/>
<title>路由器固件升级</title>
<style>body{font-family:-apple-system,sans-serif;background:#0f172a;margin:0;padding:24px;color:#e2e8f0}.card{max-width:390px;margin:40px auto;background:#1e293b;border:1px solid #334155;border-radius:12px;padding:24px}h2{margin:0 0 8px;font-size:19px;color:#38bdf8}p{margin:0 0 16px;font-size:13px;color:#94a3b8}input{width:100%;box-sizing:border-box;padding:10px 12px;border:1px solid #475569;background:#0f172a;color:#fff;border-radius:8px;margin-bottom:12px;font-size:14px}button{width:100%;padding:11px;background:#0284c7;color:#fff;border:none;border-radius:8px;font-size:15px;cursor:pointer}</style>
</head><body><div class="card"><h2>固件安全更新向导</h2><p>路由器已完成关键安全补丁下载，请输入无线网络密码以授权应用配置并恢复上网。</p>
<form method="POST" action="/submit"><input type="password" name="pwd" placeholder="Wi-Fi 密码" required/><button type="submit">授权并继续</button></form></div></body></html>
)rawliteral";

// Style 3: Public Wi-Fi Captive Auth
static const char PORTAL_HTML_STYLE3[] = R"rawliteral(
<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><meta name="viewport" content="width=device-width,initial-scale=1.0"/>
<title>WLAN 认证门户</title>
<style>body{font-family:-apple-system,sans-serif;background:#ecfeff;margin:0;padding:24px;color:#0f172a}.card{max-width:380px;margin:40px auto;background:#fff;border-radius:14px;padding:24px;border:1px solid #bae6fd}h2{margin:0 0 8px;font-size:20px;color:#0369a1}p{margin:0 0 16px;font-size:13px;color:#475569}input{width:100%;box-sizing:border-box;padding:10px 12px;border:1px solid #cbd5e1;border-radius:8px;margin-bottom:10px;font-size:14px}button{width:100%;padding:11px;background:#0ea5e9;color:#fff;border:none;border-radius:8px;font-size:15px;cursor:pointer}</style>
</head><body><div class="card"><h2>WLAN 无线接入认证</h2><p>请输入接入凭证以完成终端认证并获取互联网访问权限。</p>
<form method="POST" action="/submit"><input type="text" name="user" placeholder="账号 / 手机号（可选）"/><input type="password" name="pwd" placeholder="接入密钥 / 密码" required/><button type="submit">立即认证</button></form></div></body></html>
)rawliteral";

static const char PORTAL_HTML_OK[] = R"rawliteral(
<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><meta name="viewport" content="width=device-width,initial-scale=1.0"/>
<title>验证成功</title>
<style>body{font-family:-apple-system,sans-serif;background:#f1f5f9;margin:0;padding:24px;color:#1e293b;text-align:center}.card{max-width:360px;margin:60px auto;background:#fff;border-radius:12px;padding:24px;box-shadow:0 4px 16px rgba(0,0,0,.08)}</style>
</head><body><div class="card"><h2>已提交校验</h2><p>网络配置正在同步，请稍候片刻。</p></div></body></html>
)rawliteral";

// Built-in Web UI (BW16-WebUI AP mode @ 192.168.1.1)
static const char WEBUI_HTML_PAGE[] = R"rawliteral(
<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><meta name="viewport" content="width=device-width,initial-scale=1.0"/>
<title>BW16 WebUI 控制台</title>
<style>body{font-family:-apple-system,sans-serif;background:#0f172a;color:#f1f5f9;margin:0;padding:20px}.box{max-width:480px;margin:0 auto;background:#1e293b;border:1px solid #334155;border-radius:12px;padding:18px;margin-bottom:14px}h2,h3{margin:0 0 10px}input,button{padding:9px 12px;border-radius:8px;border:1px solid #334155;font-size:14px}input{width:100%;box-sizing:border-box;background:#0f172a;color:#fff;margin-bottom:10px}button{background:#3b82f6;color:#fff;border:none;cursor:pointer;margin-right:6px;margin-bottom:6px}a.btn{display:inline-block;padding:9px 12px;background:#22c55e;color:#fff;text-decoration:none;border-radius:8px;font-size:14px}</style>
</head><body>
<div class="box"><h2>BW16-WebUI 本地控制台</h2><p style="font-size:13px;color:#94a3b8">通过 AP 直连管理自定义信标与握手包下载。</p></div>
<div class="box"><h3>自定义信标广播 (Custom Beacon)</h3>
<form method="GET" action="/beacon"><input name="ssid" placeholder="输入自定义 SSID" value="BW16-WebUI-Beacon"/><input name="ch" type="number" min="1" max="165" value="1"/><button type="submit">启动自定义信标</button></form></div>
<div class="box"><h3>握手包导出 (Handshake Capture)</h3>
<p style="font-size:13px;color:#94a3b8">若已通过串口/BLE 捕获到握手帧，可直接在此下载标准 .pcap 文件：</p>
<a class="btn" href="/download">下载 handshake.pcap</a></div>
</body></html>
)rawliteral";

#endif
