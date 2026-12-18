# AirSIM Android 远程客户端

`android/airsim-remote` 是一个独立的 Android APK：它模仿 iPhone 端的角色，**不承载 SIM、不使用本机 Telecom，也不读取本机短信**，而是通过 VoWLAN 或自建／Cloudflare Relay 控制另一台已配对的 Android AirSIM 主机，完成拨号、来电接听／拒接／挂断、DTMF、双向音频和短信收发。

输出文件固定为：

```text
android/airsim-remote/build/android/AirSIM.apk
```

当前 `1.0.6 (14)` 为 GitHub 直装正式版：release 变体、`debuggable=false`，沿用现有
`CN=AirSIM Remote Debug` 签名，让已安装的 1.0.5／1.0.4／1.0.3／1.0.2／1.0.1／1.0.0／0.2.0
能保留数据覆盖升级；它不是 Google Play／应用商店发布包。1.0.6 已发布 GitHub Release
`airsim-remote-v1.0.6`（`AirSIM.apk` 1,827,411 bytes，SHA-256
`fe9001f87f2c3c01382b6a3590681f263410e94b0d6cc2b21745fd4770e70147`）；详见
[发布说明](../../docs/releases/airsim-remote-1.0.6.md)。
1.0.5 已发布 GitHub Release `airsim-remote-v1.0.5`（`AirSIM.apk` 1,827,411 bytes，
SHA-256 `81818d3ea718c4053d6263fb9f444a8adf5d29a5d5324c23d5588545d3adc7e1`）；详见
[发布说明](../../docs/releases/airsim-remote-1.0.5.md)。
1.0.4 已发布 GitHub Release `airsim-remote-v1.0.4`（`AirSIM.apk` 1,827,411 bytes，
SHA-256 `9f14759ac04cbed600f20df3d1fabfe845768acbb74d126346e261f6729c2fd2`）；详见
[发布说明](../../docs/releases/airsim-remote-1.0.4.md)。
1.0.3 已发布 GitHub Release `airsim-remote-v1.0.3`（`AirSIM.apk` 1,827,411 bytes，
SHA-256 `901ebb3bdadbf7a401bd5b755ab8006478afbe41119dcb7d4ba18123d248c4b3`），
详见 [发布说明](../../docs/releases/airsim-remote-1.0.3.md)。
1.0.2 已发布 GitHub Release `airsim-remote-v1.0.2`（`AirSIM.apk` 1,819,219 bytes，
SHA-256 `c2b79f9459be7026f11316173139ed1860d0d39b52d95265c00140d4802b3809`），
适配折叠屏第一版与官方 Relay 默认填充；1.0.1 同步上游 0.9.11，并把 Relay 模式的拨号、
短信、DTMF 和结果查询切到 `/v2/commands/*`：显式携带 `target_agent_id`，短信等待主机
完成回执后才显示已发送；主机失败时展示实际原因。

1.0.6 修复：

- **左侧菜单项间距**：左侧菜单项改为内容自适应高度，并增加上下各 8dp 外边距；相邻菜单项
  之间多出 16dp 外间距，叠加项内 8dp 上下内边距后图标／文字之间留有约 32dp 空白。四项
  仍在左侧栏高度内垂直居中、水平居中，保持 1.0.4 的双栏布局与紧凑窗口底部导航。

1.0.5 修复：

- **左侧菜单垂直居中**：展开时左侧菜单栏的四个菜单项整组在栏高内垂直居中、水平居中；
  菜单栏上下内边距对称（12dp），各菜单项上下内边距对称（8dp），移除「通话」项额外顶边距，
  不再从顶部开始排列并在底部留空。1.0.4 的双栏内容和紧凑窗口底部导航保持不变。

1.0.4 修复：

- **折叠屏展开布局**：窗口宽度 ≥600dp 时菜单栏保留在最左侧，右侧为随菜单切换的内容区；
  内容区分为等宽两栏并各自独立滚动。通话为左「最近通话」／右「通话功能」（连接、当前
  通话与拨号），短信为左会话列表／右会话或新短信，设备为左主机列表／右详情，设置为左
  连接与权限／右工具与设备。紧凑窗口（<600dp）仍保持底部导航和单栏内容。
- 保留 1.0.3 的新短信、系统安装器权限提示、官方 Relay 默认值与草稿／状态保存能力。

