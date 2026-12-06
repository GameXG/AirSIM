# AirSIM Android 远程客户端 0.1.2 测试版（Relay）

> 历史记录：该版本复用主机云端身份，已被
> [`0.1.3`](airsim-remote-0.1.3-test1.md) 的自有 Relay 身份与配对接管取代。

日期：2026-12-04。仅发布 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

## 本版能力

- 自建 Relay 与 Cloudflare Relay 使用同一套客户端协议。
- 连接模式：自动（局域网优先，失败回退 Relay）、仅局域网、仅 Relay。
- Relay 复用主机已配置的云端 `relay_url`／`device_id`／`device_secret`，不需要在 Relay 再注册一台 Android 客户端。
- Relay 事件队列新增：
  - 主机来电；
  - 通话状态；
  - 普通明文短信。
- Relay 命令与媒体：
  - 拨号、短信、DTMF、接听／拒接／挂断；
  - WSS PCM 双向音频，角色复用 `iphone`；
  - 来电通知携带 Relay 通话描述，冷启动通知操作仍可接听／拒接。
- Android 14 前台服务、`microphone|remoteMessaging` 音频服务、全屏来电降级保持。

## 部署顺序

本版不能只替换 APK：

1. **Relay Worker**：部署当前 `push-relay-worker/src`，包含
   `POST /v1/client/events`、`client-events` Durable Object 方法和来电／短信事件入队。
   Cloudflare 与 `self-hosted` 入口共用代码；自行替换 Worker 时不要把事件队列接到旧版本。
2. **Android Standalone 主机**：更新到包含 `airsim_remote_client` 和
   `pairing_remote_client_relay_shared` 的构建。主机必须已启用云端 Relay；只完成
   local-only 配对的主机没有可共享的 Relay 身份。
3. **AirSIM.apk**：重新配对主机，或使用已保存的旧配对后重新配对以取得 Relay 凭据；
   在设置中选择自动／局域网／Relay。

旧 Worker 对 `/v1/client/events` 返回 404，客户端会提示
“Relay 版本不支持 Android 客户端事件队列，请部署新版 Worker”。旧主机不会共享
Relay 身份，客户端只能使用局域网。

## 安全与限制

- 客户端复用主机云端 `device_id`／`device_secret`，等价于受信任的已配对客户端；
  该凭据在加密配对响应中传递并保存在客户端私有存储。泄露客户端会暴露主机的云端命令权限。
- Android 不使用 APNs；Relay 事件依赖前台服务轮询。没有 FCM，OEM 强停或系统省电限制
  下不能承诺与 iPhone 相同的后台唤醒。
- Relay 必须是可信 HTTPS；客户端校验证书和主机名，不提供关闭校验选项。
- 端到端加密短信只有 iPhone 持有解密密钥，Android 远程客户端暂不接收这类短信。
- 未完成真实自建 Relay、双机运营商通话、WSS 音频、锁屏和 OEM 音频验收。

## 验证

- `./android/airsim-remote/test.sh`
- `(cd push-relay-worker && npm test)`：80 项通过
- `(cd push-relay-worker/self-hosted && npm test)`：5 项通过，含真实 workerd 双工 PCM
- `./android/phone-control-app/test.sh`
- `./android-standalone/test.sh`

自动化通过不代表真实 Relay 部署、运营商通话或音频质量已通过。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`0.1.2 (3)`
- `minSdk 29`，`targetSdk 35`
- 测试签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
