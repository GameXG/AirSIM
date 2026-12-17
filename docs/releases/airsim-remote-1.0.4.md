# AirSIM Android 远程客户端 1.0.4 正式版

日期：2026-12-18。仅发布 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

- 发布：[`airsim-remote-v1.0.4`](https://github.com/GameXG/AirSIM/releases/tag/airsim-remote-v1.0.4)（Latest，非 prerelease）
- 资产：`AirSIM.apk`，1,827,411 bytes，SHA-256 `9f14759ac04cbed600f20df3d1fabfe845768acbb74d126346e261f6729c2fd2`

## 折叠屏展开布局修复

1.0.3 在 600–999dp 宽度把导航移到了底部，并把双栏设成不等宽。1.0.4 修正为：

- 折叠屏展开（窗口宽度 ≥600dp）时，菜单栏继续保留在最左侧，右侧为内容区；点击菜单只切换
  右侧内容区，菜单依次为通话、短信、设备、设置。
- 右侧内容区采用等宽两栏布局，两栏各自独立滚动：
  - **通话**：左侧为最近通话，右侧为通话功能（连接状态、当前通话、拨号与通话卡）。
  - **短信**：左侧为会话列表，右侧为会话详情或新短信编辑面板。
  - **设备**：左侧为已配对主机列表，右侧为所选主机详情与切换／删除操作。
  - **设置**：左侧为连接与权限（权限、云端 Relay、连接模式等），右侧为工具与设备
    （通话录音、应用更新、关于与删除配对）。
- 紧凑窗口（<600dp，如折叠屏外屏）仍使用底部导航和单栏内容。
- 保留 1.0.3 的新短信、应用内更新系统安装权限提示、官方 Relay 默认值，以及配置变化时
  页面、草稿、配对表单和通话状态的保留能力。

## 升级

- 版本：`1.0.4 (12)`，release 变体、`debuggable=false`。
- 沿用 `CN=AirSIM Remote Debug` 签名（SHA-256
  `d5ef6267208ca2fd9a213edec6fcf8fe75b0d5a6723cab79fd9bcb1b3fd2dee9`），与 1.0.0／
  1.0.1／1.0.2／1.0.3 发布资产一致；已安装 1.0.3 及更早 1.x 版本可通过应用内更新或
  直接覆盖安装，保留配对、E2E key、短信历史和录音。
- 已发布 tag `airsim-remote-v1.0.4`；已安装 1.0.3 的用户在检查更新时即可发现并下载。
- 已安装 1.0.2 的用户首次升级仍由 1.0.2 的旧版更新逻辑处理（可能先跳转未知来源安装
  权限），1.0.3 起的后续更新使用系统安装提示。

## 验证

- `./android/airsim-remote/test.sh`：协议、Relay v2 命令、官方 Relay 默认值、折叠屏／
  双栏窗口断点（≥600dp 保留左侧菜单栏、<600dp 使用底部导航）、内容限宽、气泡与键盘
  尺寸、更新流程不预查安装权限、APK 清单全部通过。
- 1.0.4 release APK 以 release 变体构建并核对 `debuggable=false`、versionCode `12`、
  versionName `1.0.4`、签名证书与 1.0.3 一致、zipalign 4 字节对齐、资产大小与 SHA-256。
- 未在真实折叠屏（内外屏切换、铰链半折、横屏裁切）、真实双机、运营商通话、Relay 短信、
  新号码真机短信、更新临时授权真机回收或系统覆盖安装上验收；线上 Relay 未部署新版
  Worker。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`1.0.4 (12)`
- `minSdk 29`，`targetSdk 35`
- 签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
- 大小：1,827,411 bytes
- SHA-256：`9f14759ac04cbed600f20df3d1fabfe845768acbb74d126346e261f6729c2fd2`
