# AirSIM Android 远程客户端 1.0.1 正式版

日期：2026-12-16。仅发布 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

- 发布：[`airsim-remote-v1.0.1`](https://github.com/GameXG/AirSIM/releases/tag/airsim-remote-v1.0.1)（Latest，非 prerelease）
- 资产：`AirSIM.apk`，1,815,123 bytes，SHA-256 `1b1d7b9e4a92b1f0ffb270aa0f6fd69169cc4707e06967fbc4f05c7cfece421a`

## 本版修复：无法发短信

1.0.0 的 Relay 模式使用旧版 `POST /v1/commands/enqueue`，Worker 会忽略客户端携带的
`target_agent_id`，依赖当前连接的 Agent 反查目标；且客户端把命令入队成功当成短信已发出，
不等待主机执行结果。在主机命令 WebSocket 未连接、只走 HTTP 轮询或目标解析失败时，短信
可能留在队列或发给错误目标，客户端却显示发送成功。

1.0.1 改为与 iPhone 相同的 v2 路径：

- 拨号、短信、DTMF 使用 `/v2/commands/enqueue` 并显式携带 `target_agent_id`；
- 短信等待 `/v2/commands/result` 的主机结果，只有 `status=completed` 且
  `result.sent=true` 才在客户端显示已发送；
- 主机失败时显示真实原因，例如缺少 `SEND_SMS` 权限、未选择默认短信 SIM、所选 SIM 不可用；
- 95 秒无回执则提示确认主机是否已发出，不重复发送；
- 这同时修复了 Relay 多 Agent／轮询场景下旧 v1 目标解析的问题。

若主机提示缺少短信权限或默认短信 SIM，需在安卓主机上授权短信并选择 SIM；客户端会把
主机错误原样展示，不再误报成功。

## Relay 默认值

未保存 Relay 时，设置页探测作者 Relay `https://airsim-push.remotepilot.site/healthz`：
仅当返回 `capabilities.android_client_events=1` 才默认填入作者地址；若当前线上 Relay 仍是
0.2.1 且未声明该能力，或探测失败，则保持空白并展示具体原因。手动填写其他 Relay 始终
覆盖默认值；保存后仍需重新配对主机以接管云端注册。

## 同步上游 0.9.11

- 配对支持安装级 `pairing_client_id`：客户端只在主机 `/pair/v1/info` 声明能力时发送，
  重新配对同一台手机时主机更新原记录，不累积旧凭据。
- 配对响应读取 `device_name` 作为显示提示；409 `call_in_progress` 显示明确提示。
- 合并上游 Relay 并发短信去重（`claimSMSDelivery`），并保留 Android 客户端加密信封队列。
- 合并上游短信通知预览／真实短信合并、SIM 元数据、VoWLAN 多地址监听、配对回执与设备
  记录修复；Android 客户端继续拒绝无信封的伪造明文并自动去除运营商短信尾部 NUL 填充。
- 上游 iOS 218 / Android 157 源码、测试和文档已同步。

## 升级

- 版本：`1.0.1 (9)`，release 变体、`debuggable=false`。
- 沿用 `CN=AirSIM Remote Debug` 签名，1.0.0 可通过应用内更新或直接覆盖安装，保留配对、
  E2E key、短信历史和录音。
- 已发布 tag `airsim-remote-v1.0.1`；已安装 1.0.0 的用户在检查更新时即可发现并下载。
- 需要同步部署当前 `push-relay-worker`（含 0.9.11 SMS 去重和客户端队列）；主机的短信
  权限与默认短信 SIM 仍需在安卓端配置。

## 验证

- `./android/airsim-remote/test.sh`：WAV、E2E、更新选择、配对接管（含 `pairing_client_id`）、
  Relay v2 短信目标与主机回执（成功、主机失败、未确认发送、超时）、作者 Relay
  `android_client_events` 能力与默认值判断、APK 清单
- `push-relay-worker npm test`：新版 SMS 去重与原有客户端队列
- `./android/phone-control-app/test.sh`、`./android-standalone/test.sh`、`go test ./...`
- 1.0.1 release APK 以 release 变体构建并核对 `debuggable=false`、签名、versionCode 和下载哈希
- 未执行真机 Relay 短信发送、系统覆盖安装和运营商验收；真实发送失败原因仍需以主机回执为准。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`1.0.1 (9)`
- `minSdk 29`，`targetSdk 35`
- 签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
- 大小：1,815,123 bytes
- SHA-256：`1b1d7b9e4a92b1f0ffb270aa0f6fd69169cc4707e06967fbc4f05c7cfece421a`
