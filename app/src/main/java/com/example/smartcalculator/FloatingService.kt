package com.example.smartcalculator

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var rootView: LinearLayout
    private lateinit var display: TextView
    private lateinit var params: WindowManager.LayoutParams

    private var current = "0"
    private var previous = 0.0
    private var operator = ""
    private var startNew = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(20).toFloat()
            }
            elevation = dp(8).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "⠿  Calculator"
            textSize = 16f
            setTextColor(Color.DKGRAY)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
            gravity = Gravity.CENTER_VERTICAL
        }
        val closeBtn = Button(this).apply {
            text = "✕"
            textSize = 16f
            setOnClickListener { stopSelf() }
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(40))
        }
        header.addView(title)
        header.addView(closeBtn)
        rootView.addView(header)

        display = TextView(this).apply {
            text = "0"
            textSize = 36f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(Color.BLACK)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(70)
            )
        }
        rootView.addView(display)

        val rows = listOf(
            listOf("C", "⌫", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "-"),
            listOf("1", "2", "3", "+"),
            listOf("+/-", "0", ".", "=")
        )

        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for (label in row) {
                val btn = Button(this).apply {
                    text = label
                    textSize = 20f
                    layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f).apply {
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    }
                    setOnClickListener { onButton(label) }
                }
                rowLayout.addView(btn)
            }
            rootView.addView(rowLayout)
        }

        params = WindowManager.LayoutParams(
            dp(320),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(20)
            y = dp(100)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        title.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(rootView, params)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(rootView, params)
    }

    private fun onButton(label: String) {
        when (label) {
            "C" -> {
                current = "0"
                previous = 0.0
                operator = ""
                startNew = true
            }
            "⌫" -> {
                current = if (current.length > 1) current.dropLast(1) else "0"
            }
            "+/-" -> {
                current = if (current.startsWith("-")) current.drop(1) else "-$current"
            }
            "%" -> {
                val v = current.toDoubleOrNull() ?: 0.0
                current = format(v / 100)
            }
            "+", "-", "×", "÷" -> {
                previous = current.toDoubleOrNull() ?: 0.0
                operator = label
                startNew = true
            }
            "=" -> {
                val v = current.toDoubleOrNull() ?: 0.0
                val result = when (operator) {
                    "+" -> previous + v
                    "-" -> previous - v
                    "×" -> previous * v
                    "÷" -> if (v == 0.0) 0.0 else previous / v
                    else -> v
                }
                current = format(result)
                operator = ""
                startNew = true
            }
            "." -> {
                if (startNew) {
                    current = "0."
                    startNew = false
                } else if (!current.contains(".")) {
                    current += "."
                }
            }
            else -> {
                if (startNew || current == "0") {
                    current = label
                    startNew = false
                } else {
                    current += label
                }
            }
        }
        display.text = current
    }

    private fun format(v: Double): String {
        return if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::rootView.isInitialized) {
            windowManager.removeView(rootView)
        }
    }
}
