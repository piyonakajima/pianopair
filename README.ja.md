<p align="center">
  <a href="https://github.com/piyonakajima/pianopair"><img src="docs/mark.svg" width="88" height="88" alt="PianoPair"></a>
</p>

<h1 align="center">PianoPair</h1>

<p align="center"><strong>弾いたままのMIDIと、タイミングを少し整えたMIDIを自動保存。Android用のBluetooth MIDIレコーダー。</strong></p>

<p align="center"><a href="README.md">English</a> &nbsp; · &nbsp; <strong>日本語</strong> &nbsp; · &nbsp; <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">
  <a href="https://github.com/piyonakajima/pianopair/releases/tag/v1.0.0"><img src="https://img.shields.io/badge/APK-v1.0.0-006b61?style=flat-square" alt="APK v1.0.0"></a>
  <a href="AndroidManifest.xml"><img src="https://img.shields.io/badge/Android-12%2B-107364?style=flat-square" alt="Android 12+"></a>
  <a href="#standby"><img src="https://img.shields.io/badge/Bluetooth-LE%20MIDI-17697a?style=flat-square" alt="Bluetooth LE MIDI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-af472e?style=flat-square" alt="MIT License"></a>
</p>

<p align="center">
  <a href="https://github.com/piyonakajima/pianopair/releases/download/v1.0.0/PianoPair-1.0.0.apk"><strong>署名済みAPKをダウンロード (109 KiB)</strong></a>
  &nbsp; · &nbsp; <a href="https://github.com/piyonakajima/pianopair/releases/tag/v1.0.0">リリースノート</a>
  &nbsp; · &nbsp; <a href="https://github.com/piyonakajima/pianopair/issues">Issues</a>
</p>

鍵盤に手を置いて、なんとなく弾いた4小節。気に入って録音ボタンを押した頃には、もう2小節目が思い出せない。PianoPairは、接続したピアノから最初の一音を受け取ると録音を始めます。弾き終わって少し待つと、手元に残るMIDIは2本。**原演奏**でそのときの間を聴き直したり、**補正版**にドラムを重ねてみたり。どちらを使うかは、あとで決められます。

<p align="center">
  <img src="docs/phone.png" alt="スマホでピアノを登録する画面" width="30%">
  <img src="docs/fold.png" alt="折りたたみ端末で原演奏と補正版を聴き比べる画面" width="64%">
</p>
<p align="center"><sub>スマホと折りたたみ端末を開いたときの表示例。演奏履歴はテストデータです。</sub></p>

<p align="center"><a href="#start">最初の録音</a> &nbsp; · &nbsp; <a href="#files">ファイル</a> &nbsp; · &nbsp; <a href="#timing">補正</a> &nbsp; · &nbsp; <a href="#standby">待受</a> &nbsp; · &nbsp; <a href="#faq">よくある質問</a> &nbsp; · &nbsp; <a href="#build">ビルド</a> &nbsp; · &nbsp; <a href="#contributing">開発に参加</a></p>

<a id="start"></a>

## 最初の録音

Android 12以降で、Bluetooth Low Energy（BLE）とMIDIに対応したスマホを使います。ピアノ側にはBluetooth MIDI機能か、ヤマハMD-BT01のようなMIDIアダプターが必要です。Bluetoothオーディオだけに対応したピアノからは、打鍵情報を受け取れません。

1. ダウンロードしたAPKを開いてインストールし、スマホのBluetoothとピアノの電源をオンにします。タブレットや別の音楽アプリがピアノに接続していたら、先に切断してください。
2. 「ピアノを探す」を押して「付近のデバイス」を許可し、アプリ内でMD-BT01などの接続先を選びます。通知も許可しておくと、ロック画面で接続を確認できます。登録できるのは1台です。
3. 「録音待ち」になったら、同じ4小節を続けて2回、2回目だけ左手を少し弱く弾いてみてください。最後の和音はダンパーペダルで伸ばし、指を離してからペダルを上げて12秒待ちます。
4. 「最近の演奏」で「原演奏」と「補正版」を聴き比べます。録音中に「ここで保存して次の演奏へ」を押せば、待たずに次のテイクを始められます。

1回目と2回目を別々に残したいときは、間でいったん鍵盤とペダルを離し、保存を待ってから次を弾きます。曲の途中に長い休符があるなら、先に「設定」で「演奏を区切る休止」を長めにしておくと安心です。

<details>
<summary>APKの照合方法と予備のダウンロード先</summary>