1.0.3 新增与修复：

- **折叠屏双栏布局**：不再只是把导航菜单放到左侧。窗口宽度达到 600dp 后，各页面主体
  采用左右两栏：通话页左侧为最近通话、右侧为连接与拨号主页面；短信页左侧为会话列表、
  右侧直接显示短信详情或新短信发送面板；设备页左侧为主机列表、右侧为所选主机详情与
  切换／删除操作；设置页左侧为权限、云端 Relay 与连接模式，右侧为录音、应用更新与
  关于。两栏各自滚动，选中会话／设备高亮；折叠／展开时保留当前会话、草稿、滚动和
  操作状态。侧边导航只在宽度 ≥1000dp 的平板／超宽窗口启用，折叠屏内屏把完整宽度留给
  双栏内容。
- **新建短信**：短信页右上角「新短信」可输入任意收件人手机号并发送；发送成功后进入该
  号码会话并记录到本地短信历史，不再只能回复已有来信会话。宽屏双栏中默认右侧就是
  新短信编辑面板，点击左侧会话即可在右侧查看并回复。
- **官方 Relay 默认填充**：未保存 Relay 时始终预填官方（作者）Relay
  `https://airsim-push.remotepilot.site`，`/healthz` 只作能力提示；配对页默认云端配对
  并自动保存注册官方地址，可被自建 Relay 覆盖。
- **更新临时授权**：应用内更新不再在下载前调用 `canRequestPackageInstalls()` 或跳转
  「安装未知应用」设置页，也不要求预先长期授权；下载并校验后直接交给系统
  `PackageInstaller`，由系统安装提示处理权限。Android 17 QPR2+ 会显示内联的
  「仅本次允许／始终允许／不允许」提示，可选择仅本次临时授权；较旧 Android 由系统
  安装器提示前往设置并返回继续，旧平台本身不提供临时授权选项。拒绝或取消安装会显示
  对应通知而不是强制重复授权。注意：已安装的 1.0.2 仍会按其旧逻辑先跳转设置，因此从
  1.0.2 升级到 1.0.3 这一次可能需要检查旧流程；1.0.3 起的后续更新使用系统提示。

1.0.2 修复：

- **折叠屏／可变窗口适配**：按当前窗口宽度切换底部导航与左侧导航栏，页面内容限制最大
  宽度并居中；通话页在宽屏显示联系人／操作双栏和自适应拨号键盘、短窗口可滚动；短信气泡
  随窗口变宽。所有 Activity 声明 `configChanges` 并在 `onConfigurationChanged` 重建视图，
  折叠／展开／旋转时保留当前页面、拨号号码、短信草稿与焦点、配对表单、通话计时与音频
  状态、录音列表位置；`resizeableActivity` 与显示裁切 insets 兼容铰链屏／横屏。
- **官方 Relay 默认填充**：未保存 Relay 时设置页始终预填官方（作者）Relay
  `https://airsim-push.remotepilot.site`；`/healthz` 探测只用于提示线上 Worker 是否已
  声明 `capabilities.android_client_events=1`，不再因缺少该声明清空输入框。配对页默认
  云端配对，未保存 Relay 时自动保存并注册官方地址；用户随时可手动填写其他 Relay 覆盖。
  当前线上 Relay 仍未声明该能力，需要部署新版 Worker 后才能稳定使用官方通道。

## 与主机端的关系

```text
同一局域网：
AirSIM Android 远程客户端（本 APK）
        │ 一次性 X25519/AES-GCM 配对
        │ HMAC-SHA256 签名控制
        │ PCM16LE 8 kHz 双向音频
        ▼
Android AirSIM 主机（Standalone 或 AVF，运营商 SIM）

公网／不同网络：
AirSIM Android 远程客户端（自有 Relay 身份）
        │ HTTPS 事件／命令
        │ WSS PCM 与通话动作
        ▼
自建／Cloudflare Relay
        ▼
Android AirSIM 主机（Standalone 或 AVF，按客户端身份上报）
        ├─ Android Telecom
        ├─ 系统短信
        └─ Shizuku 通话 PCM 桥
```

