# AirSIM Android 远程客户端 0.2.0 测试版（同步上游 0.9.10）

日期：2026-12-13。仅构建 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

- 发布：[`airsim-remote-v0.2.0-test1`](https://github.com/GameXG/AirSIM/releases/tag/airsim-remote-v0.2.0-test1)（prerelease）
- 资产：`AirSIM.apk`，SHA-256 `77a0faac64a54d40e1c60d75a7da828bda96473751db0c848f785bd9cfffe5df`

## 上游同步

已合并 `kai-wu-cortex/AirSIM` `develop` 的 101 个提交（AirSIM 0.9.10，iOS 217 /
Android 156），保留 Android 远程客户端与自有 Relay 身份。合并后的工具链、Android 主机、
Worker 和 Agent 测试均按上游当前源码运行。

## 本版新增能力

- **端到端加密短信（E2E SMS）**：与 iPhone 相同，在云端配对时生成独立 256-bit key，
  只放进密封配对 claim；先校验主机的 `registration_proof`，通过后才保存。Relay 只转发
  `{v,kid,n,ct}` 信封，客户端解密后显示正文、发送者和 SIM 标签；没有信封但主机已有密钥
  的明文短信会被拒绝。
- **密钥轮换**：更换 Relay 地址会清空旧 key；重新云端配对没有 key 时关闭加密；保留短期
  旧 key 以读取延迟到达的加密短信。
- **SIM 选择**：通话页显示主机上报的卡槽，选择后拨号和短信携带 `sim_account`；来电
  通知、通话页和短信气泡显示 `SIM N`。
- **云端自检**：新增 SIM 卡槽确认；旧 Worker 不返回加密能力时不会假装已加密。
- **配对回执**：验证 `registration_proof`，确认主机保存的正是本次密封注册（包含 E2E key），
  不把控制／PCM 网关就绪与短信注册混为一谈。
- **短信身份**：本地历史使用 `agent_id + delivery_id`，避免多主机或双卡投递 ID 冲突。

## 部署顺序

1. **Relay Worker**：部署当前 `push-relay-worker/src`，包含 `/v1/client/events`、
   tokenless Android 注册、`e2e_sms` 能力和加密短信信封入队。
2. **Android 主机**：Standalone 更新为包含 `E2EPairingKey`、`E2EKeyStore`、
   `registration_proof` 与 `client_platform=android` 接管的构建；AVF 同时更新
   `module/module-agent` 的无 APNs Android 注册支持（AVF 暂不支持 E2E key）。
3. **AirSIM.apk**：保存 Relay 地址并确认注册，然后重新云端配对以协商 E2E key。

只完成 local-only 配对、旧 Worker 或旧主机时不会启用加密短信；客户端仍可用局域网或
明文 cloud SMS，不会把未加密内容当作已加密。

## 安全与限制

- E2E key 由客户端私有存储；Relay、主机日志和通知都不显示 key 或短信明文。
- 只支持 Standalone 主机的 E2E；AVF Linux Agent 目前丢弃 `e2e_key`。不支持时客户端
  显示“云端短信未加密”。
- 与 iPhone 二选一：主机同一时间只保留一份云端注册；Android 客户端接管后原 iPhone
  需要重新配对。
- Android 无 APNs，来电／短信依赖前台服务轮询；OEM 强停或省电限制下不承诺与 iOS
  相同的后台唤醒。
- 未实现云端早期媒体、通话录音和完整多主机 SMS 时间线。
- 未进行真实双机、运营商通话、E2E 真机解密、锁屏和 OEM 音频验收。

## 验证

- `./android/airsim-remote/test.sh`：协议、云端身份、E2E 向量、配对接管与 APK 清单
- `(cd push-relay-worker && npm test && npm run check)`：加密信封 client-event 与
  无 APNs token 注册
- `./android/phone-control-app/test.sh`：上游 0.9.10 主机测试与配对断言
- `(cd module/module-agent && go test ./...)`：AVF Tokenless Android 注册
- 未执行真机安装、运营商通话、真实 Relay 部署或 E2E 真机解密。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`0.2.0 (5)`
- `minSdk 29`，`targetSdk 35`
- 测试签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
