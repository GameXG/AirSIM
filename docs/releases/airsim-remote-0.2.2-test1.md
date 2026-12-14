# AirSIM Android 远程客户端 0.2.2 测试版（通话录音）

> 后续正式版：`1.0.0`，见 [`airsim-remote-1.0.0.md`](airsim-remote-1.0.0.md)。

日期：2026-12-14。仅构建 `AirSIM.apk`，不随本次发布主机 APK、Worker 或 Linux Agent。

## 本版新增

- **通话录音（默认关闭）**：在 AirSIM 远程通话已经建立的 8 kHz PCM 链路上同时录制
  上行和下行，生成两个本机 WAV：
  - `recordings/<call-id>/uplink.wav`：本机麦克风发送的方向；
  - `recordings/<call-id>/downlink.wav`：本机听到的对方方向；
  - `meta.json`：通话 ID、设备、号码、方向、SIM、VoWLAN／Relay、开始时间、时长和字节数。
- **录音记录页**：设置 → 通话录音 → 录音记录，可分别播放对方／我方音轨、删除。
- **通话页指示**：录音中显示「● 正在录音」和「停止录音」；通知栏同步显示录音状态。
- **边界**：默认关闭；只录经过 AirSIM 远程客户端的通话，不录主机上绕开 AirSIM 的
  原生通话；音频保存在 App 私有目录，不上传。
- **存储保护**：队列有界，音频线程不等待磁盘；最长 2 小时，低空间自动停止；保留最近
  50 条且总量不超过 1 GiB。WAV 头定期刷新，异常中断后仍尽量可读。
- **隐私**：不记录录音内容到日志、通知或反馈；需要用户自行取得通话双方同意并遵守
  当地法律。

## 版本与升级

- 当前：`0.2.2 (7)`；可直接从 `0.2.0/0.2.1` 覆盖安装（同 `CN=AirSIM Remote Debug`
  签名）。
- 0.2.1 及以后版本内置更新器；发布本版 tag `airsim-remote-v0.2.2-test1` 后，已装
  0.2.1 会在 24 小时内或手动检查时发现更新。

## 验证

- `./android/airsim-remote/test.sh`：WAV 头、E2E、更新选择、协议、配对接管和 APK 清单
- 清单检查：`.RecordingsActivity`、现有 `RECORD_AUDIO` 与
  `microphone` 前台服务；没有新增存储权限
- 未执行真机录音、MediaPlayer 播放、锁屏/OEM 音频和长期存储验收；自动化通过不代表
  实际通话双向录音可用。

## 包信息

- 包名：`com.airsim.remote`
- 版本：`0.2.2 (7)`
- `minSdk 29`，`targetSdk 35`
- 测试签名：`CN=AirSIM Remote Debug`
- APK 资产名：`AirSIM.apk`
