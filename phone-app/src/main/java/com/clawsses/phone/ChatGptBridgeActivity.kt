package com.clawsses.phone

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ActivityNotFoundException
import android.widget.*
import android.view.ViewGroup

class ChatGptBridgeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
        }
        val prompt = EditText(this).apply {
            hint = "Ask your ChatGPT assistant"
            minLines = 3
            setText(savedInstanceState?.getString("prompt") ?: "")
        }
        layout.addView(TextView(this).apply {
            text = "ChatGPT Bridge — manual handoff prototype\nUse your signed-in ChatGPT app. No API key or server required."
            textSize = 18f
        })
        layout.addView(prompt)
        fun addButton(label: String, action: () -> Unit) {
            layout.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        }
        addButton("Copy prompt and open ChatGPT") {
            if (prompt.text.isBlank()) {
                Toast.makeText(this, "Enter a prompt first", Toast.LENGTH_SHORT).show()
            } else {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("ChatGPT prompt", prompt.text.toString()))
                val launch = packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
                if (launch != null) {
                    startActivity(launch)
                } else {
                    Toast.makeText(this, "Open ChatGPT manually and paste the prompt", Toast.LENGTH_LONG).show()
                }
            }
        }
        addButton("Share prompt using Android") {
            if (prompt.text.isNotBlank()) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, prompt.text.toString())
                }
                startActivity(Intent.createChooser(send, "Share prompt"))
            }
        }
        layout.addView(TextView(this).apply {
            text = "Paste and send the prompt in ChatGPT yourself. Responses stay in ChatGPT. Automatic response capture and glasses HUD delivery are not implemented."
        })
        setContentView(ScrollView(this).apply { addView(layout) })
    }
}
