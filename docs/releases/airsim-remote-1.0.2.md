# AirSIM Android 远程客户端 1.0.2 正式版

日期：2026-12-18。仅发布 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

- 发布：[`airsim-remote-v1.0.2`](https://github.com/GameXG/AirSIM/releases/tag/airsim-remote-v1.0.2)（Latest，非 prerelease）
- 资产：`AirSIM.apk`，1,819,219 bytes，SHA-256 `c2b79f9459be7026f11316173139ed1860d0d39b52d95265c00140d4802b3809`

## 本版修复

### 折叠屏与可变窗口适配

- 按当前窗口宽度而不是机型名称切换布局：主界面在宽屏使用左侧导航栏，页面内容限制
  最大宽度并居中。
- 通话页宽屏双栏展示通话信息与操作；短窗口可滚动；拨号键盘按可用窗口宽度与显示裁切
  自适应列宽，避免外屏、分屏或横屏裁掉最后一列／最后一排。
- 短信气泡随窗口变宽，同时限制最大阅读宽度。
- 所有 Activity 声明 `configChanges` 并在 `onConfigurationChanged` 重建视图，折叠／
  展开／旋转／分屏变化时保留当前页面、滚动位置、拨号号码、短信草稿与焦点、配对表单与
  已发现设备、通话计时／静音／扬声器／键盘状态、音频与轮询连接。
- Manifest 声明 `resizeableActivity="true"`，主题允许显示裁切区域，系统栏 insets 计入
  挖孔／刘海区域。

### 官方 Relay 默认填充

- 未保存 Relay 时，设置页始终预填官方（作者）Relay
  `https://airsim-push.remotepilot.site`。
- `/healthz` 探测只用于提示线上 Worker 是否声明
  `capabilities.android_client_events=1`，不再因缺少该声明清空输入框。
- 配对页默认云端配对；未保存 Relay 时自动保存并注册官方地址。仍可手动填写自建／
  Cloudflare Relay 覆盖。
- 当前线上 Relay 仍未声明该能力，使用官方 Relay 完成注册前需要同步部署新版 Worker；
  本次未部署 Relay。

## 升级

- 版本：`1.0.2 (10)`，release 变体、`debuggable=false`。
- 沿用 `CN=AirSIM Remote Debug` 签名（SHA-256
  `d5ef6267208ca2fd9a213edec6fcf8fe75b0d5a6723cab79fd9bcb1b3fd2dee9`），与 1.0.0／
  1.0.1 发布资产一致；已安装 1.0.1 可通过应用内更新或直接覆盖安装，保留配对、E2E key、
  短信历史和录音。
- 已发布 tag `airsim-remote-v1.0.2`；已安装 1.0.1 的用户在检查更新时即可发现并下载。

## 验证

- `./android/airsim-remote/test.sh`：协议、Relay v2 命令、官方 Relay 无条件默认值、
  折叠屏窗口断点／限宽／气泡／键盘列宽、APK 清单（`resizeableActivity` 与
  `configChanges`）全部通过。
- 1.0.2 release APK 以 release 变体构建并核对 `debuggable=false`、versionCode `10`、
  versionName `1.0.2`、签名证书与 1.0.1 一致、zipalign 4 字节对齐、资产大小与 SHA-256。
- 未在真实折叠屏（内外屏切换、铰链半折、横屏裁切）、真实双机、运营商通话、Relay 短信
  或系统覆盖安装上验收；当前线上 Relay 未同步部署新版 Worker。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`1.0.2 (10)`
- `minSdk 29`，`targetSdk 35`
- 签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
- 大小：1,819,219 bytes
- SHA-256：`c2b79f9459be7026f11316173139ed1860d0d39b52d95265c00140d4802b3809`