主机端可以使用 `android-standalone`，或沿用已有的 AVF Linux Agent；两者都需要默认电话角色、短信权限和 Shizuku PCM 桥配置。远程客户端保存主机地址、控制／PCM 端口和配对密钥；此外，它像 iPhone 一样在「设置 → 云端 Relay」中拥有自己的 `relay_url`／`device_id`／`device_secret`，先直接注册到 Relay，再在加密配对时把这份注册交给主机。AVF 主机通过现有的 `/api/android/pair/register` 转发到 Linux Agent，由 Agent 以同一身份上报事件。

云端配对带有 `airsim_remote_client` 与 `client_platform=android` 标记：主机保存客户端自己的 Relay 注册，并据此上报心跳、来电、短信和命令。这与 iPhone 的配对模型一致，因此**主机同一时间只保留一个云端客户端**；Android 客户端接管后，原 iPhone 需要重新配对才能恢复。只勾选「仅本地配对」时，主机不会改写已有 iPhone／Relay 注册，客户端也只能走局域网。

Relay 端需要新版 Worker：`POST /v1/client/events` 为 Android 客户端提供事件队列。主机按客户端身份上报来电／短信／通话状态时不再请求 APNs，只写入该队列；iPhone 身份仍走 APNs。加密短信的 `e2e` 信封同样写入该队列且不携带明文字段。Cloudflare Worker 和 `self-hosted` 入口共用这套代码。

## 已实现

- 同一 Wi‑Fi 下的 `_airsim-pair._tcp.` DNS-SD 发现；
- 手动 IPv4／Tailscale 地址＋配对端口；
- 六位码加密配对，验证主机回传的控制／PCM 端口签名；
- 已配对主机的健康检查、设备名称／型号和在线状态；
- 最近通话、拨号、来电通知、接听、拒接、挂断和 DTMF；
- 8 kHz 单声道 PCM16 双向通话音频（麦克风由独立前台服务承载，锁屏后继续）；
- 短信列表、会话、回复与向新收件人发送短信、未读提醒；
- 前台轮询服务：应用退到后台后继续接收来电和短信；
- **连接模式**：自动（局域网优先，失败回退 Relay）、仅局域网、仅 Relay；
- **云端 Relay 设置页**：像 iPhone 一样编辑并保存 `https://` 地址、校验 Relay 服务身份与 `e2e_sms` 能力、注册本机 `device_id`／`device_secret`、运行云端连接自检；
- **自有 Relay 身份**：客户端直接注册 Relay，配对时由主机接管该注册；轮询事件队列、发送命令、通话动作和 WSS PCM；
- **端到端加密短信**：与支持该能力的 Standalone 主机在加密配对中协商独立 E2E key；校验 `registration_proof` 后才保存，Relay 只看到信封，客户端解密并拒绝没有信封的伪造明文；
- **SIM 选择**：按主机上报的卡槽选择通话卡，拨号／短信携带 `sim_account`，来电与短信显示 SIM 标签；
- **新建短信**：短信页右上角「新短信」可输入任意收件人手机号并发送，发送成功后进入该
  号码的会话并保存在本地短信历史；会话内仍可继续回复。发送同样支持 VoWLAN 与 Relay，
  并使用主机当前选择的 SIM；
- **应用内更新**：从 GitHub Releases 检查 `airsim-remote-vX.Y.Z[-testN]`，提示后由
  `dataSync` 前台服务后台下载，校验包名、versionCode 和签名后启动系统覆盖安装；1.0.3
  起重用系统安装器的权限提示，不预先跳转设置页，Android 17 QPR2+ 支持「仅本次允许」；
- **通话录音（默认关闭）**：在远程通话 PCM 链路上分轨录制上行／下行 WAV，保存在
  App 私有目录；通话页显示录音状态并可停止，设置页可查看、播放和删除；
- **折叠屏双栏／可变窗口**：宽度 ≥600dp 时左侧保留菜单栏（菜单整组与各项内容垂直居中，
  各项间留有适当间距），右侧内容区按菜单切换并分为等宽两栏（通话左最近通话／右通话功能，
  短信左列表／右会话或新建，设备左列表／右详情，设置左权限连接／右工具），两栏各自
  独立滚动；紧凑窗口（<600dp）使用底部导航与单栏。
  通话键盘与短信气泡自适应，配置变化保留页面、草稿、配对表单、通话状态和当前分栏选择；
