# AirSIM Android 远程客户端 0.1.3 测试版（自有 Relay 身份）

> 后续版本：`0.2.0` 已同步上游 0.9.10 并加入 E2E 短信与 SIM 选择，见
> [`airsim-remote-0.2.0-test1.md`](airsim-remote-0.2.0-test1.md)。

日期：2026-12-04。仅构建 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

## 本版修正

0.1.2 测试版把 Relay 地址和云端身份藏在配对响应里，客户端没有「云端 Relay」设置页，
这是对 iPhone 行为的偏离。0.1.3 改为与 iPhone 相同的模型：

- 客户端在「设置 → 云端 Relay」编辑并保存自己的 Relay 地址；
- 客户端生成并保存自己的 `device_id`／`device_secret`，直接调用
  `/v1/devices/register` 注册，不再借用主机已经持有的身份；
- 配对时把这份注册交给主机，主机按该身份上报心跳、来电、短信和命令
  （`client_platform=android`、`cloud_takeover`）；
- 云端配对与 iPhone 二选一：主机只保留一份云端注册。Android 客户端接管后，
  原 iPhone 需要重新配对；建议先在 iPhone 删除该主机记录，避免其自动重新注册；
- 只勾选「仅本地配对」时，主机不改写已有 iPhone／Relay 注册，客户端只能走局域网；
- 保存新的 Relay 地址或更换身份后，必须重新配对主机；
- 新增「云端连接自检」：Relay 服务身份、本机注册、Agent 心跳、事件队列，
  不发起通话，也不改变当前连接模式。

## 部署顺序

1. **Relay Worker**：部署当前 `push-relay-worker/src`，包含
   `/v1/client/events`、tokenless Android 注册、`client_platform=android` 校验和
   `ALLOWED_ANDROID_BUNDLE_ID`（默认 `com.airsim.remote`）。
2. **Android 主机（Standalone 或 AVF）**：Standalone 更新为识别
   `client_platform=android` 并返回 `cloud_takeover` 的构建；AVF 同时更新
   `module/module-agent`，使 `/api/android/pair/register` 接受无 APNs token 的
   Android 客户端注册。旧主机不会接管注册，客户端会提示改用「仅本地配对」。
3. **AirSIM.apk**：在设置保存 Relay 地址并确认注册成功，然后重新配对主机。

旧 Worker 会拒绝无 APNs token 的注册或对 `/v1/client/events` 返回 404；旧主机不返回
`cloud_takeover`。

## 安全与限制

- 客户端与主机共享同一份云端身份，等价于 iPhone 与主机的关系；泄露客户端即暴露主机
  的云端命令权限。
- Relay 只接受可信 HTTPS，客户端不提供关闭证书校验的选项。
- Android 没有 APNs；来电、短信、通话状态依赖前台服务轮询事件队列，OEM 强停或省电
  限制下不能承诺与 iOS 相同的后台唤醒。
- 端到端加密短信只有 iPhone 持有解密密钥；Android 客户端暂不接收这类短信。
- 未实现云端媒体早期媒体、通话录音和多 SIM 选择界面。
- 未进行真实自建 Relay、双机运营商通话、WSS 音频、锁屏和 OEM 音频验收。

## 验证

- `./android/airsim-remote/test.sh`：协议、云端身份、配对接管、APK 清单通过
- `(cd push-relay-worker && npm test && npm run check)`：无 APNs token 的 Android
  注册、事件队列和 APNs 跳过路径通过
- `./android/phone-control-app/test.sh`：主机注册校验与配对断言通过
- `(cd module/module-agent && go test ./...)`：AVF Agent 接受无 APNs token 的
  Android 注册并报告 `client_platform=android` 通过
- 未执行真机安装、运营商通话或真实 Relay 部署。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`0.1.3 (4)`
- `minSdk 29`，`targetSdk 35`
- 测试签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
