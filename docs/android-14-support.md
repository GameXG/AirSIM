# Android 14 支持与验收边界

日期：2026-12-02。适用于共享的 `android/phone-control-app` 与推荐的
`android-standalone`（内置 Agent）。本文说明 Android 14（API 34，targetSdk 35）
下配对、通话和短信的代码路径、系统限制与验证结果；不把构建或模拟测试写成真机验收。

## 结论

- Android 10（API 29）到 Android 14（API 34）继续使用同一 APK、同一包名和同一套
  VoWLAN／VoBLE／Relay 协议，不需要 Android 14 专用版本。
- Android 15（API 35）是当前编译与目标版本；Android 14 兼容代码按 `SDK_INT >= 34`
  分支，不降低 `targetSdk` 来规避系统限制。
- Android 14 的真机结果仍取决于目标 ROM 的默认电话角色、Shizuku、蓝牙、短信和
  厂商音频实现。自动化测试只证明策略与构建，不证明运营商通话或双向音频。

## 能力对照

| 能力 | Android 实现 | Android 14 关键条件 |
| --- | --- | --- |
| 首次配对／重新配对 | VoWLAN 六位码加密配对、手动 IP＋配对端口、VoBLE 六位码认证 | 同一 Wi‑Fi／热点；VoBLE 需要 `BLUETOOTH_CONNECT`、`BLUETOOTH_ADVERTISE` |
| 拨出电话 | `TelecomManager.placeCall` + `DefaultCallAccount` 指定卡 | `CALL_PHONE`；默认电话角色；`READ_PHONE_STATE` 读取通话卡 |
| 来电接听／拒接／挂断 | `InCallService` + `Call.answer()`／`disconnect()`，通知与锁屏来电页 | 默认电话角色；通知权限；全屏来电特殊访问为可选呈现条件 |
| DTMF | `Call.playDtmfTone()` | 默认电话角色 |
| 收发短信 | `SMS_RECEIVED` 广播、`SmsManager`、可选 `READ_SMS` 收件箱兜底 | `SEND_SMS`、`RECEIVE_SMS`；读取收件箱需 `READ_SMS` |
| 双卡短信 | `SmsManager.createForSubscriptionId`／旧系统兼容分支 | 读取默认短信 SIM 和卡槽信息 |
| 双向通话音频 | Shizuku／Root PCM 桥，`TYPE_TELEPHONY` 路由 | 与电话角色、Shizuku 授权和 OEM 音频实现相关，不是 Android 14 单独授予的权限 |
| 锁屏来电 | `USE_FULL_SCREEN_INTENT` + 高优先级来电渠道 + 通知动作 | 默认电话角色通常自动获得全屏权限；用户仍可在系统特殊访问中关闭 |
| 蓝牙直连 | BLE GATT，AES-256-GCM 控制与 G.711 μ-law 音频 | `BLUETOOTH_CONNECT`、`BLUETOOTH_ADVERTISE`；前台服务类型 `connectedDevice` |

## Android 14 行为变更处理

### 前台服务类型

Android 14 要求声明并向 `startForeground()` 传入类型：

- `StandaloneAgentService`、`VoWLANGatewayService`：`remoteMessaging`
- `VoBLEGatewayService`：`connectedDevice`

两个 Manifest 都声明 `FOREGROUND_SERVICE_REMOTE_MESSAGING`、
`FOREGROUND_SERVICE_CONNECTED_DEVICE` 和对应服务类型。`remoteMessaging` 不属于
Android 14 禁止从 `BOOT_COMPLETED` 启动的类型；`connectedDevice` 启动前检查蓝牙权限。

如果用户在服务启动后撤销 `BLUETOOTH_CONNECT`，Android 14 可能在
`startForeground()` 时拒绝 `connectedDevice`。`VoBLEGatewayService` 捕获该异常并
停止自身，记录 `voble_foreground_start_failed`，不会让整个 App 崩溃；用户重新授权后
可从首页再次启动。

### 全屏来电特殊访问

Android 14 将 `USE_FULL_SCREEN_INTENT` 改为受用户控制的特殊访问。默认电话角色通常
自动获得，但用户仍可关闭。AirSIM 的行为：

