package com.example.smartcalculator

import android.app.AlertDialog
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var rootView: LinearLayout
    private lateinit var bubbleView: Button
    private lateinit var display: TextView
    private lateinit var expressionView: TextView
    private lateinit var historyPanel: LinearLayout
    private lateinit var historyList: LinearLayout
    private lateinit var searchBox: EditText
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var bubbleParams: WindowManager.LayoutParams

    private val allButtons = mutableListOf<Button>()
    private val rowLayouts = mutableListOf<LinearLayout>()
    private var widthDp = 320
    private var isFull = true
    private var darkMode = false

    private var current = "0"
    private var previous = 0.0
    private var operator = ""
    private var expression = ""
    private var startNew = true

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        widthDp = prefs.getInt("width", 320)
        darkMode = prefs.getBoolean("dark", false)

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            setText("⠿ Calc")
            textSize = 15f
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(title)

        fun tool(label: String, action: () -> Unit): Button {
            val b = Button(this).apply {
                setText(label)
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
                setOnClickListener { action() }
            }
            allButtons.add(b)
            header.addView(b)
            return b
        }
        tool("🕘") { toggleHistory() }
        tool("⛶") { setFullScreen() }
        tool("−") { resize(-30) }
        tool("+") { resize(30) }
        tool("●") { minimize() }
        tool("🌙") { toggleDark() }
        tool("✕") { stopSelf() }
        rootView.addView(header)

        historyPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        searchBox = EditText(this).apply {
            hint = "হিস্টরি খুঁজো..."
            textSize = 15f
            setOnClickListener { setFocusable(true) }
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { refreshHistory() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        historyPanel.addView(searchBox)
        val clearAll = Button(this).apply {
            setText("সব হিস্টরি ডিলিট")
            setOnClickListener { confirmClearAll() }
        }
        allButtons.add(clearAll)
        historyPanel.addView(clearAll)
        historyList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        historyPanel.addView(ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(200)
            )
            addView(historyList)
        })
        rootView.addView(historyPanel)

        expressionView = TextView(this).apply {
            textSize = 17f
            gravity = Gravity.END
            setPadding(dp(8), dp(6), dp(8), 0)
        }
        rootView.addView(expressionView)

        display = TextView(this).apply {
            setText("0")
            textSize = 42f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(70)
            )
            setOnClickListener {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("result", current))
                Toast.makeText(this@FloatingService, "কপি হইছে: $current", Toast.LENGTH_SHORT).show()
            }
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
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (label in row) {
                val btn = Button(this).apply {
                    setText(label)
                    textSize = 21f
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    }
                    setOnClickListener { onButton(label) }
                }
                allButtons.add(btn)
                rowLayout.addView(btn)
            }
            rowLayouts.add(rowLayout)
            rootView.addView(rowLayout)
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        windowManager.addView(rootView, params)
        applyRowHeights()
        applyTheme()

        bubbleView = Button(this).apply {
            setText("🧮")
            textSize = 22f
            visibility = View.GONE
        }
        bubbleParams = WindowManager.LayoutParams(
            dp(60), dp(60),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(20)
            y = dp(200)
        }
        windowManager.addView(bubbleView, bubbleParams)
        makeDraggable(title, params, rootView) { }
        makeDraggable(bubbleView, bubbleParams, bubbleView) {
            bubbleView.visibility = View.GONE
            rootView.visibility = View.VISIBLE
        }
    }

    private fun makeDraggable(view: View, p: WindowManager.LayoutParams, target: View, onTap: () -> Unit) {
        var startX = 0; var startY = 0; var touchX = 0f; var touchY = 0f; var moved = false
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = p.x; startY = p.y; touchX = event.rawX; touchY = event.rawY; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) moved = true
                    if (!isFull || target == bubbleView) {
                        p.x = startX + dx; p.y = startY + dy
                        windowManager.updateViewLayout(target, p)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> { if (!moved) onTap(); true }
                else -> false
            }
        }
    }

    private fun applyRowHeights() {
        for (row in rowLayouts) {
            row.layoutParams = if (isFull) {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp((58 * widthDp / 320f).toInt()))
            }
        }
        rootView.requestLayout()
    }

    private fun setFullScreen() {
        isFull = true
        params.width = WindowManager.LayoutParams.MATCH_PARENT
        params.height = WindowManager.LayoutParams.MATCH_PARENT
        params.x = 0; params.y = 0
        display.textSize = 42f
        applyRowHeights()
        applyTheme()
        windowManager.updateViewLayout(rootView, params)
    }

    private fun resize(change: Int) {
        if (isFull) {
            isFull = false
            if (change > 0) widthDp = (widthDp + change).coerceIn(240, 430)
        } else {
            widthDp = (widthDp + change).coerceIn(240, 430)
        }
        getSharedPreferences("settings", MODE_PRIVATE).edit().putInt("width", widthDp).apply()
        params.width = dp(widthDp)
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        if (params.x == 0) params.x = dp(20)
        if (params.y == 0) params.y = dp(100)
        display.textSize = 42f * widthDp / 320f
        applyRowHeights()
        applyTheme()
        windowManager.updateViewLayout(rootView, params)
    }

    private fun minimize() {
        rootView.visibility = View.GONE
        bubbleView.visibility = View.VISIBLE
    }

    private fun toggleDark() {
        darkMode = !darkMode
        getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("dark", darkMode).apply()
        applyTheme()
    }

    private fun applyTheme() {
        val bg = if (darkMode) Color.parseColor("#1E1E1E") else Color.WHITE
        val fg = if (darkMode) Color.WHITE else Color.BLACK
        val btnBg = if (darkMode) Color.parseColor("#333333") else Color.parseColor("#EEEEEE")
        rootView.background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = if (isFull) 0f else dp(20).toFloat()
        }
        display.setTextColor(fg)
        expressionView.setTextColor(if (darkMode) Color.LTGRAY else Color.GRAY)
        searchBox.setTextColor(fg)
        searchBox.setHintTextColor(Color.GRAY)
        for (b in allButtons) {
            b.setTextColor(fg)
            b.setBackgroundColor(btnBg)
        }
        refreshHistory()
    }

    private fun setFocusable(focusable: Boolean) {
        params.flags = if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        windowManager.updateViewLayout(rootView, params)
        if (focusable) searchBox.requestFocus()
    }

    private fun toggleHistory() {
        if (historyPanel.visibility == View.VISIBLE) {
            historyPanel.visibility = View.GONE
            setFocusable(false)
        } else {
            refreshHistory()
            historyPanel.visibility = View.VISIBLE
        }
    }

    private fun loadHistory(): MutableList<String> {
        val raw = getSharedPreferences("history", MODE_PRIVATE).getString("items", "") ?: ""
        val limit = System.currentTimeMillis() - 365L * 24 * 60 * 60 * 1000
        val items = raw.split("\n").filter { it.isNotBlank() }.filter {
            (it.substringBefore("\t").toLongOrNull() ?: 0L) >= limit
        }.toMutableList()
        saveHistory(items)
        return items
    }

    private fun saveHistory(items: List<String>) {
        getSharedPreferences("history", MODE_PRIVATE).edit()
            .putString("items", items.joinToString("\n")).apply()
    }

    private fun addHistory(entry: String) {
        val items = loadHistory()
        items.add(0, "${System.currentTimeMillis()}\t$entry")
        saveHistory(items)
    }

    private fun showDialog(title: String, message: String, action: () -> Unit) {
        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("ডিলিট") { _, _ -> action() }
            .setNegativeButton("না", null)
            .create()
        dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        dialog.show()
    }

    private fun confirmClearAll() {
        showDialog("সব হিস্টরি", "সব হিসাব ডিলিট করবা?") {
            saveHistory(emptyList())
            refreshHistory()
            Toast.makeText(this, "সব ডিলিট হইছে", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshHistory() {
        if (!::historyList.isInitialized) return
        historyList.removeAllViews()
        val query = if (::searchBox.isInitialized) searchBox.text.toString().trim() else ""
        val items = loadHistory().filter {
            query.isEmpty() || it.substringAfter("\t").contains(query)
        }
        if (items.isEmpty()) {
            historyList.addView(TextView(this).apply {
                setText("কিছু পাওয়া যায় নাই")
                gravity = Gravity.CENTER
                setTextColor(Color.GRAY)
                setPadding(0, 20, 0, 20)
            })
            return
        }
        val dateFormat = SimpleDateFormat("dd/MM/yyyy  hh:mm a", Locale.getDefault())
        for (item in items) {
            val time = item.substringBefore("\t").toLongOrNull() ?: 0L
            val itemText = item.substringAfter("\t")
            historyList.addView(TextView(this).apply {
                setText("$itemText\n${dateFormat.format(Date(time))}")
                textSize = 16f
                setTextColor(if (darkMode) Color.WHITE else Color.BLACK)
                setPadding(16, 12, 16, 12)
                setOnClickListener {
                    expression = itemText
                    current = itemText.substringAfterLast("=").trim()
                    operator = ""
                    startNew = true
                    display.setText(current)
                    expressionView.setText(expression)
                    toggleHistory()
                }
                setOnLongClickListener {
                    showDialog(itemText, "এই হিসাবটা ডিলিট করবা?") {
                        val updated = loadHistory()
                        updated.remove(item)
                        saveHistory(updated)
                        refreshHistory()
                        Toast.makeText(this@FloatingService, "ডিলিট হইছে", Toast.LENGTH_SHORT).show()
                    }
                    true
                }
            })
        }
    }

    private fun onButton(label: String) {
        when (label) {
            "C" -> { current = "0"; previous = 0.0; operator = ""; expression = ""; startNew = true }
            "⌫" -> current = if (current.length > 1) current.dropLast(1) else "0"
            "+/-" -> current = if (current.startsWith("-")) current.drop(1) else "-$current"
            "%" -> {
                val v = current.toDoubleOrNull() ?: 0.0
                val result = if (operator.isNotEmpty() && previous != 0.0) previous * v / 100 else v / 100
                expression = if (operator.isNotEmpty()) "$expression $current%" else "$current%"
                current = format(result)
                startNew = false
            }
            "+", "-", "×", "÷" -> {
                previous = current.toDoubleOrNull() ?: 0.0
                operator = label
                expression = "$current $label"
                startNew = true
            }
            "=" -> {
                if (operator.isNotEmpty()) {
                    val v = current.toDoubleOrNull() ?: 0.0
                    val result = when (operator) {
                        "+" -> previous + v
                        "-" -> previous - v
                        "×" -> previous * v
                        "÷" -> if (v == 0.0) 0.0 else previous / v
                        else -> v
                    }
                    val fullText = "$expression $current = ${format(result)}"
                    expression = fullText
                    addHistory(fullText)
                    current = format(result)
                    operator = ""
                    startNew = true
                }
            }
            "." -> {
                if (startNew) { current = "0."; startNew = false }
                else if (!current.contains(".")) current += "."
            }
            else -> {
                if (startNew || current == "0") { current = label; startNew = false }
                else current += label
            }
        }
        display.setText(current)
        expressionView.setText(expression)
    }

    private fun format(v: Double): String {
        return if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::rootView.isInitialized) windowManager.removeView(rootView)
        if (::bubbleView.isInitialized) windowManager.removeView(bubbleView)
    }
}
