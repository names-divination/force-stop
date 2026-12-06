
package jp.example.adbmanager

import android.os.Process

/**
 * This service runs with Shizuku's shell identity (normally UID 2000 in ADB mode).
 * It permits force-stop requests for installed packages.
 */
class CommandService : ICommandService.Stub() {

    override fun execute(action: String, packageName: String): String {
        if (!PACKAGE_NAME.matches(packageName)) {
            return "エラー: パッケージ名の形式が正しくありません。"
        }

        if (Process.myUid() != 2000) {
            return "ADBモード（UID 2000）で起動したShizukuが必要です。現在のUID: ${Process.myUid()}"
        }

        // すべてのインストール済みパッケージを取得
        val installed = runCommand("pm", "list", "packages")

        if (installed.exitCode != 0) {
            return "アプリ一覧を取得できませんでした。\n${installed.output}"
        }

        val isInstalled = installed.output.lineSequence()
            .map { it.trim().removePrefix("package:") }
            .any { it == packageName }

        if (!isInstalled) {
            return "エラー: 指定されたパッケージがインストールされていません。"
        }

        // force-stop のみ対応
        if (action != "force-stop") {
            return "エラー: 未対応の操作です。force-stop のみ実行できます。"
        }

        val result = runCommand(
            "am",
            "force-stop",
            "--user",
            "0",
            packageName
        )

        return buildString {
            append(if (result.exitCode == 0) "実行結果" else "実行エラー")
            append(" (exit=${result.exitCode})")

            if (result.output.isNotBlank()) {
                append("\n")
                append(result.output.trim())
            }

            if (result.exitCode == 0 && result.output.isBlank()) {
                append("\n強制停止コマンドを送信しました。")
            }
        }
    }

    private data class CommandResult(
        val exitCode: Int,
        val output: String
    )

    private fun runCommand(vararg args: String): CommandResult {
        return try {
            val process = ProcessBuilder(*args)
                .redirectErrorStream(true)
                .start()

            val output = process.inputStream.bufferedReader().use {
                it.readText()
            }

            val exitCode = process.waitFor()

            CommandResult(exitCode, output)
        } catch (e: Exception) {
            CommandResult(-1, e.message ?: e.javaClass.simpleName)
        }
    }

    companion object {
        private val PACKAGE_NAME =
            Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")
    }
}