1. 通知仍使用 `CATEGORY_CALL`、来电渠道和接听／拒接动作；
2. 只有系统 `NotificationManager.canUseFullScreenIntent()` 为 true 时才设置全屏
   `PendingIntent`；
3. 未获授权时显示状态页提示和「打开全屏来电权限」入口，点击进入
   `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`；
4. 锁屏来电退化为可操作的横幅通知，不宣称自动亮屏或自动打开来电页。

### 通话通知

Android 12（API 31）起使用系统 `Notification.CallStyle` 展示来电和进行中通话；
Android 14 继续受益于系统通话通知排序和操作按钮。旧系统保留原有通知动作。

### 通知与运行时权限

Android 13 起必须请求 `POST_NOTIFICATIONS`；Android 14 不改变该运行时权限，但用户
拒绝后前台服务通知不会出现在通知栏。App 首次启动请求电话、短信、状态、号码、通知和
蓝牙权限；`READ_SMS` 作为可选收件箱兜底单独提示。设置页新增「Android 14 兼容与权限」
卡片，逐项显示全屏来电、通知、默认电话、电话、短信、蓝牙和前台服务类型，便于排查。

### 运行时注册广播

`BLUETOOTH_STATE_CHANGED` 和短信发送回执等运行时注册使用
`Context.RECEIVER_NOT_EXPORTED`（API 33+）。`SMS_RECEIVED` 仍由 Manifest 的
`BROADCAST_SMS` 保护；`BOOT_COMPLETED`、`MY_PACKAGE_REPLACED` 保持系统广播兼容。

### PendingIntent 与后台启动

通知、短信回执和 Terminal 恢复的 `PendingIntent` 均为不可变（`FLAG_IMMUTABLE`）。
AVF Terminal 恢复在 API 34+ 使用 `setPendingIntentCreatorBackgroundActivityStartMode`
和 `setPendingIntentBackgroundActivityStartMode`；旧系统走可点击通知，不调用不存在的
API。

### 默认电话角色与短信角色

Android 14 没有把 AirSIM 变成系统电话或短信 App 的自动通道。用户仍需把 AirSIM 设为
默认电话 App；短信发送使用普通 `SEND_SMS` 权限，不要求默认短信角色。小米等 ROM 若
过滤非默认短信 App 的 `content://sms`，继续使用可选 `READ_SMS` 或已授权的 Shizuku
shell 查询，不绕过系统签名限制。

## 验证

已执行的自动化：

```sh
export ANDROID_SDK_ROOT=/path/to/android-sdk
./android-standalone/test.sh
```

覆盖：

- `Android14Compatibility` 的 API 33／34 边界、全屏权限降级和 CallStyle 选择；
- 两个 Manifest 的前台服务类型、`BIND_INCALL_SERVICE`、`BROADCAST_SMS` 保护；
- 构建产物 targetSdk ≥ 34，Standalone 三个前台服务类型 exact match；
- 既有的配对加密、通话归属、短信发送／接收、PCM、VoBLE 和 Relay 测试。

```sh
./android-standalone/build.sh
```

构建产物仍需在目标 Android 14 设备上完成下列真机验收：

1. 首次安装后授予电话、短信、通知、状态和蓝牙权限，设为默认电话 App；
2. 同一 Wi‑Fi／热点下完成 VoWLAN 配对，并单独完成 VoBLE 六位码配对；
3. 从 iPhone／Watch 拨出、接听、拒接、挂断、静音和 DTMF，确认 Android 运营商通话；
4. 锁屏来电分别验证全屏权限开启和关闭，确认横幅仍可接听／拒接；
5. 发送单段／长短信，确认系统回执、接收方实际收到和双卡选择；
6. 接收短信并在 iPhone 显示，确认可选的 `READ_SMS` 兜底不会重复转发历史短信；
7. 验证双向音频、通话中网络变化、App 重启和 Shizuku 重启后的恢复；
8. 撤销蓝牙权限后确认 VoBLE 服务失败可控、不闪退，重新授权后可恢复。

