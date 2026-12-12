package com.ch3v.trojanlab

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var logView: TextView
    private lateinit var statusView: TextView
    private val events = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(12, 12, 12)
        window.navigationBarColor = Color.rgb(12, 12, 12)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 30, 24, 20)
            setBackgroundColor(Color.rgb(12, 12, 12))
        }
        root.addView(TextView(this).apply {
            text = "CH3V // TROJAN LAB"
            setTextColor(Color.rgb(255, 75, 75))
            textSize = 25f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "ANDROID SECURITY DEMONSTRATION"
            setTextColor(Color.LTGRAY)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 22)
        })
        statusView = TextView(this).apply {
            text = "STATUS: IDLE"
            setTextColor(Color.rgb(100, 230, 150))
            textSize = 15f
            typeface = Typeface.MONOSPACE
        }
        root.addView(statusView)
        root.addView(actionButton("RUN SAFE SIMULATION") { simulate() })
        root.addView(actionButton("SHOW SECURITY SUMMARY") { summary() })
        root.addView(actionButton("CLEAR EVENT LOG") {
            events.clear()
            statusView.text = "STATUS: IDLE"
            addEvent("Event log cleared.")
        })
        root.addView(TextView(this).apply {
            text = "\\n[ LOCAL EVENT LOG ]"
            setTextColor(Color.rgb(255, 120, 120))
            typeface = Typeface.MONOSPACE
            textSize = 14f
        })
        logView = TextView(this).apply {
            setTextColor(Color.rgb(190, 220, 190))
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setPadding(0, 8, 0, 12)
            text = "No events yet."
        }
        root.addView(ScrollView(this).apply { addView(logView) },
            LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "SIMULATION ONLY — no payload, data collection, network access, persistence, or device modification."
            setTextColor(Color.GRAY)
            textSize = 10f
            gravity = Gravity.CENTER
            setPadding(0, 14, 0, 0)
        })
        setContentView(root)
        addEvent("CH3V Trojan Lab started.")
        addEvent("Safe mode enabled; no device changes will be made.")
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(105, 25, 30))
        typeface = Typeface.MONOSPACE
        setOnClickListener { action() }
    }

    private fun simulate() {
        statusView.text = "STATUS: SIMULATION COMPLETE"
        addEvent("Demo trigger received.")
        addEvent("Pretending to inspect an attachment (simulation).")
        addEvent("No file was opened, modified, or transmitted.")
        addEvent("No permissions requested; no payload executed.")
        addEvent("Result: simulated Trojan behavior safely contained.")
    }

    private fun summary() {
        addEvent("SECURITY SUMMARY:")
        addEvent("Network access: not requested")
        addEvent("Sensitive permissions: none")
        addEvent("Background persistence: absent")
        addEvent("Device files modified: none")
        addEvent("Status: SAFE DEMONSTRATION")
    }

    private fun addEvent(message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        events.add("[$time] $message")
        logView.text = events.joinToString("\\n").ifEmpty { "No events yet." }
    }
}
