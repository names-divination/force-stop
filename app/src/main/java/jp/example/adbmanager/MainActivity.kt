package jp.example.adbmanager

import android.app.Activity
import android.os.Bundle
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var packageInput: EditText
    private lateinit var output: TextView
    private var commandService: ICommandService? = null
    private var bound = false

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindCommandService()
                } else {
                    setStatus("Shizuku権限が許可されていません")
                }
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            commandService = ICommandService.Stub.asInterface(binder)
            runOnUiThread { setStatus("接続済み") }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            commandService = null
            bound = false
            runOnUiThread { setStatus("切断されました") }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        buildUi()
        refreshStatus()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        if (bound) {
            try {
                Shizuku.unbindUserService(userServiceArgs(), serviceConnection, true)
            } catch (_: Exception) { }
        }
        super.onDestroy()
    }

    private fun buildUi() {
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
            textSize = 14f
            text = "状態を確認中..."
            setPadding(0, padding / 2, 0, padding)
        }
        content.addView(status)

        val connectButton = Button(this).apply {
            text = "Shizukuに接続"
            setOnClickListener { requestShizukuPermission() }
        }
        content.addView(connectButton)

        packageInput = EditText(this).apply {
            hint = "パッケージ名（例: com.example.app）"
            editText.setSingleLine(true)
        }
        content.addView(packageInput)

        val enableButton = Button(this).apply {
            text = "有効化"
            setOnClickListener { runAction("enable") }
        }
        content.addView(enableButton)

        val stopButton = Button(this).apply {
            text = "強制停止"
            setOnClickListener { runAction("force-stop") }
        }
        content.addView(stopButton)

        output = TextView(this).apply {
            textSize = 14f
            setPadding(0, padding, 0, 0)
            text = "実行結果はここに表示されます。"
        }
        content.addView(output, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val scroll = ScrollView(this)
        scroll.addView(content)
        setContentView(scroll)
    }

    private fun refreshStatus() {
        val available = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        setStatus(if (available) "Shizukuを検出しました" else "Shizuku未接続")
    }

    private fun requestShizukuPermission() {
        if (!Shizuku.pingBinder()) {
            setStatus("Shizukuが起動していません。Shizukuアプリで起動してください。")
            return
        }

        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindCommandService()
        } else {
            Shizuku.requestPermission(REQUEST_CODE)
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
        try {
            Shizuku.bindUserService(userServiceArgs(), serviceConnection)
            bound = true
            setStatus("接続処理中...")
        } catch (e: Exception) {
            setStatus("接続失敗: ${e.message}")
        }
    }

    private fun runAction(action: String) {
        val pkg = packageInput.text.toString().trim()
        if (pkg.isEmpty()) {
            Toast.makeText(this, "パッケージ名を入力してください", Toast.LENGTH_SHORT).show()
            return
        }

        val service = commandService
        if (service == null) {
            output.text = "先にShizukuへ接続してください。"
            return
        }

        output.text = "実行中..."
        Thread {
            val result = try {
                service.execute(action, pkg)
            } catch (e: Exception) {
                "実行失敗: ${e.message}"
            }
            runOnUiThread { output.text = result }
        }.start()
    }

    private fun setStatus(message: String) {
        if (::status.isInitialized) status.text = "Shizuku状態: $message"
    }

    companion object {
        private const val REQUEST_CODE = 1001
    }
}
