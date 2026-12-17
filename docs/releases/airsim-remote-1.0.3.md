# AirSIM Android 远程客户端 1.0.3 正式版

日期：2026-12-18。仅发布 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

- 发布：[`airsim-remote-v1.0.3`](https://github.com/GameXG/AirSIM/releases/tag/airsim-remote-v1.0.3)（Latest，非 prerelease）
- 资产：`AirSIM.apk`，1,827,411 bytes，SHA-256 `901ebb3bdadbf7a401bd5b755ab8006478afbe41119dcb7d4ba18123d248c4b3`

## 折叠屏真正双栏布局

1.0.2 只是在宽屏左侧增加导航栏；1.0.3 在窗口宽度 ≥600dp 时改为按页面设计的左右双栏，
两栏各自独立滚动：

- **通话**：左侧最近通话，右侧连接状态、当前通话与拨号主页面；点左侧记录填入右侧拨号。
- **短信**：左侧会话列表（选中高亮），右侧直接显示所选会话或默认的新短信编辑面板；
  右上角可切回「新短信」，左侧会话与右侧草稿在折叠／展开时保留。
- **设备**：左侧已配对主机列表，右侧所选主机详情、「设为当前」、「删除」和「配对新主机」。
- **设置**：左侧权限、云端 Relay、连接模式与后台连接，右侧通话录音、应用更新、关于和
  删除配对。
- 侧边导航改为只在 ≥1000dp 的超宽窗口启用，折叠屏内屏把完整宽度留给双栏内容。
- 保留 `configChanges`／`onConfigurationChanged` 的页面、草稿、配对表单、通话计时／音频
  状态和滚动位置保持逻辑。

## 新建短信

短信页右上角「新短信」可输入任意收件人手机号并发送，不再只能回复已有来信会话；发送
成功后保存到本地短信历史并进入该号码会话，合并已有会话并清除未读提醒。VoWLAN 与 Relay
均使用主机当前选择的 SIM。

## 更新权限改为系统提示（支持临时授权）

应用内更新不再在下载前调用 `canRequestPackageInstalls()` 或跳转「安装未知应用」设置页，
下载并校验后直接交给系统 `PackageInstaller`：

- Android 17 QPR2+ 显示系统内联提示，提供「仅本次允许／始终允许／不允许」；选择「仅本次
  允许」只对当前安装会话临时授权，结束后自动收回。
- 较旧 Android 由系统安装器自己的提示引导前往设置并返回继续；旧平台不提供临时授权 API。
- 取消或拒绝安装显示对应通知；已安装的 1.0.2 首次升级到 1.0.3 仍会走 1.0.2 的旧流程，
  1.0.3 起的后续更新使用系统提示。

## 官方 Relay 默认值

未保存 Relay 时设置页始终预填官方（作者）Relay `https://airsim-push.remotepilot.site`；
`/healthz` 只用于提示线上 Worker 是否声明 `capabilities.android_client_events=1`，不再
清空输入框。配对页默认云端配对，未保存时自动保存并注册官方地址，可手动填写自建 Relay
覆盖。当前线上 Relay 仍未声明该能力，需要另行部署新版 Worker；本次未部署 Relay。

## 升级

- 版本：`1.0.3 (11)`，release 变体、`debuggable=false`。
- 沿用 `CN=AirSIM Remote Debug` 签名（SHA-256
  `d5ef6267208ca2fd9a213edec6fcf8fe75b0d5a6723cab79fd9bcb1b3fd2dee9`），与 1.0.0／
  1.0.1／1.0.2 发布资产一致；已安装 1.0.1／1.0.2 可通过应用内更新或直接覆盖安装，保留
  配对、E2E key、短信历史和录音。
- 已发布 tag `airsim-remote-v1.0.3`；已安装 1.0.2 的用户在检查更新时即可发现并下载。

## 验证

- `./android/airsim-remote/test.sh`：协议、Relay v2 命令、官方 Relay 无条件默认值、
  折叠屏／双栏窗口断点（≥600dp 双栏、<1000dp 不启用侧边导航）、内容限宽、气泡与键盘
  尺寸、更新流程不预查安装权限、APK 清单全部通过。
- 1.0.3 release APK 以 release 变体构建并核对 `debuggable=false`、versionCode `11`、
  versionName `1.0.3`、签名证书与 1.0.2 一致、zipalign 4 字节对齐、资产大小与 SHA-256。
- 未在真实折叠屏（内外屏切换、铰链半折、横屏裁切）、真实双机、运营商通话、新号码真机
  短信、更新临时授权真机回收、Relay 短信或系统覆盖安装上验收；线上 Relay 未部署新版
  Worker。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`1.0.3 (11)`
- `minSdk 29`，`targetSdk 35`
- 签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
- 大小：1,827,411 bytes
- SHA-256：`901ebb3bdadbf7a401bd5b755ab8006478afbe41119dcb7d4ba18123d248c4b3`
