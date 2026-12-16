package com.babelhunter.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import android.text.InputType

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var status: TextView
    private var scrolling = false
    private var speed = 3
    private var tick = 0
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val scrollTask = object : Runnable {
        override fun run() {
            if (!scrolling) return
            web.evaluateJavascript("window.scrollBy(0, $speed);", null)
            handler.postDelayed(this, 80)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 15, 28)
        window.navigationBarColor = Color.rgb(10, 15, 28)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 8)
            setBackgroundColor(Color.rgb(10, 15, 28))
        }
        val title = TextView(this).apply {
            text = "BABEL HUNTER"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(4, 8, 4, 12)
        }
        root.addView(title)
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        address = EditText(this).apply {
            hint = "Gallery of Babel bağlantısını yapıştır"
            textSize = 13f
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setPadding(12, 0, 12, 0)
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setBackgroundColor(Color.rgb(31, 41, 59))
        }
        bar.addView(address, LinearLayout.LayoutParams(0, 48, 1f))
        val go = button("GİT") { loadAddress() }
        bar.addView(go, LinearLayout.LayoutParams(68, 48).apply { leftMargin = 6 })
        root.addView(bar)
        status = TextView(this).apply {
            text = "Bağlantıyı yapıştırıp GİT'e bas."
            textSize = 12f
            setTextColor(Color.rgb(148, 163, 184))
            setPadding(4, 8, 4, 8)
        }
        root.addView(status)
        web = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    status.text = url ?: "Sayfa yüklendi"
                    if (!url.isNullOrBlank()) address.setText(url)
                }
            }
            webChromeClient = WebChromeClient()
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 0) }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(button("▶ Başlat") { startScroll() }, LinearLayout.LayoutParams(0, 48, 1f).apply { rightMargin = 4 })
        row1.addView(button("Ⅱ Durdur") { stopScroll() }, LinearLayout.LayoutParams(0, 48, 1f).apply { leftMargin = 4; rightMargin = 4 })
        row1.addView(button("↶ Geri") { if (web.canGoBack()) web.goBack() else web.evaluateJavascript("window.scrollTo(0,0)", null) }, LinearLayout.LayoutParams(0, 48, 1f).apply { leftMargin = 4 })
        controls.addView(row1)
        val settingsTitle = TextView(this).apply {
            text = "KEŞİF AYARLARI"
            textSize = 12f
            setTextColor(Color.rgb(148, 163, 184))
            setPadding(4, 10, 4, 2)
        }
        controls.addView(settingsTitle)
        val speedLabel = TextView(this).apply { text = "Kaydırma hızı: 3"; textSize = 12f; setTextColor(Color.WHITE) }
        controls.addView(speedLabel)
        val seek = SeekBar(this).apply {
            max = 20
            progress = 3
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    speed = (p + 1)
                    speedLabel.text = "Kaydırma hızı: $speed"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        controls.addView(seek)
        val note = TextView(this).apply {
            text = "Tarayıcı uygulamanın içindedir. Otomatik kaydırma sayfanın görünür alanını ilerletir. AI görsel analizi sonraki sürümde eklenecek."
            textSize = 10f
            setTextColor(Color.rgb(148, 163, 184))
        }
        controls.addView(note)
        root.addView(controls)
        setContentView(root)
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) { loadAddress(); true } else false
        }
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(37, 99, 235)))
        setOnClickListener { action() }
    }

    private fun loadAddress() {
        var url = address.text.toString().trim()
        if (url.isBlank()) { status.text = "Önce bağlantı gir."; return }
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        stopScroll()
        web.loadUrl(url)
        status.text = "Sayfa yükleniyor…"
    }

    private fun startScroll() {
        if (web.url == null) { status.text = "Önce bir bağlantı aç."; return }
        if (!scrolling) {
            scrolling = true
            status.text = "Otomatik kaydırma açık"
            handler.post(scrollTask)
        }
    }

    private fun stopScroll() {
        scrolling = false
        handler.removeCallbacks(scrollTask)
        if (::status.isInitialized) status.text = "Kaydırma durduruldu"
    }

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        stopScroll()
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
