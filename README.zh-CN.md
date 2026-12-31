<p align="center">
  <a href="https://github.com/piyonakajima/pianopair"><img src="docs/mark.svg" width="88" height="88" alt="PianoPair"></a>
</p>

<h1 align="center">PianoPair</h1>

<p align="center"><strong>适用于 Android 的蓝牙 MIDI 钢琴录音应用。弹一次，同时保存原版和轻微校正的版本。</strong></p>

<p align="center"><a href="README.md">English</a> &nbsp; · &nbsp; <a href="README.ja.md">日本語</a> &nbsp; · &nbsp; <strong>简体中文</strong></p>

<p align="center">
  <a href="https://github.com/piyonakajima/pianopair/releases/tag/v1.0.0"><img src="https://img.shields.io/badge/APK-v1.0.0-006b61?style=flat-square" alt="APK v1.0.0"></a>
  <a href="AndroidManifest.xml"><img src="https://img.shields.io/badge/Android-12%2B-107364?style=flat-square" alt="Android 12+"></a>
  <a href="#standby"><img src="https://img.shields.io/badge/Bluetooth-LE%20MIDI-17697a?style=flat-square" alt="Bluetooth LE MIDI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-af472e?style=flat-square" alt="MIT License"></a>
</p>

<p align="center">
  <a href="https://github.com/piyonakajima/pianopair/releases/download/v1.0.0/PianoPair-1.0.0.apk"><strong>下载已签名的 APK (109 KiB)</strong></a>
  &nbsp; · &nbsp; <a href="https://github.com/piyonakajima/pianopair/releases/tag/v1.0.0">版本说明</a>
  &nbsp; · &nbsp; <a href="https://github.com/piyonakajima/pianopair/issues">反馈问题</a>
</p>

随手弹出一段喜欢的旋律，等拿起手机，已经想不起第二小节是怎么接的了。PianoPair 让你坐到琴前就能开始记录。连上蓝牙 MIDI 后，第一个音符会触发录制。弹完稍停片刻，手机就会保存两份 MIDI，一份保留原来的节奏，另一份轻微调整落键时间。回听之后，再决定用哪一份。

<p align="center">
  <img src="docs/phone.png" alt="在手机上登记钢琴" width="30%">
  <img src="docs/fold.png" alt="在折叠屏上对比原版和校正版" width="64%">
</p>
<p align="center"><sub>手机和折叠屏展开后的界面。演奏记录为模拟数据，应用界面为日文。</sub></p>

<p align="center"><a href="#start">快速开始</a> &nbsp; · &nbsp; <a href="#files">文件</a> &nbsp; · &nbsp; <a href="#timing">校正</a> &nbsp; · &nbsp; <a href="#standby">待机</a> &nbsp; · &nbsp; <a href="#faq">常见问题</a> &nbsp; · &nbsp; <a href="#build">构建</a> &nbsp; · &nbsp; <a href="#contributing">参与项目</a></p>

<a id="start"></a>

## 第一次录制

手机需要运行 Android 12 或更高版本，并支持低功耗蓝牙（BLE）和 MIDI。电钢琴可以自带蓝牙 MIDI，也可以通过雅马哈 MD-BT01 这类适配器发送 MIDI。仅支持蓝牙音频的琴无法传送按键信息。

PianoPair 1.0.0 的界面为日文。下面保留了按钮原文，方便对照操作。

1. 下载并安装 APK。打开手机蓝牙和电钢琴的电源。如果平板或其他音乐应用已连接这台琴，先断开连接。
2. 点「ピアノを探す」（搜索钢琴），允许访问附近的设备。建议同时允许通知，方便在锁屏时查看连接状态。在应用里选中设备，例如 MD-BT01。一次只能登记一台琴。
3. 等屏幕显示「録音待ち」（等待录制）。把同样的四小节连弹两遍，第二遍把左手弹轻一点，最后一个和弦踩住延音踏板。先松开琴键，再抬起踏板，静候 12 秒。
4. 在「最近の演奏」（最近的演奏）中，分别点「原演奏」（原版）和「補正版」（校正版）。想马上开始下一遍，可以在演奏结束时点「ここで保存して次の演奏へ」（保存并开始下一段）。

想把两遍练习录成两段？在两遍之间也松开琴键和踏板，等到第一段保存完毕再继续。如果曲子中间有长休止，可以在「設定」（设置）里延长自动分段的等待时间。

