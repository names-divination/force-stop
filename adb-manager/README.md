# ADB Manager

Shizuku (ADB mode) を利用して、ユーザーがインストールした一般アプリを操作する小さなAndroidサンプルです。

## 機能
- Shizukuの権限確認・接続
- パッケージ名を入力
- ユーザーアプリの有効化
- ユーザーアプリの強制停止
- 実行結果を画面に表示

## 安全上の制限
- `pm list packages -3` に含まれるユーザーインストールアプリだけを対象にします。
- システムアプリ、管理アプリ、保護アプリは対象にしません。
- Shizukuの権限はユーザーがShizuku画面で明示的に許可する必要があります。
- ADBモード（UID 2000）を前提にしています。rootモードでは動作を拒否します。

## ビルド
GitHubへこのフォルダの中身をpushすると、GitHub ActionsがAPKをビルドします。
Actionsタブの `Build APK` → 実行結果 → Artifacts から `adb-manager-debug-apk` を取得してください。

ローカルでビルドする場合:
```bash
gradle assembleDebug
```

## 必要なもの
- JDK 17
- Android SDK
- Gradle 8.11.1
- Android端末にインストールしたShizuku

## Shizuku
公式ドキュメント: https://github.com/RikkaApps/Shizuku-API
