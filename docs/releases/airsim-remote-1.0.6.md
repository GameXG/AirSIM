# AirSIM Android 远程客户端 1.0.6 正式版

日期：2026-12-18。仅发布 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

- 发布：[`airsim-remote-v1.0.6`](https://github.com/GameXG/AirSIM/releases/tag/airsim-remote-v1.0.6)（Latest，非 prerelease）
- 资产：`AirSIM.apk`，1,827,411 bytes，SHA-256 `fe9001f87f2c3c01382b6a3590681f263410e94b0d6cc2b21745fd4770e70147`

## 左侧菜单项间距

1.0.5 已将左侧菜单整体垂直居中，但四个菜单项固定 76dp 高度且没有外边距，视觉上仍紧挨在
一起。1.0.6 调整如下：

- 左侧菜单项改为内容自适应高度（图标＋文字及原有 8dp 上下内边距），每项增加上下各 8dp
  外边距，相邻两项之间增加 16dp 外间距，加上内边距后图标／文字之间留有约 32dp 空白。
- 四项仍作为整体在左侧栏高度内垂直居中，左右保持居中；单栏宽度仍为 88dp。
- 1.0.4 的左侧菜单栏＋右侧等宽双栏布局和紧凑窗口（<600dp）底部导航保持不变。

## 升级

- 版本：`1.0.6 (14)`，release 变体、`debuggable=false`。
- 沿用 `CN=AirSIM Remote Debug` 签名（SHA-256
  `d5ef6267208ca2fd9a213edec6fcf8fe75b0d5a6723cab79fd9bcb1b3fd2dee9`），与 1.0.0／
  1.0.1／1.0.2／1.0.3／1.0.4／1.0.5 发布资产一致；已安装 1.0.5 及更早 1.x 版本可通过
  应用内更新或直接覆盖安装，保留配对、E2E key、短信历史和录音。
- 已发布 tag `airsim-remote-v1.0.6`；已安装 1.0.5 的用户在检查更新时即可发现并下载。
- 已安装 1.0.2 的用户首次升级仍由 1.0.2 的旧版更新逻辑处理（可能先跳转未知来源安装
  权限），1.0.3 起的后续更新使用系统安装提示。

## 验证

- `./android/airsim-remote/test.sh`：协议、Relay v2 命令、官方 Relay 默认值、折叠屏／
  双栏窗口断点（≥600dp 保留左侧菜单栏、<600dp 使用底部导航）、内容限宽、气泡与键盘
  尺寸、更新流程不预查安装权限、APK 清单全部通过。
- 1.0.6 release APK 以 release 变体构建并核对 `debuggable=false`、versionCode `14`、
  versionName `1.0.6`、签名证书与 1.0.5 一致、zipalign 4 字节对齐、资产大小与 SHA-256。
- 未在真实折叠屏上截图验收菜单项间距（内外屏切换、铰链半折、横屏裁切）；也未在真实双机、
  运营商通话、Relay 短信、新号码真机短信、更新临时授权真机回收或系统覆盖安装上验收；
  线上 Relay 未部署新版 Worker。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`1.0.6 (14)`
- `minSdk 29`，`targetSdk 35`
- 签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
- 大小：1,827,411 bytes
- SHA-256：`fe9001f87f2c3c01382b6a3590681f263410e94b0d6cc2b21745fd4770e70147`