- **官方 Relay 默认值**：未保存 Relay 时始终预填官方地址，配对时自动保存注册，探测结果
  只作能力提示，可被自建 Relay 覆盖；
- Android 14 前台服务类型、通知权限、全屏来电特殊访问检查和 `Notification.CallStyle`。

## 构建

需要 JDK 17、Android SDK Platform 35、Build Tools 35：

```sh
./android/airsim-remote/test.sh
# 或只构建
./android/airsim-remote/build.sh
```

`test.sh` 会先运行配对加密、HMAC、真实本地 TCP 配对／健康检查／拨号回执／短信协议的 JVM 集成测试，再构建 APK 并核对包名、`minSdk 29`、`targetSdk 35`、前台服务类型和权限。

Debug APK 可直接安装：

```sh
adb install -r android/airsim-remote/build/android/AirSIM.apk
```

正式签名构建：

```sh
AIRSIM_ANDROID_BUILD_VARIANT=release \
AIRSIM_ANDROID_KEYSTORE=/absolute/path/to/airsim-remote-release.jks \
AIRSIM_ANDROID_KEY_ALIAS=airsim \
AIRSIM_ANDROID_KEYSTORE_PASSWORD='从 Secret Store 注入' \
AIRSIM_ANDROID_KEY_PASSWORD='从 Secret Store 注入' \
./android/airsim-remote/build.sh
```

输出 `AirSIM-release.apk`。不要把 keystore 或密码写入仓库。

## 首次使用

1. 在远程客户端「设置 → 云端 Relay」保存自己的 Relay 地址；保存时会校验服务身份并注册本机身份。未保存时输入框始终预填官方（作者）Relay `https://airsim-push.remotepilot.site`，探测结果仅提示线上 Worker 是否已声明 `android_client_events`，不会清空地址；也可手动改成自建／Cloudflare Relay。没有可用 Relay 时可在配对页勾选「仅本地配对」。
2. 在主机 Android 上打开 AirSIM（Standalone 或 AVF），确认默认电话角色、短信权限和 Shizuku PCM 桥就绪。
3. 在主机首页打开「配对 iPhone」，记下六位码、局域网地址和配对端口（默认端口可能由系统随机分配）。
4. 在远程客户端打开「设备 → 配对新安卓主机」：
   - 同一 Wi‑Fi：等待自动发现并选择设备；
   - 其他网络：填写地址、配对端口和六位码；
   - 默认云端配对会把本机 Relay 身份交给主机并替换主机原有 iPhone 注册；尚未保存 Relay 时会自动保存并注册官方 Relay。
5. 授予远程客户端麦克风、通知权限；Android 14 建议再打开「设置 → 全屏来电」特殊访问。
6. 配对成功后，在「通话」页输入号码拨号，或在主机收到来电时从通知／来电页处理。
7. 在「短信」页点右上角「新短信」，填写收件人手机号和短信内容即可向新号码发送；发送成功后进入该会话继续查看或回复。

## 应用更新

客户端启动时每 24 小时检查一次
`https://api.github.com/repos/GameXG/AirSIM/releases?per_page=30`，设置页也可手动检查。
只接受 tag `airsim-remote-vX.Y.Z[-testN]` 和资产 `AirSIM.apk`，并校验资产 URL 必须是
本仓库的 release 下载地址。发现新版本后：

1. 提示版本、测试序号、发布说明和安装包大小；
2. 用户点击「下载并更新」后，`UpdateService` 以 `dataSync` 前台服务在后台下载；
3. 下载完成后检查包名 `com.airsim.remote`、versionCode 必须更高、签名必须与当前安装
   一致；
4. 校验通过后交给系统 `PackageInstaller` 覆盖安装；安装权限完全由系统安装提示处理，
   客户端不再在下载前检查或强制打开「安装未知应用」设置页。

Android 17 QPR2+ 的系统安装提示直接提供「仅本次允许」「始终允许」「不允许」；选择
「仅本次允许」只对当前安装会话临时授权，结束后自动收回。较旧 Android 没有临时授权
API，由系统安装器自己的提示引导前往设置，开启后返回继续安装（未知来源权限此后保持
开启，可在系统设置中手动关闭）。已安装 1.0.2 的用户首次升级到 1.0.3 仍由 1.0.2 旧
逻辑处理；1.0.3 起不再预先强制长期授权。

