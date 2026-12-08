# Otacon Alarm

Kotlin + Jetpack Compose (Material 3) で作った Android 目覚ましアプリです。
「普通の目覚まし＋α」をコンセプトに、曜日繰り返し・柔軟なスヌーズ・音量フェードイン・
アラーム音のカスタマイズ (mp3 インポート対応) を備えています。

- パッケージ名: `jp.otacon.alarmapp`
- minSdk 26 (Android 8.0) / targetSdk 34 (Android 14) / compileSdk 34
- 言語: Kotlin 2.0.20, AGP 8.5.2, Gradle 8.9

## 機能

- **複数アラーム登録**: 時刻・ラベル・有効/無効トグル。一覧では次に鳴るアラームに「あと◯時間◯分後に鳴ります」を表示
- **曜日繰り返し**: 月〜日の任意の組み合わせ。空 = 単発 (鳴ったら自動で OFF)
- **スヌーズ**: 間隔 (1/5/10/15/20/30分) と最大回数 (なし/1/3/5/10回) をアラームごとに設定
- **音量フェードイン**: OFF / 10秒 / 30秒 / 60秒 / 120秒 から選択
- **アラーム音の選択**:
  - 端末のデフォルトアラーム音
  - 内蔵音 (やさしいチャイム、`res/raw/builtin_chime.wav`)
  - **端末からインポートした mp3 ファイル**
- **mp3 インポート**:
  - ファイルピッカー (`ActivityResultContracts.OpenDocument`、`audio/mpeg` / `audio/*`) で選択
  - 選択したファイルは**アプリ内部ストレージ (`filesDir/sounds/`) へコピーして永続化**する。
    content:// URI の読み取り権限は失効し得るため、URI 参照ではなくコピーを基本とし、
    「権限切れで鳴らない」問題を回避している
  - 編集画面の音選択リストで試聴 (プレビュー再生) が可能
  - インポート音源は一覧から削除可能。削除した音を使っていたアラームは自動でデフォルト音に戻る
- **テーマカラー**: ホーム左下の歯車 → 設定 →「テーマカラー変更」で 10 色のパレットから選択。選んだ色は即座にアプリ全体 (鳴動画面含む) に反映され、DataStore に保存される
- **削除前の確認**: アラーム・インポート音源の削除時は確認ダイアログを表示
- **クイズで解除**: 設定でONにすると、アラームを止めるにはメタルギアシリーズの4択クイズ (全30問からランダム出題・選択肢もシャッフル) に指定数 (1/2/3/5/10問) 正解する必要がある。間違えると正解と解説を表示して次の問題へ。ON の間は通知の「停止」ボタンを出さず、鳴動画面の戻る操作も無効。スヌーズはクイズなしで可能。問題データは `quiz/QuizBank.kt`
- **全画面での鳴動**: 「他のアプリの上に重ねて表示」を許可すると、スマホを使用中でも通知ではなく全画面の鳴動画面を表示する (未許可時はホーム画面のバナーと設定画面から許可できる)
- **鳴動中画面**: フルスクリーンインテントでロック画面上にも表示し、停止 / スヌーズ操作が可能
- **再起動後も復元**: `BOOT_COMPLETED` (＋アプリ更新・時刻/タイムゾーン変更) で有効なアラームをすべて再登録

## アーキテクチャ概要

```
app/src/main/java/jp/otacon/alarmapp/
├── MainActivity.kt            # 一覧/編集のホスト + 権限まわりのバナー
├── data/
│   ├── Alarm.kt               # Alarm / ImportedSound モデル
│   ├── AlarmRepository.kt     # DataStore Preferences に JSON で永続化
│   ├── SoundImporter.kt       # 選択ファイルを内部ストレージへコピー
│   └── SoundPreviewPlayer.kt  # 試聴再生 + 音源 URI 解決
├── scheduling/
│   ├── NextAlarmCalculator.kt # 次回鳴動時刻の計算 (純粋ロジック・単体テスト対象)
│   └── AlarmScheduler.kt      # AlarmManager への登録/解除
├── receiver/
│   ├── AlarmReceiver.kt       # 発火を受けて鳴動サービス起動 + 次回再登録
│   └── BootReceiver.kt        # 再起動後の再登録
├── service/
│   └── AlarmRingService.kt    # 鳴動 FGS (再生・フェードイン・バイブ・スヌーズ)
└── ui/
    ├── AlarmListScreen.kt
    ├── AlarmEditScreen.kt     # 時刻/曜日/スヌーズ/音 (インポート・試聴・削除)
    ├── AlarmRingActivity.kt   # 鳴動中画面
    └── MainViewModel.kt
```

