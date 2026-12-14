# AirSIM Android 远程客户端 0.2.1 测试版（应用内更新）

> 后续版本：`0.2.2` 增加默认关闭的分轨通话录音，见
> [`airsim-remote-0.2.2-test1.md`](airsim-remote-0.2.2-test1.md)。

日期：2026-12-13。仅构建 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

## 本版新增

- **应用内更新检查**：匿名读取
  `https://api.github.com/repos/GameXG/AirSIM/releases?per_page=30`，筛选
  `airsim-remote-vX.Y.Z[-testN]` 和 `AirSIM.apk` 资产；启动时每 24 小时自动检查一次，
  设置页可手动检查。
- **新版本提示**：显示版本、测试序号、发布说明和安装包大小；可稍后处理。
- **后台下载**：`UpdateService` 以 `dataSync` 前台服务下载，通知栏显示进度；离开 App
  后继续。
- **校验后安装**：下载完成后校验包名 `com.airsim.remote`、versionCode 必须更高、
  签名必须与当前安装一致，再交给系统 `PackageInstaller` 覆盖安装。安装确认仍由系统
  安装器完成，不会静默安装。
- **未知来源权限**：首次更新会打开系统的「安装未知应用」授权页，返回后自动继续下载。
- **可信资产**：只接受
  `https://github.com/GameXG/AirSIM/releases/download/<tag>/AirSIM.apk`，拒绝其他
  host／路径和 draft 发布；签名校验失败会拒绝安装。
- **更新源与仓库**：`UpdateChecker.REPOSITORY` 固定为 `GameXG/AirSIM`；其他 fork 需要
  修改该常量和 release 资产路径。

## 版本与测试序号

- 当前：`0.2.1 (6)`，对应 tag `airsim-remote-v0.2.1-test1`。
- 同版本的新测试包必须同时提高 versionCode 和 `UpdateChecker.INSTALLED_SERIAL`；
  否则客户端不会把 `-test2` 视为更新。
- 已发布的 `0.2.0` 没有更新器；用户需要手动安装一次 `0.2.1`，之后才会自动发现更新。

## 签名与覆盖安装

- 只有同包名、同签名且 versionCode 更高的 APK 才能覆盖安装并保留配对数据。
- 本测试版使用 `CN=AirSIM Remote Debug`；发布资产必须由同一 debug keystore 构建。
- 签名不同、包名不同或版本不高于当前安装时，客户端拒绝下载包，不交给系统安装器。
- 不要为了绕过签名错误先卸载；卸载会清除配对、E2E key 和短信历史。

## 部署与发布

本版只改客户端；Relay Worker、主机 APK 和 Agent 无需因更新器本身升级。发布 beta 时：

1. 构建并验证 `android/airsim-remote/build/android/AirSIM.apk`；
2. 创建 `airsim-remote-v0.2.1-test1` tag 和 prerelease，只附 `AirSIM.apk`；
3. 确认资产下载 URL、大小和 SHA-256 与本地一致；
4. 保持 release 为 prerelease，不设置 Latest 稳定版。

## 验证

- `./android/airsim-remote/test.sh`：更新选择逻辑、E2E、协议、配对接管和 APK 清单
- 清单检查：`REQUEST_INSTALL_PACKAGES`、`FOREGROUND_SERVICE_DATA_SYNC`、
  `UpdateService(dataSync)`、`UpdateInstallReceiver`
- 真实 GitHub API 读取已确认当前 4 个 `airsim-remote` release 均可解析；未执行真机
  下载、系统安装器和覆盖安装验收。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`0.2.1 (6)`
- `minSdk 29`，`targetSdk 35`
- 测试签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