更新不会静默安装，也不会绕过系统安装确认。只有同包名、同签名才能保留配对、E2E key
和短信历史；签名不同的构建必须另行安装，不能覆盖。已发布的 `0.2.0` 没有更新器，需要
手动安装一次 `0.2.1`。同版本的新测试包必须同时提高 versionCode 和
`UpdateChecker.INSTALLED_SERIAL`，否则 `-test2` 不会被识别为更新。

## 通话录音

设置 → 通话录音默认关闭。开启后只在下一次 AirSIM 远程通话**接通并建立 PCM 后**开始，
不录振铃、不录主机上绕开 AirSIM 的原生通话。每次通话生成两条 8 kHz PCM16 WAV：

```text
files/recordings/<call-id>/uplink.wav     本机发送方向
files/recordings/<call-id>/downlink.wav   本机接收方向
files/recordings/<call-id>/meta.json      设备、号码、SIM、传输和时长
```

音频线程只把有界副本放入队列，写文件由独立线程完成，不能因磁盘慢阻塞通话。最长 2 小时，
低空间自动停止；保留最近 50 条且总量不超过 1 GiB。录音记录页可分别播放两条音轨和删除，
不上传云端，不写入日志或通知正文。

录音涉及当地法律和双方同意，用户必须自行确认合法性；本客户端不提供隐蔽录音。只覆盖
AirSIM 远程客户端承载的通话，不能录制任意蜂窝通话的双向音频。

## 安全边界

- 配对密钥仅保存在客户端私有 `SharedPreferences`；不写入日志、通知或 UI。
- 控制请求使用时间戳、随机 nonce 和 HMAC-SHA256；时间偏移来自配对响应中的主机时钟。
- PCM 只在内存和局域网 TCP／Relay WSS 中传输，不落盘；日志不记录 PCM、号码、短信正文或密钥。
- 局域网控制使用已配对的私有 VoWLAN，因此 Manifest 开启 cleartext；Relay 必须是 HTTPS，客户端会校验服务器证书和主机名。
- Relay 身份由客户端生成并保存在私有存储；配对时同一 `device_id`／`device_secret` 会写入主机，等价于 iPhone 与主机的信任关系。泄露该客户端会暴露主机的云端命令权限。
- 「云端 Relay」页只接受 `https://`，校验证书和主机名，不提供关闭校验选项；保存地址与设备注册是两个步骤，注册结果以自检为准。
- 紧急呼叫始终由主机系统电话处理；本客户端不能替代紧急通信。

## 限制

