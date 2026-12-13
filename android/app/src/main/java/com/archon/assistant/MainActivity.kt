package com.archon.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var accessKeyInput: EditText
    private lateinit var statusText: TextView
    private var startAfterPermission = false

    private val preferences by lazy {
        getSharedPreferences("archon_private_settings", MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 10, 20)
        window.navigationBarColor = Color.rgb(5, 10, 20)
        buildScreen()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(5, 10, 20))
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(30), dp(24), dp(30))
        }

        content.addView(text("ARCHON", 36f, Color.WHITE, true))
        content.addView(text("YOUR PERSONAL AI ASSISTANT", 12f, Color.rgb(85, 190, 255), true).withTopMargin(4))
        content.addView(text("Phase 1 · Always-ready voice foundation", 15f, Color.rgb(190, 205, 225), false).withTopMargin(24))

        statusText = text(
            "Setup required: add your Picovoice AccessKey and both wake-word model files.",
            14f, Color.rgb(255, 205, 110), false
        ).withTopMargin(18) as TextView
        content.addView(statusText)
        content.addView(text("PICOVOICE ACCESS KEY", 12f, Color.rgb(135, 165, 195), true).withTopMargin(26))

        accessKeyInput = EditText(this).apply {
            hint = "Paste your AccessKey here"
            setHintTextColor(Color.rgb(105, 120, 140))
            setTextColor(Color.WHITE)
            textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            singleLine = true
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(Color.rgb(20, 31, 48))
            setText(preferences.getString(KEY_ACCESS_KEY, "") ?: "")
        }
        content.addView(accessKeyInput, matchWrapParams().withTopMargin(8))
        content.addView(actionButton("SAVE ACCESS KEY") {
            saveAccessKey()
            showStatus("AccessKey saved privately on this phone.", Color.rgb(120, 225, 170))
        }.withTopMargin(12))
        content.addView(actionButton("OPEN PICOVOICE CONSOLE") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.picovoice.ai/")))
        }.withTopMargin(8))
        content.addView(actionButton("START ALWAYS-ON LISTENING") {
            startListening()
        }.withTopMargin(24))
        content.addView(actionButton("STOP ARCHON") {
            stopService(Intent(this, ArchonListeningService::class.java).setAction(ArchonListeningService.ACTION_STOP))
            showStatus("ARCHON has been stopped.", Color.rgb(190, 205, 225))
        }.withTopMargin(8))

        content.addView(text(
            "Wake phrases: “Hey Archon” and “Archon”\\n" +
                "Wake-word detection is designed to run on-device. After a wake phrase, ARCHON listens for one spoken command and replies using your phone’s installed text-to-speech voice.\\n\\n" +
                "Add these files to the app assets folder named wakewords:\\n" +
                "• hey_archon_android.ppn\\n" +
                "• archon_android.ppn\\n\\n" +
                "Create both Android models in Picovoice Console. The AccessKey is stored only in this app’s private phone storage; do not put it in GitHub.",
            13f, Color.rgb(155, 175, 200), false
        ).withTopMargin(28))
        content.addView(text(
            "Privacy: the wake-word engine processes audio on-device. Speech recognition after activation uses the Android speech service; whether it works offline depends on the speech service and language pack installed on your phone.",
            12f, Color.rgb(115, 140, 165), false
        ).withTopMargin(18))

        scroll.addView(content)
        setContentView(scroll)
        if (hasWakeWordModels()) {
            showStatus("Wake-word model files found. Save your AccessKey, then start listening.", Color.rgb(120, 225, 170))
        }
    }

    private fun startListening() {
        saveAccessKey()
        if (accessKeyInput.text.toString().trim().isEmpty()) {
            showStatus("Paste and save your Picovoice AccessKey first.", Color.rgb(255, 170, 110))
            return
        }
        if (!hasWakeWordModels()) {
            showStatus(
                "Wake-word models are missing. Add hey_archon_android.ppn and archon_android.ppn to assets/wakewords, then build again.",
                Color.rgb(255, 190, 100)
            )
            return
        }

        val missing = requiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            startAfterPermission = true
            requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
            return
        }

        val serviceIntent = Intent(this, ArchonListeningService::class.java)
            .setAction(ArchonListeningService.ACTION_START)
        try {
            ContextCompat.startForegroundService(this, serviceIntent)
            showStatus("Starting ARCHON. The ongoing notification will show its listening status.", Color.rgb(120, 225, 170))
        } catch (error: Exception) {
            showStatus("Could not start listening: " + (error.localizedMessage ?: "permission or system restriction"), Color.rgb(255, 150, 130))
        }
    }

    private fun requiredPermissions(): List<String> {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        return permissions
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            val granted = requiredPermissions().all {
                ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
            }
            if (granted && startAfterPermission) {
                startAfterPermission = false
                startListening()
            } else {
                startAfterPermission = false
                showStatus("Microphone and notification permissions are needed to run ARCHON listening.", Color.rgb(255, 170, 110))
            }
        }
    }

    private fun saveAccessKey() {
        preferences.edit().putString(KEY_ACCESS_KEY, accessKeyInput.text.toString().trim()).apply()
    }

    private fun hasWakeWordModels(): Boolean {
        val required = listOf("wakewords/hey_archon_android.ppn", "wakewords/archon_android.ppn")
        return required.all { path -> runCatching { assets.open(path).use { } }.isSuccess }
    }

    private fun showStatus(message: String, color: Int) {
        statusText.text = message
        statusText.setTextColor(color)
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setLineSpacing(dp(3).toFloat(), 1f)
        }
    }

    private fun actionButton(label: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(22, 93, 150))
            setOnClickListener { action() }
        }
    }

    private fun matchWrapParams() =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun View.withTopMargin(value: Int): View {
        val params = matchWrapParams()
        params.topMargin = dp(value)
        layoutParams = params
        return this
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_PERMISSIONS = 1001
        private const val KEY_ACCESS_KEY = "picovoice_access_key"
    }
}