Linuxで照合する場合はAPKとチェックサムを同じフォルダに保存し、その中でコマンドを実行します。 [SHA256SUMS](https://github.com/piyonakajima/pianopair/releases/download/v1.0.0/SHA256SUMS) · [予備のAPK](https://github.com/piyonakajima/pianopair/raw/refs/heads/main/downloads/PianoPair-1.0.0.apk)

```text
ff106d94e3f22af91bb4b8e717a74cd9e48b9051f043ee31ab95e0832fe9579b  PianoPair-1.0.0.apk
```

```bash
sha256sum -c SHA256SUMS
```

</details>

<a id="files"></a>

## 1回の演奏からできる2本のMIDI

保存先はスマホの `Download/PianoPair/` です。同じ演奏から作ったファイルは、どれも `PP_20261231_204530_012` のように共通の日時で始まります。

| ファイル名の末尾 | 内容 | こんなときに |
| --- | --- | --- |
| `_Original.mid` | 打鍵と離鍵、強弱、ペダルなどを受信したタイミングで記録 | 左右の手のずれを確かめたい。テンポを揺らしたフレーズをそのまま残したい |
| `_Polished.mid` | 音程、強弱、ペダルのタイミングを保ったまま、音の出入りを少し調整 | ベースやドラムと合わせてみたい |
| `.musicxml` | 設定で追加。原演奏から作った大譜表の下書きに、推定できたコードを記載 | 楽譜ソフトで続きを清書したい |
| `_Preview.wav` | 設定で追加。補正版の冒頭を合成ピアノ音で最長30秒書き出す | MIDIを再生できない相手にもフレーズを聴いてほしい |

**DAWで聴き比べるなら**、「共有する」から「原演奏と補正版を一緒に」を選びます。2本を別々のトラックの同じ位置に置き、同じピアノ音源を割り当てます。読み込み時の自動クオンタイズはオフにして、片方ずつソロで再生してみてください。左手の低音から右手が入るまでの間に注目すると、違いをつかみやすくなります。

MIDIは2本とも演奏全体を収めた標準MIDI形式0です。1トラック、四分音符あたり15,360ティックで、テンポは1曲につき1つ。時刻は最も近いティックに丸めます。SysExを含むシステムメッセージは記録しません。演奏中に切断した場合は、鳴りっぱなしを防ぐために離鍵やペダル解除のイベントを補い、そこまでの保存を試みます。

<a id="timing"></a>

## 補正版はどれくらい変わる？

前後の拍が安定しているところで、1音だけ30ミリ秒遅れたとします。近くのペダル操作などが移動を妨げなければ、初期設定の35%で動くのは10.5ミリ秒。補正後も拍より19.5ミリ秒遅れて鳴ります。初期設定で1回の打鍵を動かす上限は12.6ミリ秒です。

![初期設定の35%では、30ミリ秒の遅れが19.5ミリ秒になる例](docs/timing.svg)

[補正処理](src/jp/piyonakajima/pianopair/MidiFiles.java)は近くの打鍵から拍の位置を推定します。和音は最初の音から30ミリ秒以内の打鍵をまとめて動かすので、指が鍵盤に触れる順番や時間差は残ります。拍がはっきりしないところや速い装飾音は、補正を見送ることがあります。打鍵のまとまりが4つ未満なら、2本のMIDIは同じ内容です。

「設定」で変更して「保存」を押すと、次に保存する演奏から反映します。過去のファイルはそのままです。

| 設定 | 初期値 | 調整の目安 |
| --- | --- | --- |
| タイミング補正 | 35% | 0〜100%。0%にすると2本とも原演奏と同じになります。 |
| 演奏を区切る休止 | 12秒 | 3〜90秒。鍵盤かダンパーが押されたままでも、操作が120秒間途絶えると録音を区切ります。 |
| テンポを自動推定 | オン | 推定値が倍や半分になるときはオフにして、40〜220 BPMの範囲で指定してください。 |
| 楽譜も保存する | オフ | 4分の4拍子、16分音符単位で記譜します。中央のドを境に上下段を分けるため、実際の運指やペダルの余韻は反映しません。 |
| 試聴音声も保存する | オフ | WAVを追加します。試聴ではペダルをオンとオフで扱いますが、MIDIには受信した細かな値が残ります。 |

<a id="standby"></a>

## 画面を消したときの待受と再接続

ピアノを登録すると、Androidのフォアグラウンドサービスが待受を始めます。待受が続いていれば、アプリの画面を閉じたあとでも、次にピアノの電源が入ったときに再接続を試みます。**通知に「接続済み」と表示されてから弾いてください。** 接続前の打鍵はあとから取り戻せません。

通知の「待受を停止」で止めた場合は、アプリの「待受を開始」で再開します。スマホの再起動やアプリ更新のあとは、待受がオンで権限も有効な場合に復帰を試みます。強制停止した場合はもう一度アプリを開いてください。

> [!IMPORTANT]
> 想定している組み合わせはKORG D1とヤマハMD-BT01です。接続・再接続の処理は模擬環境で確認しました。実機のBluetooth遅延、電源を入れ直したときの再接続、画面オフでの長時間待受は未検証です。大切な演奏の前に、スマホをロックして短い録音を試してください。

待受には電池を使います。Galaxyで画面を消すと待受が途切れる場合は、アプリ情報の「バッテリー」で「制限なし」を試してみてください。[接続と保存の詳しい手順](docs/guide.md)も用意しています。

<a id="faq"></a>

## よくある質問

<details>
<summary>ピアノが見つからないときは？</summary>

Bluetoothと「付近のデバイス」の権限を確認し、ほかのスマホやタブレットとの接続を切ります。MD-BT01ならランプの点滅も確認してください。短時間に何度も検索したあとは30秒待って再検索します。登録済みなら待受をいったん停止して再開します。アドレスが変わった場合は「機器変更」で再登録してください。

</details>

<details>
<summary>試聴が30秒で終わるのはなぜ？ ピアノ本体の音とは違う？</summary>

アプリ内の試聴とWAVには簡易ピアノ音源を使い、冒頭30秒までを鳴らします。最後まで聴くときは、MIDIファイルをDAWなどで開いてください。ピアノ本体の音色を残したい場合は、別途オーディオ録音が必要です。

</details>

<details>
<summary>昔の演奏が一覧にない。保存に失敗したときはどうする？</summary>

一覧に出るのは直近120件で、それ以前のファイルもダウンロードフォルダに残ります。ファイルを移動すると一覧から再生できなくなります。再インストール時に以前の一覧は引き継ぎません。保存が中断したときは空き容量を確保し、「再試行」を押すかアプリを開き直してください。端末内の一時記録から復旧を試みますが、演奏の一部が欠ける場合があります。

</details>

<details>
<summary>演奏データはどこかに送られる？</summary>

録音、補正、書き出しはすべて端末内で完結します。[Androidの権限設定](AndroidManifest.xml)にマイク、位置情報、インターネットの権限はありません。「共有する」を押したときは、自分で送り先のアプリを選びます。

</details>

<a id="build"></a>

## ソースからのビルド

BashとJDK 21があれば、6つのテストを実行できます。MIDIの解析、演奏の区切りと復旧、タイミング補正、楽譜と音声の生成、模擬デバイスとの接続を検証します。

```bash
git clone https://github.com/piyonakajima/pianopair.git
cd pianopair
bash tests/run.sh
```

APKのビルドにはLinuxでzip、OpenSSL、Android SDK Platform 35、Build Tools 35.0.0を用意します。`ANDROID_HOME` にSDKのルートを指定してから実行してください。

```bash
bash build.sh
```

出力先は `build/apk/PianoPair-1.0.0.apk` です。初回は `private/` に署名鍵とパスワードを作ります。どちらも公開せず、大切に保管してください。手元で異なる鍵を使って署名したAPKでは配布版を上書きできません。

ビルド後にMaven、curl、unzipを用意し、`bash verification/check.sh` を実行すると、RobolectricのAndroid 15環境でスマホと折りたたみ端末の表示、保存失敗後の再試行、待受サービスの開始・停止を確認できます。初回は依存ファイルをダウンロードします。[テスト手順の詳細](verification/README.md)

<a id="contributing"></a>

## 開発に参加する

[実機での動作報告](https://github.com/piyonakajima/pianopair/issues/new)を歓迎します。スマホの機種、Androidのバージョン、ピアノとアダプターの型番に加え、画面を消した状態でピアノの電源を入れ直したときの様子を教えてください。再接続できたか、接続後の一音目とペダルが残ったか、2本のMIDIを開けたかが分かると助かります。Bluetoothアドレスやご自身の演奏データは載せなくて大丈夫です。

コードを読むなら、接続処理は [PianoLink](src/jp/piyonakajima/pianopair/PianoLink.java)、演奏を区切る条件は [Capture](src/jp/piyonakajima/pianopair/Capture.java)、ファイルの保存は [Archive](src/jp/piyonakajima/pianopair/Archive.java) から追えます。修正を送るときは、問題を再現する小さなテストを [tests](tests/) に添えてもらえると助かります。

## ライセンス

[MIT License](LICENSE) · © 2026 [piyonakajima](https://github.com/piyonakajima)