- **与 iPhone 二选一**：主机只保存一份云端注册。Android 客户端云端配对会接管它；原 iPhone 需要重新配对（并建议先在 iPhone 删除该主机记录，避免其自动重新注册）才能恢复推送。若要 iPhone 和 Android 同时在线，需要另行实现多客户端事件分发。
- **地址或身份变更需要重新配对**：保存新的 Relay 地址只更新客户端；主机仍持有上次配对的地址和身份，必须在「配对新设备」重新配对后才能走新 Relay。
- **Relay 事件队列需要新版 Worker**：当前源码新增 `/v1/client/events`、无 APNs token 的 Android 注册和 `client_platform` 校验；旧 Worker 会拒绝注册或返回 404。Cloudflare 和 `self-hosted` 需部署同一版源码。
- **轮询而非 APNs**：Android 客户端没有 APNs；即使使用 Relay，来电和短信仍依赖前台服务轮询事件队列。OEM 强停、系统省电限制或网络切换可能延迟或中断；没有 FCM 时不能承诺与 iOS 相同的后台唤醒。
- **加密短信需要重新配对**：E2E key 只在云端配对时协商，且只支持 Standalone 主机（AVF Linux Agent 暂不保存密钥）。更换 Relay 地址、仅本地配对后，需要重新云端配对才能建立或恢复加密；缺少密钥或回执时客户端不会保存新密钥。
- **非默认电话角色**：客户端不是系统拨号器；Android 14 的全屏来电权限需要用户手动授予，未授予时只显示可操作横幅。
- **主机需要较新的配对分支**：Standalone 主机必须识别 `client_platform=android` 并返回 `cloud_takeover`，AVF 主机必须运行支持无 APNs token Android 注册的 Linux Agent；旧主机不会接管注册，客户端会明确提示更新主机或改用「仅本地配对」。
- **短信队列是单读者语义**：客户端同步后会向主机确认短信；不支持同一主机同时被 iPhone 与本客户端消费。
- **更新需要同签名**：1.0.0／1.0.1／1.0.2／1.0.3／1.0.4／1.0.5／1.0.6 沿用 `CN=AirSIM Remote Debug` 签名以兼容 0.2.0／1.0.0／1.0.1／1.0.2／1.0.3／1.0.4／1.0.5 覆盖升级；不同 keystore 或新正式签名构建不能覆盖安装。已发布的 `0.2.0` 需手动安装一次 1.0.0 才有更新器。1.0.1 起要求 Relay 支持 `/v2/commands/*` 且主机能返回短信执行回执。
- **更新临时授权依赖系统版本**：1.0.3 起直接使用系统安装提示；只有 Android 17 QPR2+ 提供「仅本次允许」内联选项，旧系统仍由系统安装器引导开启未知来源权限，未在真机验证临时授权的自动回收。
- **未实现云端早期媒体、完整的多主机 SMS 时间线**；当前已支持 SIM 选择和来电／短信 SIM 标签。
- **录音只覆盖 AirSIM 远程通话**：8 kHz 窄带、分轨 WAV，不能录任意蜂窝通话；未完成真机录音、MediaPlayer 播放和 OEM 音频路径验收，且必须取得通话双方同意。
- **折叠屏尚未真机验收**：1.0.2 的窗口断点／状态保留和 1.0.3／1.0.4／1.0.5／1.0.6 的双栏、左侧菜单栏、菜单垂直居中、项间距与等宽分栏已通过 JVM 与 APK 构建测试，但未在真实折叠屏、外屏／内屏切换、铰链姿态或 OEM 多窗口上验收；模拟器或静态检查不代表真机视觉与交互体验。
- 未在真实双机、运营商通话、锁屏、OEM 音频路径、Tailscale 或长期后台运行上验收。自动化测试通过不等于真机通话可用。

## 测试

```sh
./android/airsim-remote/test.sh
(cd push-relay-worker && npm test)
./git diff --check
```

本轮已在 Android 14（API 34）模拟器上安装并启动 Debug APK，使用本机最小 AirSIM
主机完成：手动地址配对、设备在线状态、前台服务启动、拨号、来电页、接听、PCM
`AIRSIMREADY` 握手与静音帧双向传输、短信列表和发送、挂断。模拟器只证明协议、界面和
Android 14 运行时路径，不证明真实运营商通话、锁屏全屏、真实语音质量或 OEM 音频。

JVM 集成测试会在本机启动一个最小 AirSIM 主机，覆盖：

- X25519／HKDF／AES-GCM 配对向量；
- 云端身份派生（与 iOS 相同的 UUID 算法）、Relay URL 校验、官方 Relay 无条件默认值与 tokenless 注册载荷；
- 折叠屏／大屏／分屏的窗口断点（≥600dp 保留左侧菜单栏、<600dp 使用底部导航）、内容限宽、气泡宽度与拨号键盘列宽；
- E2E SMS 跨端向量、`registration_proof` 回执和密钥只在校验后保存；
- 更新选择：语义版本、同版本测试序号、draft／恶意资产拒绝；更新下载前不预查或跳转安装权限设置；
- WAV 头、数据长度和 PCM 头字段；
- 六位码 claim、`cloud_takeover` 接管和端口签名验证；
- HMAC 健康检查、状态、长轮询路径签名；
- 拨号回执签名、短信读取和发送确认。

Worker 测试额外覆盖 `/v1/client/events` 队列鉴权、游标、重复事件抑制、来电和短信事件入队。自动化和本地集成测试不能代替真实自建 Relay、运营商通话和 WSS 音频验收。

PCM 握手和真实音频路由只能在 Android 真机验证。

## 相关文档

- [Android 14 支持与验收边界](../../docs/android-14-support.md)
- [Android Standalone 主机](../../android-standalone/README.md)
- [VoWLAN 设计](../../docs/2026-09-11-vowlan-design.md)
- [配对协议](../../docs/samsung-hotspot-pairing-protocol.md)