<details>
<summary>校验 APK 或使用备用下载链接</summary>

在 Linux 上，将校验文件和 APK 放在同一个目录，进入该目录后运行命令。 [SHA256SUMS](https://github.com/piyonakajima/pianopair/releases/download/v1.0.0/SHA256SUMS) · [备用 APK](https://github.com/piyonakajima/pianopair/raw/refs/heads/main/downloads/PianoPair-1.0.0.apk)

```text
ff106d94e3f22af91bb4b8e717a74cd9e48b9051f043ee31ab95e0832fe9579b  PianoPair-1.0.0.apk
```

```bash
sha256sum -c SHA256SUMS
```

</details>

<a id="files"></a>

## 一次演奏，两份 MIDI

文件保存在手机的 `Download/PianoPair/` 目录。同一次演奏的文件名都以相同的时间戳开头，例如 `PP_20261231_204530_012`。

| 文件名后缀 | 内容 | 使用场景 |
| --- | --- | --- |
| `_Original.mid` | 按接收时间记录按键、力度、踏板和其他 MIDI 通道消息 | 回听练习，检查左右手的配合 |
| `_Polished.mid` | 轻微调整音符的起止时间，保留音高、力度和踏板时序 | 导入编曲软件，试配鼓和贝斯 |
| `.musicxml` | 可选。根据原版生成双谱表草稿，标注能识别的和弦 | 导入制谱软件，继续整理记谱 |
| `_Preview.wav` | 可选。用合成钢琴音色播放校正版的前 30 秒，短于 30 秒时保留整段 | 发给没有 MIDI 播放器的朋友 |

点「共有する」（分享），选择「原演奏と補正版を一緒に」（同时分享两份 MIDI）。在数字音频工作站（DAW）里，把两个文件分别拖到两条乐器轨的同一起点，加载同一款钢琴音源，关掉导入时的自动量化。轮流独奏这两条轨道，听听哪一版的重拍更合适。

两份 MIDI 都包含完整演奏，采用标准 MIDI 文件格式 0，单轨，每四分音符 15,360 个 tick，整段使用一个速度值。时间会舍入到最近的 tick。PianoPair 不记录系统消息或 SysEx。若连接中途断开，应用会尝试保存当前片段，并补上缺失的松键和踏板释放消息，避免回放时一直响。

<a id="timing"></a>

## 校正会改动多少

假设前后几拍很稳，其中一个音晚了 30 毫秒，且附近没有踏板等事件限制它移动。按默认的 35% 强度，这个音会提前 10.5 毫秒，仍然比拍点晚 19.5 毫秒。默认强度下，单次落键最多移动 12.6 毫秒。

![校正强度为 35% 时，原本晚了 30 毫秒的音符仍比拍点晚 19.5 毫秒](docs/timing.svg)

[校正算法](src/jp/piyonakajima/pianopair/MidiFiles.java) 会参考附近的落键来判断拍点。从一组音的第一个音算起，30 毫秒内按下的音会一起移动，保留和弦内部的时间差。遇到节拍不明确的片段或很快的装饰音，算法会跳过校正。如果整段不到四组落键，两份 MIDI 会完全相同。

在「設定」里修改后点「保存」。新设置只影响之后保存的演奏。

| 设置 | 默认值 | 调整建议 |
| --- | --- | --- |
| タイミング補正（校正强度） | 35% | 可调范围为 0% 至 100%。设为 0% 时，两份 MIDI 完全相同。 |
| 演奏を区切る休止（分段间隔） | 12 秒 | 可选 3 至 90 秒。若琴键或延音踏板一直处于按下状态，连续 120 秒没有相关操作也会结束录制。 |
| テンポを自動推定（自动测速） | 开启 | 如果估出的速度快了一倍或慢了一半，关闭后可手动指定 40 至 220 BPM。 |
| 楽譜も保存する（保存乐谱） | 关闭 | 按 4/4 拍和十六分音符网格生成草稿。以中央 C 为界划分上下谱表，不判断实际用手，也不计入踏板延音。 |
| 試聴音声も保存する（保存试听音频） | 关闭 | 额外导出 WAV。试听时踏板按开关处理，MIDI 文件仍保留收到的踏板数值。 |

<a id="standby"></a>

## 熄屏与自动重连

登记钢琴后，PianoPair 会启动 Android 前台服务。只要待机服务仍在运行，离开应用或熄屏后，它也会尝试在下次开琴时自动重连。等通知显示「接続済み」（已连接）再弹，连接完成前弹的音无法补录。

在通知中点「待受を停止」会停止待机。下次需要打开应用，点「待受を開始」重新启动。手机重启或应用更新后，只有之前开启了待机并且授权仍然有效，应用才会尝试恢复服务。强行停止应用后，请重新打开它。

待机会消耗电量。如果 Galaxy 熄屏后频繁断连，可在应用信息的电池设置中尝试选择“不受限制”。KORG D1 搭配雅马哈 MD-BT01 是预期使用场景，目前只在模拟环境中测试了连接和重连逻辑。实际蓝牙延迟、开琴重连和长时间熄屏待机仍需在真机上验证。重要演奏前，建议先锁屏试录一小段并检查文件。

<a id="faq"></a>

## 常见问题

<details>
<summary>搜索不到钢琴，或开琴后一直没有连上？</summary>

确认蓝牙已开启，应用有“附近的设备”权限，钢琴没有连到其他手机或平板。使用 MD-BT01 时，检查指示灯是否在闪烁。短时间内反复搜索后，可等 30 秒再试。已登记的琴可以先停止待机再重新启动。如果设备地址变了，点「機器変更」（更换设备）重新登记。

</details>

<details>
<summary>为什么只能听到 30 秒，音色也和琴上的不同？</summary>

应用内试听和 WAV 使用合成钢琴音色，最多播放开头 30 秒。要听完整演奏，请用 MIDI 播放器或编曲软件打开任意一份 MIDI。要保留电钢琴本身的音色，需要另行录制音频。

</details>

<details>
<summary>找不到之前的演奏，或保存中断了怎么办？</summary>

应用仅列出最近 120 次演奏，更早的文件仍在下载目录。移动文件或重装应用后，原列表可能无法使用。若保存中断，先腾出存储空间，再点「再試行」（重试）或重新打开应用。PianoPair 会尝试从本地临时记录中恢复演奏，但无法保证全部找回。

</details>

<details>
<summary>演奏数据会上传吗？</summary>

录制、校正和导出都在手机上完成。[应用清单](AndroidManifest.xml) 没有申请麦克风、定位或互联网权限。点「共有する」后，由你选择接收文件的应用。

</details>

<a id="build"></a>

## 从源码构建

用 Bash 和 JDK 21 就能运行六组核心测试。测试涵盖 MIDI 消息解析、录制与恢复、时间校正、乐谱与音频生成，以及模拟设备的连接和重连。

```bash
git clone https://github.com/piyonakajima/pianopair.git
cd pianopair
bash tests/run.sh
```

要构建 APK，请在 Linux 上准备 Bash、JDK 21、zip、OpenSSL、Android SDK Platform 35 和 Build Tools 35.0.0。将 `ANDROID_HOME` 指向本机 Android SDK 的根目录，然后运行以下命令。

```bash
bash build.sh
```

生成的文件位于 `build/apk/PianoPair-1.0.0.apk`。首次构建会在 `private/` 下生成本地签名密钥和密码，请妥善保管，切勿提交到仓库。自行签名的 APK 无法直接覆盖签名不同的发布版。

构建后，安装 Maven、curl 和 unzip，再运行 `bash verification/check.sh`，即可在 Robolectric 模拟的 Android 15 环境中检查手机和折叠屏布局、保存失败后的重试以及待机服务的启动和停止。首次运行需要下载依赖。详见[测试说明（日文）](verification/README.md)。

<a id="contributing"></a>

## 参与项目

如果你有支持蓝牙 MIDI 的琴，欢迎[分享一次真机测试的结果](https://github.com/piyonakajima/pianopair/issues/new)。请写明手机型号、Android 版本、琴和蓝牙适配器型号，以及熄屏后重新开琴能否连上、第一音是否录到、踏板是否正常、两份 MIDI 能否打开。请隐去蓝牙地址等个人信息，无需附上私人演奏文件。

想改进录制或导出逻辑，可以从 [PianoLink.java](src/jp/piyonakajima/pianopair/PianoLink.java) 的连接流程、[Capture.java](src/jp/piyonakajima/pianopair/Capture.java) 的分段规则和 [Archive.java](src/jp/piyonakajima/pianopair/Archive.java) 的写入流程入手。修复问题时，欢迎在 [tests](tests/) 中补上能复现问题的最小测试。

## 许可证

[MIT License](LICENSE) · © 2026 [piyonakajima](https://github.com/piyonakajima)