### 永続化に DataStore を選んだ理由

アラームは最大でも数十件程度で、リレーションも検索も不要なため、Room のような
DB ライブラリは過剰と判断し、DataStore Preferences に JSON で保存する軽量な構成にした。
モデルが複雑化したら Room への移行を検討する。

## 権限まわりの注意

| 権限 | 用途 / 扱い |
|---|---|
| `USE_EXACT_ALARM` | **採用**。アラーム時計アプリの本体機能向け権限で、Android 12〜14 でもユーザー操作なしに exact alarm が使える |
| `SCHEDULE_EXACT_ALARM` | **Android 12 (API 31/32) 限定で宣言** (`maxSdkVersion="32"`)。`USE_EXACT_ALARM` は API 33 以降にしか存在しないため、12 ではこちらで exact alarm を使う (12 では既定で許可)。13+ では既定で拒否されるため使わない。コード側は `canScheduleExactAlarms()` を確認し、万一 false の場合は `setAndAllowWhileIdle` へフォールバック＋設定画面への導線バナーを出す |
| `USE_FULL_SCREEN_INTENT` | 鳴動画面の表示用。Android 14 ではアラーム/通話系アプリ以外は既定で無効化される点に注意 (本アプリはアラーム用途のため対象カテゴリ) |
| `SYSTEM_ALERT_WINDOW` | 「他のアプリの上に重ねて表示」。端末の使用中は全画面通知が通知表示 (ヘッドアップ) になり、バックグラウンドからの画面起動も禁止されているため、この許可で極小の重ね表示を一瞬出してから鳴動画面を開く。未許可でも鳴動自体は通常どおり行われる |
| `POST_NOTIFICATIONS` | Android 13+ で実行時許可をリクエスト |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 鳴動中サービス用。Android 14 の FGS タイプ申告 (specialUse + subtype プロパティ) に対応済み |
| `RECEIVE_BOOT_COMPLETED` | 再起動後のアラーム復元用 |
| `VIBRATE` / `WAKE_LOCK` | 鳴動時のバイブレーション / CPU 起動維持 |

> Google Play に公開する場合は `USE_EXACT_ALARM` の用途申告 (アラームアプリであること) が
> 必要です。個人利用・サイドロードでは問題ありません。

## 確実に鳴らすための設計

- 登録は `AlarmManager.setAlarmClock()` を使用。Doze 中でも定刻に発火し、ステータスバーに次回アラームが表示される
- 鳴動サービスは起動直後に仮通知で `startForeground` し、DB 読み込みの遅延で FGS 起動制限に引っかからないようにしている
- 音源は「指定音 → 内蔵チャイム → 端末デフォルト」の順に試し、インポート音源の破損や端末にアラーム音がない場合でも無音にならない
- 単発アラームのスヌーズは、本体が OFF になった後も鳴る (ユーザーが OFF/削除した場合はスヌーズも解除)
- 通知からの停止・10分の自動停止時は鳴動画面も自動で閉じる
- 鳴動画面が表示されたら、通知はポップアップしない控えめなものに切り替え、画面に重ならないようにする
- AlarmManager に鳴動画面 (Activity) を直接登録する方式は、新しい Android ではバックグラウンド起動制限でブロックされ鳴らなくなるため採用していない

## ビルド方法

### Android Studio
そのままプロジェクトを開けばビルドできます (Gradle 8.9 / JDK 17 を使用)。

### コマンドライン
Windows では `gradlew.bat`、macOS/Linux では `./gradlew` を使います。
```bash
./gradlew assembleDebug        # デバッグ APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # 単体テスト (NextAlarmCalculator)
```

JDK 17 と Android SDK (platform 34 / build-tools 34.0.0) が必要です。
`local.properties` の `sdk.dir` は各自の環境に合わせてください (このリポジトリには含まれません)。

## テスト

`NextAlarmCalculator` の単体テスト (`app/src/test/.../NextAlarmCalculatorTest.kt`) で、
単発 (当日/翌日)、繰り返し (次の該当曜日・翌週回り)、無効時は null、を検証しています。

## 既知の制約・残課題

- 鳴動の最大継続時間は10分で自動停止 (鳴りっぱなし防止)
- 鳴動中画面の表示はフルスクリーンインテント経由。端末設定で通知が無効化されていると
  画面が出ず音だけになる場合がある
- アラーム音量は端末の「アラーム音量」に追従する (アプリ内音量設定は未実装)
- インポート可能な形式はファイルピッカーで選べる音声全般 (想定は mp3)。
  形式チェックや容量制限は未実装