未完成上述真机项目前，只能声明 Android 14 代码路径和自动化验证通过，不能声明所有
Android 14 机型、运营商或 OEM 音频均已验收。

## Android 远程客户端

`android/airsim-remote` 是独立包名 `com.airsim.remote` 的试验性客户端，`minSdk 29`、
`targetSdk 35`。它不是默认电话应用，因此 Android 14 不会自动授予全屏来电特殊访问；
设置页提供授权入口，未授权时来电只显示可操作横幅。后台轮询服务使用
`remoteMessaging`；通话音频由 `CallAudioService` 以 `microphone|remoteMessaging` 前台
服务承载，锁屏后仍可继续。客户端支持局域网、自动回退和自建／Cloudflare Relay
三种模式；客户端在设置中拥有自己的 Relay 地址与身份，先直接注册，配对时接管主机
云端注册（与 iPhone 二选一），并通过新版 Worker 的 `/v1/client/events` 事件队列轮询。
0.2.0 同步上游 0.9.10 后新增 E2E 加密短信、`registration_proof` 校验、SIM 选择和云端
SIM 自检；0.2.1 增加 GitHub Releases 更新检查、`dataSync` 前台下载和系统覆盖安装；
0.2.2 增加默认关闭的分轨通话录音，复用现有 `microphone` 通话前台服务并写入本机私有
目录；1.0.0 为 GitHub 直装正式版（release 变体、不可调试，沿用现有签名）；1.0.1
已发布 GitHub Release，同步上游 0.9.11 并用 Relay v2 命令路由与主机短信回执修复 Relay
模式无法发短信。`1.0.2 (10)` 已发布 GitHub Release：按窗口宽度适配折叠屏／大屏与分屏，
声明 `resizeableActivity` 与 Activity `configChanges` 并在 `onConfigurationChanged`
保留页面、草稿、配对表单、通话计时／音频状态和滚动位置；未保存 Relay 时始终预填官方
`https://airsim-push.remotepilot.site`，`/healthz` 仅作能力提示，配对时可按默认地址自动
保存注册；详见 [发布说明](releases/airsim-remote-1.0.2.md)。`1.0.3 (11)` 已发布 GitHub
Release：宽屏使用真正左右双栏（通话左最近通话／右拨号，短信左列表／右会话或新短信，
设备左列表／右详情，设置左权限连接／右工具；侧边导航仅 ≥1000dp）；短信页新增「新短信」
可向任意号码发送短信；更新不再预先跳转「安装未知应用」设置页，改由系统
`PackageInstaller` 提示权限，Android 17 QPR2+ 可选「仅本次允许」临时授权；详见
[发布说明](releases/airsim-remote-1.0.3.md)。`1.0.4 (12)` 已发布 GitHub Release：修复
折叠屏展开（≥600dp）时左侧保留菜单栏，右侧内容区随菜单切换并分为等宽两栏（通话左最近
通话／右通话功能，其它菜单同格式），紧凑窗口仍为底部导航和单栏；详见
[发布说明](releases/airsim-remote-1.0.4.md)。`1.0.5 (13)` 已发布 GitHub Release：修复
展开时最左侧菜单整体及各项内容垂直居中（对称内边距、移除额外顶边距），详见
[发布说明](releases/airsim-remote-1.0.5.md)。`1.0.6 (14)` 已发布 GitHub Release：为左侧
菜单项增加垂直外边距和适当间距，保持整体垂直居中、等宽双栏和紧凑底部导航，详见
[发布说明](releases/airsim-remote-1.0.6.md)。Android 不使用 APNs，后台唤醒仍依赖前台服务。构建与使用见
[Android 远程客户端](../android/airsim-remote/README.md)。

## 相关文档

- [Android Standalone](../android-standalone/README.md)
- [Android 远程客户端](../android/airsim-remote/README.md)
- [Android 控制 App](../android/phone-control-app/README.md)
- [VoWLAN 设计](2026-09-11-vowlan-design.md)
- [VoBLE 真机测试矩阵](voble-real-device-test-matrix.md)
- [手动地址配对](manual-ip-pairing.md)
