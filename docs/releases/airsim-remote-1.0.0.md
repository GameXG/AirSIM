# AirSIM Android 远程客户端 1.0 正式版

日期：2026-12-15。仅发布 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

- 发布：[`airsim-remote-v1.0.0`](https://github.com/GameXG/AirSIM/releases/tag/airsim-remote-v1.0.0)（Latest，非 prerelease）
- 资产：`AirSIM.apk`，1,815,123 bytes，SHA-256 `7ecef0fe32521d3f68feb635a0019edfc2915d21dde530a0f900062985a89163`

## 版本内容

1.0 汇总此前 0.2.x 测试能力：

- 像 iPhone 一样使用另一台 Android 主机的通话、短信、PCM 双向音频、SIM 选择和来电／短信提醒。
- 客户端自有 Relay 地址与 `device_id`／`device_secret`，云端配对时接管主机云端注册（与 iPhone 二选一，原 iPhone 需重新配对）。
- 支持 Standalone 与 AVF 主机；AVF 走 `/api/android/pair/register`。
- E2E 加密短信：配对时协商 key，校验 `registration_proof` 后保存；Relay 只看到信封，客户端解密并拒绝伪造明文。
- SIM 选择：`sim_account` 拨号／短信，来电和短信显示 SIM 标签，云端自检检查 SIM 列表。
- 应用内更新：检查 `GameXG/AirSIM` 的 `airsim-remote-v*` release，提示后由 `dataSync` 前台服务下载，校验包名、versionCode、签名后调用系统 `PackageInstaller` 覆盖安装。
- 通话录音（默认关闭）：在 AirSIM 远程 PCM 链路上分轨录制上行／下行 WAV 到 App 私有目录；通话页可停止，设置页可播放和删除；不上传。
- Android 14 前台服务类型、`CallStyle` 通知、全屏来电降级、未知应用安装授权。

## 升级说明

- 本版 versionCode `8`、versionName `1.0.0`。
- 1.0 是 **GitHub 直装渠道正式版**，不是 Google Play／应用商店发布包。
- 为让已安装的 0.2.0 测试版能够保留配对、E2E key 和短信历史直接覆盖，本版沿用现有 `CN=AirSIM Remote Debug` 签名，但以 `release` 变体构建（`debuggable=false`）。签名与 0.2.0 发布资产一致；未更换为独立正式发布证书。
- 0.2.0 没有应用内更新器，需要手动安装一次 1.0；1.0 起可使用后续自动更新。
- 1.0 的更新器只接受更高 versionCode 且签名一致的 APK；不同签名构建不能覆盖，需由用户决定是否卸载，卸载会清除本机配对和 E2E key。

## 部署前提

- Relay Worker 需包含 `/v1/client/events`（含加密短信信封）、无 APNs token 的 Android 注册、`client_platform=android` 校验和 `e2e_sms` 能力。
- 主机需包含客户端云配对接管；AVF 主机需更新 Linux Agent。E2E 仅支持 Standalone 主机。
- 未部署 Relay、未发布主机 APK 或 Agent；这些需单独升级。

## 验证

- `./android/airsim-remote/test.sh`：协议、E2E、SIM、更新选择、WAV 头、配对接管、APK 清单
- 上游 0.9.10 合并后的 host／standalone／Worker／Go 测试与 iOS 模拟器构建已通过（详见前序版本记录）
- 1.0 正式版 APK 以 release 变体构建并核对 `debuggable=false`、签名、versionCode 和下载哈希
- 未执行真机运营商通话、E2E 解密、录音播放、锁屏／OEM 音频和系统安装器覆盖安装验收

## 包信息

- 包名：`com.airsim.remote`
- 版本：`1.0.0 (8)`
- `minSdk 29`，`targetSdk 35`
- 签名：`CN=AirSIM Remote Debug`（与 0.2.0 发布资产相同）
- APK 资产名：`AirSIM.apk`
- SHA-256：`7ecef0fe32521d3f68feb635a0019edfc2915d21dde530a0f900062985a89163`
