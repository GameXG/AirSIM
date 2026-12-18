# AirSIM Android 远程客户端 1.0.5 正式版

日期：2026-12-18。仅发布 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

- 发布：[`airsim-remote-v1.0.5`](https://github.com/GameXG/AirSIM/releases/tag/airsim-remote-v1.0.5)（Latest，非 prerelease）
- 资产：`AirSIM.apk`，1,827,411 bytes，SHA-256 `81818d3ea718c4053d6263fb9f444a8adf5d29a5d5324c23d5588545d3adc7e1`

## 左侧菜单垂直居中

- 折叠屏展开（≥600dp）时，左侧菜单栏的菜单项整体在栏高内垂直居中，水平保持居中，
  不再从顶部开始排列、底部留下空白。
- 菜单栏上下内边距改为对称的 12dp，各菜单项上下内边距改为对称的 8dp，并移除「通话」项
  的额外顶边距，使四个菜单项（图标＋文字）整组位于左侧栏中心。
- 1.0.4 的左侧菜单栏、右侧内容区随菜单切换并分为等宽两栏（通话左最近通话／右通话功能，
  短信／设备／设置同格式）保持不变；紧凑窗口（<600dp）仍使用底部导航和单栏内容。
- 保留 1.0.3 的新短信、系统安装器权限提示、官方 Relay 默认值与草稿／状态保存能力。

## 升级

- 版本：`1.0.5 (13)`，release 变体、`debuggable=false`。
- 沿用 `CN=AirSIM Remote Debug` 签名（SHA-256
  `d5ef6267208ca2fd9a213edec6fcf8fe75b0d5a6723cab79fd9bcb1b3fd2dee9`），与 1.0.0／
  1.0.1／1.0.2／1.0.3／1.0.4 发布资产一致；已安装 1.0.4 及更早 1.x 版本可通过应用内更新
  或直接覆盖安装，保留配对、E2E key、短信历史和录音。
- 已发布 tag `airsim-remote-v1.0.5`；已安装 1.0.4 的用户在检查更新时即可发现并下载。
- 已安装 1.0.2 的用户首次升级仍由 1.0.2 的旧版更新逻辑处理（可能先跳转未知来源安装
  权限），1.0.3 起的后续更新使用系统安装提示。

## 验证

- `./android/airsim-remote/test.sh`：协议、Relay v2 命令、官方 Relay 默认值、折叠屏／
  双栏窗口断点（≥600dp 保留左侧菜单栏、<600dp 使用底部导航）、内容限宽、气泡与键盘
  尺寸、更新流程不预查安装权限、APK 清单全部通过。
- 1.0.5 release APK 以 release 变体构建并核对 `debuggable=false`、versionCode `13`、
  versionName `1.0.5`、签名证书与 1.0.4 一致、zipalign 4 字节对齐、资产大小与 SHA-256。
- 未在真实折叠屏上截图验收菜单栏垂直居中效果（内外屏切换、铰链半折、横屏裁切）；也未
  在真实双机、运营商通话、Relay 短信、新号码真机短信、更新临时授权真机回收或系统覆盖
  安装上验收；线上 Relay 未部署新版 Worker。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`1.0.5 (13)`
- `minSdk 29`，`targetSdk 35`
- 签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
- 大小：1,827,411 bytes
- SHA-256：`81818d3ea718c4053d6263fb9f444a8adf5d29a5d5324c23d5588545d3adc7e1`
