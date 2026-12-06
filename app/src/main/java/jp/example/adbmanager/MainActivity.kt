
package jp.example.adbmanager

import android.app.Activity
import android.os.Bundle
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import android.content.pm.PackageManager
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku

class MainActivity : Activity() {

    private lateinit var status: TextView
    private var commandService: ICommandService? = null
    private var bound = false
    private var executionStarted = false

    private val prefs by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindCommandService()
                } else {
                    showStatusUi("Shizuku権限が許可されていません。")
                }
            }
        }

    private val serviceConnection = object : ServiceConnection {

        override fun onServiceConnected(
            name: ComponentName?,
            binder: IBinder?
        ) {
            commandService = ICommandService.Stub.asInterface(binder)

            val pkg = prefs.getString(KEY_PACKAGE, null)

            if (pkg != null) {
                executeForceStop(pkg)
            } else {
                showStatusUi("保存されたパッケージ名がありません。")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            commandService = null
            bound = false
            showStatusUi("Shizukuとの接続が切断されました。")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Shizuku.addRequestPermissionResultListener(permissionListener)

        val savedPackage = prefs.getString(KEY_PACKAGE, null)

        if (savedPackage == null) {
            showSetupUi()
        } else {
            startExecution(savedPackage)
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)

        if (bound) {
            try {
                Shizuku.unbindUserService(
                    userServiceArgs(),
                    serviceConnection,
                    true
                )
            } catch (_: Exception) {
            }
        }

        super.onDestroy()
    }

    // 初回起動時の入力画面
    private fun showSetupUi() {
        val padding = (20 * resources.displayMetrics.density).toInt()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        val title = TextView(this).apply {
            text = "ADB Manager"
            textSize = 26f
        }
        content.addView(title)

        val description = TextView(this).apply {
            text = "強制停止するアプリのパッケージ名を入力してください。"
            setPadding(0, padding, 0, padding)
        }
        content.addView(description)

        val packageInput = EditText(this).apply {
            hint = "例: com.example.app"
            setSingleLine(true)
        }
        content.addView(packageInput)

        val saveButton = Button(this).apply {
            text = "保存して実行"
            setOnClickListener {
                val pkg = packageInput.text.toString().trim()

                if (!PACKAGE_NAME.matches(pkg)) {
                    Toast.makeText(
                        this@MainActivity,
                        "パッケージ名の形式が正しくありません。",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }

                if (pkg == packageName) {
                    Toast.makeText(
                        this@MainActivity,
                        "自分自身は対象にできません。",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }

                prefs.edit()
                    .putString(KEY_PACKAGE, pkg)
                    .apply()

                startExecution(pkg)
            }
        }
        content.addView(saveButton)

        setContentView(content)
    }

    // Shizukuの確認と接続
    private fun startExecution(pkg: String) {
        executionStarted = false

        showStatusUi("Shizukuを確認しています...")

        if (!Shizuku.pingBinder()) {
            showStatusUi(
                "Shizukuが起動していません。Shizukuを起動してから再試行してください。",
                pkg
            )
            return
        }

        try {
            if (Shizuku.checkSelfPermission() ==
                PackageManager.PERMISSION_GRANTED
            ) {
                bindCommandService()
            } else {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        } catch (e: Exception) {
            showStatusUi("Shizukuの確認に失敗しました: ${e.message}", pkg)
        }
    }

    private fun userServiceArgs(): Shizuku.UserServiceArgs {
        return Shizuku.UserServiceArgs(
            ComponentName(packageName, CommandService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("command")
            .debuggable(BuildConfig.DEBUG)
            .version(1)
    }

    private fun bindCommandService() {
        if (bound) return

        try {
            Shizuku.bindUserService(
                userServiceArgs(),
                serviceConnection
            )
            bound = true
            showStatusUi("Shizukuに接続しています...")
        } catch (e: Exception) {
            showStatusUi("接続失敗: ${e.message}")
        }
    }

    // 強制停止を実行
    private fun executeForceStop(pkg: String) {
        if (executionStarted) return

        val service = commandService

        if (service == null) {
            showStatusUi("CommandServiceに接続できませんでした。")
            return
        }

        executionStarted = true
        showStatusUi("強制停止を実行しています...")

        Thread {
            val result = try {
                service.execute("force-stop", pkg)
            } catch (e: Exception) {
                "実行失敗: ${e.message}"
            }

            runOnUiThread {
                if (result.startsWith("実行結果 (exit=0)")) {
                    Toast.makeText(
                        this,
                        "強制停止しました。",
                        Toast.LENGTH_SHORT
                    ).show()

                    finish()
                } else {
                    executionStarted = false
                    showStatusUi(result)
                }
            }
        }.start()
    }

    // 状態表示と再試行画面
    private fun showStatusUi(
        message: String,
        retryPackage: String? = prefs.getString(KEY_PACKAGE, null)
    ) {
        val padding = (20 * resources.displayMetrics.density).toInt()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        val title = TextView(this).apply {
            text = "ADB Manager"
            textSize = 26f
        }
        content.addView(title)

        status = TextView(this).apply {
            text = message
            textSize = 15f
            setPadding(0, padding, 0, padding)
        }
        content.addView(status)

        if (retryPackage != null) {
            val retryButton = Button(this).apply {
                text = "再試行"
                setOnClickListener {
                    if (bound) {
                        try {
                            Shizuku.unbindUserService(
                                userServiceArgs(),
                                serviceConnection,
                                true
                            )
                        } catch (_: Exception) {
                        }
                        bound = false
                    }

                    commandService = null
                    startExecution(retryPackage)
                }
            }
            content.addView(retryButton)
        }

        setContentView(content)
    }

    companion object {
        private const val REQUEST_CODE = 1001
        private const val PREFS_NAME = "adb_manager_settings"
        private const val KEY_PACKAGE = "target_package"

        private val PACKAGE_NAME =
            Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")
    }
}
