package com.babelhunter.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.view.PixelCopy
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import android.text.InputType
import com.google.mlkit.vision.common.InputImage
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.android.gms.tasks.Tasks
import org.json.JSONArray
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val defaultStartUrl = "https://galleryofbabel.com/tour"
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var status: TextView
    private lateinit var searchTerm: EditText
    private lateinit var scanButton: Button
    private lateinit var results: LinearLayout
    private lateinit var resultScroller: HorizontalScrollView
    private lateinit var scanPreview: ImageView
    private lateinit var scanFrameLabel: TextView
    private var scanFrameCount = 0
    private var analysisBusy = false
    private var pendingScanUrl: String? = null
    private var lastObservedImageUrl = ""
    private var lastFrameFingerprint = ""
    private var candidateFrameFingerprint = ""
    private var candidateFrameCount = 0
    private var scanningActive = false
    private val labeler by lazy { ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS) }
    private val objectDetector by lazy {
        ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build()
        )
    }
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var imageEmbedder: ImageEmbedder? = null
    @Volatile private var semanticMatchingEnabled = true
    @Volatile private var similarityThreshold = 0.78f
    @Volatile private var semanticModelState = "Model henüz yüklenmedi"
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var scrolling = false
    private var speed = 5
    private var scanIntervalMs = 700
    @Volatile private var objectDetectionEnabled = true
    @Volatile private var autoSaveEnabled = true
    private var scanId = 0
    private val scanningUrls = mutableSetOf<String>()
    private val prefs by lazy { getSharedPreferences("babel_hunter", MODE_PRIVATE) }
    private var galleryLimit = 100
    private val seenUrls = mutableSetOf<String>()
    private val autoTourTask = object : Runnable {
        override fun run() {
            if (!scrolling || analysisBusy) return
            navigateTour("next") {
                handler.postDelayed({
                    if (scrolling && scanningActive && !analysisBusy) captureCurrentFrame()
                }, 700L)
            }
        }
    }
    private data class Match(val bitmap: Bitmap, val labels: String, val url: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 13, 25)
        window.navigationBarColor = Color.rgb(8, 13, 25)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(8))
            setBackgroundColor(Color.rgb(8, 13, 25))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(2, dp(5), 2, dp(12)) }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(TextView(this).apply { text = "BABEL HUNTER"; textSize = 21f; letterSpacing = .08f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
        brand.addView(TextView(this).apply { text = "WEB KEŞİF  •  BABEL SCOUT AI"; textSize = 9f; letterSpacing = .08f; setTextColor(Color.rgb(132, 154, 185)) })
        header.addView(brand)
        header.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(TextView(this).apply { text = "● HAZIR"; textSize = 10f; setTextColor(Color.rgb(74, 222, 128)); setPadding(dp(9), dp(6), dp(9), dp(6)); background = bg(Color.rgb(20, 48, 43), 20) })
        root.addView(header)
        val utilityRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        utilityRow.addView(button("GALERİ", false) { showGallery() }, LinearLayout.LayoutParams(0, dp(34), 1f).apply { rightMargin = dp(5) })
        utilityRow.addView(button("AYARLAR", false) { showSettings() }, LinearLayout.LayoutParams(0, dp(34), 1f).apply { leftMargin = dp(5) })
        root.addView(utilityRow)

        val addressBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = bg(Color.rgb(23, 34, 54), 14); setPadding(dp(8), dp(3), dp(4), dp(3)) }
        address = EditText(this).apply {
            hint = "Web adresini yapıştır"
            textSize = 13f
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(130, 147, 172))
            setPadding(dp(8), 0, dp(8), 0)
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            background = null
        }
        addressBar.addView(address, LinearLayout.LayoutParams(0, dp(44), 1f))
        addressBar.addView(button("AÇ", true) { loadAddress() }, LinearLayout.LayoutParams(dp(66), dp(40)))
        root.addView(addressBar)

        status = TextView(this).apply { text = "Bir web sitesi aç; sonra görselleri tara."; textSize = 11f; setTextColor(Color.rgb(151, 169, 195)); setPadding(dp(3), dp(7), dp(3), dp(7)) }
        root.addView(status)

        web = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) address.setText(url)
                    status.text = "Gallery of Babel yüklendi • Görsel alanı hazırlanıyor"
                    lastObservedImageUrl = ""
                    view?.evaluateJavascript("(function(){document.documentElement.style.background='#05080f';document.body.style.background='#05080f';var ns=[...document.querySelectorAll('img,canvas,video')];var a=ns.map(e=>({e:e,r:e.getBoundingClientRect()})).filter(o=>o.r.width>120&&o.r.height>100&&o.r.bottom>0&&o.r.top<innerHeight).sort((x,y)=>(y.r.width*y.r.height)-(x.r.width*x.r.height));if(!a.length)return 'NO_MEDIA';var t=a[0].e;document.querySelectorAll('body *').forEach(e=>{e.style.visibility='hidden';e.style.boxShadow='none'});var p=t;while(p&&p!==document.body){p.style.visibility='visible';p.style.background='transparent';p=p.parentElement}t.style.visibility='visible';t.style.position='fixed';t.style.left='0';t.style.top='0';t.style.width='100vw';t.style.height='100vh';t.style.maxWidth='100vw';t.style.maxHeight='100vh';t.style.objectFit='contain';t.style.zIndex='2147483647';return t.tagName;})()", null)
                    scanningActive = false
                    handler.removeCallbacks(autoTourTask)
                }
            }
            webChromeClient = WebChromeClient()
        }
        root.addView(web, LinearLayout.LayoutParams(-1, dp(300)))

        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = bg(Color.rgb(17, 27, 45), 17); setPadding(dp(11), dp(9), dp(11), dp(8)) }
        panel.addView(TextView(this).apply { text = "GÖRSEL AVCISI"; textSize = 11f; letterSpacing = .1f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.rgb(192, 209, 232)) })
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(7), 0, dp(7)) }
        searchTerm = EditText(this).apply {
            hint = "Ne arıyorsun? Örn: cat, building"
            textSize = 12f
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(130, 147, 172))
            setPadding(dp(10), 0, dp(8), 0)
            background = bg(Color.rgb(29, 43, 65), 11)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        searchRow.addView(searchTerm, LinearLayout.LayoutParams(0, dp(42), 1f))
        scanButton = button("TARA", true) { scanImages() }
        searchRow.addView(scanButton, LinearLayout.LayoutParams(dp(78), dp(42)).apply { leftMargin = dp(7) })
        searchRow.visibility = View.GONE // Babel Scout kendi başına tarar; kullanıcı arama terimi girmez.
        panel.addView(searchRow)

        val autoControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        autoControls.addView(button("▶ KENDİ OTOMATİĞİMİZİ BAŞLAT", true) { startScroll() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        autoControls.addView(button("Ⅱ DURDUR", false) { stopScroll() }, LinearLayout.LayoutParams(dp(92), dp(42)).apply { leftMargin = dp(4) })
        panel.addView(autoControls)
        val manualControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        manualControls.addView(button("← ÖNCEKİ GÖRSEL", false) { manualNavigate("back") }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        manualControls.addView(button("SONRAKİ GÖRSEL →", false) { manualNavigate("next") }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        panel.addView(manualControls)

        val speedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val speedText = TextView(this).apply { text = "OTOMATİK TUR HIZI  " + speed; textSize = 9f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.rgb(150, 170, 198)) }
        speedRow.addView(speedText)
        val seek = SeekBar(this).apply {
            max = 9
            progress = (prefs.getInt("tour_speed", 5) - 1).coerceIn(0, 9)
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(65, 132, 242))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    speed = p + 1
                    speedText.text = "OTOMATİK TUR HIZI  " + speed
                    if (user) prefs.edit().putInt("tour_speed", speed).apply()
                    if (scrolling) web.evaluateJavascript("window.__bhSetSpeed && window.__bhSetSpeed($speed)", null)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        speedRow.addView(seek, LinearLayout.LayoutParams(0, dp(27), 1f).apply { leftMargin = dp(12) })
        panel.addView(speedRow)
        val scanSpeedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val scanSpeedText = TextView(this).apply { text = "AI TARAMA  " + String.format(Locale.US, "%.1f sn", scanIntervalMs / 1000f); textSize = 9f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.rgb(150, 170, 198)) }
        scanSpeedRow.addView(scanSpeedText)
        val scanSeek = SeekBar(this).apply {
            max = 9
            progress = ((scanIntervalMs - 250) / 500).coerceIn(0, 9)
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(43, 170, 160))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    scanIntervalMs = 250 + p * 500
                    scanSpeedText.text = "AI TARAMA  " + String.format(Locale.US, "%.1f sn", scanIntervalMs / 1000f)
                    if (user) prefs.edit().putInt("scan_interval_ms", scanIntervalMs).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        scanSpeedRow.addView(scanSeek, LinearLayout.LayoutParams(0, dp(27), 1f).apply { leftMargin = dp(12) })
        panel.addView(scanSpeedRow)
        val liveScanRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(7), 0, dp(4)) }
        scanPreview = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; setBackgroundColor(Color.rgb(5, 8, 15)); adjustViewBounds = true }
        liveScanRow.addView(scanPreview, LinearLayout.LayoutParams(-1, dp(210)))
        scanFrameLabel = TextView(this).apply { text = "Babel Scout başlatılınca analiz ettiği kare burada görünecek"; textSize = 10f; setTextColor(Color.rgb(177, 194, 219)); setPadding(dp(9), 0, 0, 0) }
        liveScanRow.addView(scanFrameLabel, LinearLayout.LayoutParams(-1, -2))
        liveScanRow.orientation = LinearLayout.VERTICAL
        panel.addView(TextView(this).apply { text = "BABEL SCOUT • CANLI GÖRÜNTÜ"; textSize = 10f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.rgb(74, 190, 180)); setPadding(0, dp(8), 0, dp(5)) })
        panel.addView(liveScanRow)
        resultScroller = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; visibility = View.GONE }
        results = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        resultScroller.addView(results)
        panel.addView(resultScroller)
        root.addView(panel, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        val pageScroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = true; addView(root, android.widget.FrameLayout.LayoutParams(-1, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT)) }
        setContentView(pageScroll)
        address.setText(defaultStartUrl)
        web.loadUrl(defaultStartUrl)

        address.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_GO) { loadAddress(); true } else false }
        searchTerm.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEARCH) { scanImages(); true } else false }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun bg(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun button(label: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 11f; isAllCaps = false; typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE); background = bg(if (primary) Color.rgb(43, 105, 224) else Color.rgb(34, 49, 72), 11)
        stateListAnimator = null; setPadding(dp(4), 0, dp(4), 0); setOnClickListener { action() }
    }

    private fun loadAddress() {
        var url = address.text.toString().trim()
        if (url.isBlank()) { status.text = "Önce bir web adresi gir."; return }
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url
        stopScroll()
        web.loadUrl(url)
        status.text = "Sayfa yükleniyor…"
    }

    private fun startScroll() {
        if (web.url == null) { status.text = "Önce tur sayfasını aç."; return }
        if (scrolling) return
        scrolling = true
        galleryLimit = prefs.getInt("gallery_limit", 100)
        scanIntervalMs = prefs.getInt("scan_interval_ms", 700)
        handler.removeCallbacks(autoTourTask)
        speed = prefs.getInt("tour_speed", 5)
        objectDetectionEnabled = prefs.getBoolean("object_detection_enabled", true)
        semanticMatchingEnabled = prefs.getBoolean("semantic_matching_enabled", true)
        similarityThreshold = prefs.getFloat("similarity_threshold", 0.78f)
        autoSaveEnabled = prefs.getBoolean("auto_save_enabled", false)
        scanningActive = true
        status.text = "Babel Scout etkin • Görünen ekran karesi yakalanıyor"
        captureCurrentFrame()
    }

    private fun manualNavigate(direction: String) {
        scrolling = false
        handler.removeCallbacks(autoTourTask)
        scanningActive = true
        if (analysisBusy) {
            status.text = "Mevcut kare analizi bitiyor; tekrar dokun."
            return
        }
        navigateTour(direction) {
            handler.postDelayed({ if (scanningActive && !analysisBusy) captureCurrentFrame() }, 900L)
        }
    }

    private fun captureCurrentFrame() {
        if (!scanningActive || analysisBusy || !::web.isInitialized) return
        if (web.width < 2 || web.height < 2) {
            status.text = "WebView henüz görüntü üretmedi; bekleniyor."
            if (scrolling) handler.postDelayed(autoTourTask, 1000L)
            return
        }
        val capturedUrl = web.url ?: "webview-capture"
        val w = web.width
        val h = web.height
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        analysisBusy = true
        val deliver: (Bitmap) -> Unit = { frame ->
            if (!scanningActive) {
                analysisBusy = false
                if (!frame.isRecycled) frame.recycle()
            } else {
                val previewWidth = 640
                val previewHeight = (previewWidth.toFloat() * frame.height / frame.width).toInt().coerceAtLeast(1)
                scanPreview.setImageBitmap(Bitmap.createScaledBitmap(frame, previewWidth, previewHeight, true))
                scanFrameLabel.text = "Ekrandaki WebView karesi yakalandı • analiz ediliyor"
                worker.execute { analyzeCapturedFrame(frame, capturedUrl) }
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val location = IntArray(2)
                web.getLocationInWindow(location)
                val rect = Rect(location[0], location[1], location[0] + w, location[1] + h)
                PixelCopy.request(window, rect, bitmap, { result ->
                    if (result == PixelCopy.SUCCESS) deliver(bitmap)
                    else {
                        bitmap.recycle()
                        analysisBusy = false
                        status.text = "Ekran yakalama başarısız (PixelCopy $result); geçiş durduruldu."
                        scanFrameLabel.text = "Gerçek ekran karesi alınamadı; otomatik tur bekletildi."
                    }
                }, handler)
            } else {
                web.draw(Canvas(bitmap))
                deliver(bitmap)
            }
        } catch (e: Exception) {
            if (!bitmap.isRecycled) bitmap.recycle()
            analysisBusy = false
            status.text = "Ekran yakalama hatası: " + (e.message ?: e.javaClass.simpleName)
            scanFrameLabel.text = "Kare alınamadı; otomatik tur bekletildi."
        }
    }

    private fun navigateTour(direction: String, afterNavigation: (() -> Unit)? = null) {
        val back = direction == "back"
        val script = """(function(){
            var back=$back;
            var visible=[...document.querySelectorAll('button,[role="button"],a,[tabindex]')].filter(e=>{
                var r=e.getBoundingClientRect(),s=getComputedStyle(e);
                return r.width>12&&r.height>12&&r.bottom>0&&r.top<innerHeight&&s.display!=='none';
            });
            var rx=back?/previous|prev|back|left|geri|önceki/i:/next|forward|right|ileri|sonraki/i;
            var labelled=visible.find(e=>rx.test([e.getAttribute('aria-label')||'',e.getAttribute('title')||'',e.getAttribute('data-testid')||'',e.innerText||'',e.className||''].join(' ')));
            if(labelled){labelled.click();return 'labelled-control';}
            var lower=visible.map(e=>({e:e,r:e.getBoundingClientRect()})).filter(o=>o.r.top>innerHeight*.55&&o.r.width<innerWidth*.4&&o.r.height<innerHeight*.35);
            if(!lower.length)return 'NOT_FOUND';
            var maxTop=Math.max(...lower.map(o=>o.r.top));
            var row=lower.filter(o=>Math.abs(o.r.top-maxTop)<Math.max(28,innerHeight*.07)).sort((x,y)=>x.r.left-y.r.left);
            if(row.length<2)return 'NOT_FOUND';
            var target=back?row[0]:row[row.length-1];
            target.e.click();
            return 'bottom-manual-arrow';
        })()"""
        web.evaluateJavascript(script) { result ->
            val outcome = result?.trim('"') ?: "NOT_FOUND"
            if (outcome.contains("NOT_FOUND")) {
                status.text = "Site üzerindeki gerçek önceki/sonraki kontrol bulunamadı; kare değiştirilmedi."
            } else {
                status.text = "Görsel değişti • aynı WebView karesi analiz için hazırlanıyor"
                afterNavigation?.invoke()
            }
        }
    }

    private fun stopScroll() {
        scrolling = false
        handler.removeCallbacks(autoTourTask)
        scanningActive = false
        if (::web.isInitialized) web.evaluateJavascript("if(window.__bhTimer){clearInterval(window.__bhTimer);window.__bhTimer=null;}", null)
        if (::status.isInitialized && ::web.isInitialized && web.url != null) status.text = "Otomatik geçiş durduruldu"
    }

    private fun scanImages() {
        if (web.url == null) { status.text = "Önce bir web sitesi aç."; return }
        scanId++
        val id = scanId
        scanButton.isEnabled = false
        scanButton.text = "TARANIYOR"
        results.removeAllViews()
        resultScroller.visibility = View.GONE
        status.text = "Sayfadaki görseller taranıyor…"
        val js = "(function(){var a=[...document.images].map(i=>i.currentSrc||i.src||i.getAttribute('data-src')||i.getAttribute('data-lazy-src')||((i.getAttribute('srcset')||'').split(',')[0]||'').trim().split(' ')[0]).filter(Boolean);return JSON.stringify([...new Set(a)].filter(u=>/^https?:/i.test(u)).slice(0,120));})()"
        web.evaluateJavascript(js) { raw ->
            if (id != scanId) return@evaluateJavascript
            try {
                val text = JSONTokener(raw).nextValue() as? String ?: "[]"
                val arr = JSONArray(text)
                val urls = (0 until arr.length()).map { arr.getString(it) }.distinct()
                if (urls.isEmpty()) { finishEmpty(id); return@evaluateJavascript }
                status.text = urls.size.toString() + " görsel bulundu; cihazda analiz ediliyor…"
                val requestedTerm = searchTerm.text.toString().trim().lowercase(Locale.ROOT)
                worker.execute {
                    val matches = mutableListOf<Match>()
                    var done = 0
                    for (imageUrl in urls) {
                        if (id != scanId) break
                        try {
                            val bitmap = fetchBitmap(imageUrl) ?: continue
                            val labels = Tasks.await(labeler.process(InputImage.fromBitmap(bitmap, 0)), 450, TimeUnit.MILLISECONDS)
                            val labelText = labels.sortedByDescending { it.confidence }.take(5).joinToString(", ") { it.text }
                            val term = requestedTerm
                            val normalizedLabels = labelText.lowercase(Locale.ROOT)
                            val synonyms = mapOf(
                                "kedi" to listOf("cat","kitten","feline"), "cat" to listOf("cat","kitten","feline"),
                                "köpek" to listOf("dog","puppy","canine"), "dog" to listOf("dog","puppy","canine"),
                                "araba" to listOf("car","vehicle","automobile"), "car" to listOf("car","vehicle","automobile"),
                                "insan" to listOf("person","people","human"), "people" to listOf("person","people","human"),
                                "bina" to listOf("building","architecture","house"), "building" to listOf("building","architecture","house"),
                                "kuş" to listOf("bird"), "bird" to listOf("bird"),
                                "çiçek" to listOf("flower","plant"), "flower" to listOf("flower","plant"),
                                "deniz" to listOf("ocean","sea","water"), "sea" to listOf("ocean","sea","water")
                            )
                            val terms = term.split(Regex("\\s+")).filter { it.length > 1 }
                            val match = terms.isEmpty() || terms.any { word ->
                                (synonyms[word] ?: listOf(word)).any { normalizedLabels.contains(it) }
                            }
                            if (match) matches.add(Match(bitmap, labelText.ifBlank { "Tanımlanamadı" }, imageUrl)) else bitmap.recycle()
                            done++
                            runOnUiThread { if (id == scanId) status.text = "Analiz " + done + " / " + urls.size }
                        } catch (_: Exception) { }
                    }
                    runOnUiThread { showMatches(id, matches, done) }
                }
            } catch (_: Exception) { finishEmpty(id) }
        }
    }

    // 32x32 gri örnekten 8x8 düşük frekans DCT imzası üretir.
    private fun perceptualHash(source: Bitmap): String {
        val sample = Bitmap.createScaledBitmap(source, 32, 32, true)
        val pixels = IntArray(32 * 32)
        sample.getPixels(pixels, 0, 32, 0, 0, 32, 32)
        sample.recycle()
        val gray = Array(32) { y -> DoubleArray(32) { x ->
            val c = pixels[y * 32 + x]
            0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)
        } }
        val coeff = DoubleArray(64)
        var k = 0
        for (v in 0 until 8) for (u in 0 until 8) {
            var sum = 0.0
            for (y in 0 until 32) for (x in 0 until 32) {
                sum += gray[y][x] * kotlin.math.cos((2 * x + 1) * u * Math.PI / 64.0) *
                    kotlin.math.cos((2 * y + 1) * v * Math.PI / 64.0)
            }
            coeff[k++] = sum
        }
        val sorted = coeff.drop(1).sorted()
        val median = sorted[sorted.size / 2]
        return buildString(64) { coeff.forEach { append(if (it >= median) '1' else '0') } }
    }

    private fun hashDistance(a: String, b: String): Int {
        if (a.length != 64 || b.length != 64) return 64
        var distance = 0
        for (i in 0 until 64) if (a[i] != b[i]) distance++
        return distance
    }

    private fun labelOverlap(a: String, b: String): Double {
        val left = a.split(",").map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
        val right = b.split(",").map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
        if (left.isEmpty() || right.isEmpty()) return 0.0
        return left.intersect(right).size.toDouble() / left.union(right).size.toDouble()
    }

    private data class SimilarityMatch(val groupId: String, val score: Int)

    private fun inferCategory(labels: String): String {
        val v = labels.lowercase(Locale.ROOT)
        return when {
            listOf("person","people","human","face","crowd","man","woman","child").any { v.contains(it) } -> "İnsan"
            listOf("animal","dog","cat","bird","horse","fish","wildlife","bear","insect","elephant","lion").any { v.contains(it) } -> "Hayvan"
            listOf("building","house","architecture","skyscraper","church","castle","bridge","tower").any { v.contains(it) } -> "Mimari"
            listOf("tree","flower","plant","forest","mountain","beach","lake","ocean","landscape","river","sky").any { v.contains(it) } -> "Doğa"
            listOf("car","vehicle","truck","bicycle","motorcycle","airplane","boat","train").any { v.contains(it) } -> "Araç"
            listOf("food","fruit","vegetable","meal","pizza","bread","dessert","drink").any { v.contains(it) } -> "Yiyecek"
            listOf("painting","art","sculpture","drawing","illustration","craft").any { v.contains(it) } -> "Sanat"
            listOf("computer","phone","technology","screen","keyboard","electronic").any { v.contains(it) } -> "Teknoloji"
            listOf("text","document","book","poster","sign","receipt","letter").any { v.contains(it) } -> "Yazı / Belge"
            listOf("sport","ball","football","basketball","tennis","skateboard").any { v.contains(it) } -> "Spor"
            else -> "Diğer"
        }
    }

    private fun isNearDuplicate(all: JSONArray, hash: String): Boolean {
        for (i in 0 until all.length()) {
            val item = all.optJSONObject(i) ?: continue
            val oldHash = item.optString("phash")
            if (oldHash.length == 64 && hashDistance(hash, oldHash) <= 3) return true
        }
        return false
    }

    private fun findSimilarCollection(all: JSONArray, hash: String, labels: String): SimilarityMatch? {
        var best: SimilarityMatch? = null
        for (i in 0 until all.length()) {
            val old = all.optJSONObject(i) ?: continue
            val oldHash = old.optString("phash")
            if (oldHash.length != 64) continue
            val distance = hashDistance(hash, oldHash)
            val overlap = labelOverlap(labels, old.optString("labels"))
            if (distance <= 10 || (distance <= 16 && overlap >= 0.20)) {
                val score = (100 - distance * 5 + (overlap * 20).toInt()).coerceIn(0, 100)
                if (best == null || score > best.score) {
                    best = SimilarityMatch(old.optString("groupId").ifBlank { "koleksiyon_" + old.optLong("savedAt") }, score)
                }
            }
        }
        return best
    }

    private fun frameFingerprint(bitmap: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        val px = IntArray(24 * 24)
        small.getPixels(px, 0, 24, 0, 0, 24, 24)
        small.recycle()
        val gray = DoubleArray(px.size) { n ->
            val v = px[n]
            0.299 * Color.red(v) + 0.587 * Color.green(v) + 0.114 * Color.blue(v)
        }
        val avg = gray.average()
        return buildString(gray.size) { gray.forEach { append(if (it >= avg) '1' else '0') } }
    }


    // MobileNetV3 embedding: learned visual features rather than labels or pixel hashes.
    private fun getSemanticEmbedding(bitmap: Bitmap): FloatArray? {
        if (!semanticMatchingEnabled) return null
        val model = imageEmbedder ?: synchronized(this) {
            imageEmbedder ?: ImageEmbedder.createFromOptions(
                this,
                ImageEmbedder.ImageEmbedderOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("mobilenet_v3_small.tflite").build())
                    .setRunningMode(RunningMode.IMAGE)
                    .setL2Normalize(true)
                    .build()
            ).also { imageEmbedder = it }
        }
        return model.embed(BitmapImageBuilder(bitmap).build()).embeddingResult().embeddings().first().floatEmbedding()
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || a.size != b.size) return -1f
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        return if (na <= 0.0 || nb <= 0.0) -1f else (dot / (kotlin.math.sqrt(na) * kotlin.math.sqrt(nb))).toFloat()
    }

    private fun findSemanticCollection(all: JSONArray, embedding: FloatArray): SimilarityMatch? {
        var best: SimilarityMatch? = null
        for (i in 0 until all.length()) {
            val old = all.optJSONObject(i) ?: continue
            val vectorJson = old.optJSONArray("embedding") ?: continue
            if (vectorJson.length() != embedding.size) continue
            val vector = FloatArray(vectorJson.length()) { n -> vectorJson.optDouble(n).toFloat() }
            val score = cosineSimilarity(embedding, vector)
            if (score >= similarityThreshold && (best == null || score > best.score / 100f)) {
                best = SimilarityMatch(old.optString("groupId"), (score * 100).toInt())
            }
        }
        return best
    }

    private fun analyzeCapturedFrame(frame: Bitmap, capturedUrl: String) {
        val frameNo = ++scanFrameCount
        runOnUiThread {
            if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Görsel analiz ediliyor…"
            if (::scanPreview.isInitialized) {
                val preview = Bitmap.createScaledBitmap(frame, 480, (480f * frame.height / frame.width).toInt().coerceAtLeast(1), true)
                scanPreview.setImageBitmap(preview)
            }
        }
        try {
            var semanticFailure: String? = null
            val semanticEmbedding = if (semanticMatchingEnabled) {
                try {
                    getSemanticEmbedding(frame).also {
                        semanticModelState = if (it != null) "MobileNetV3 etkin • " + it.size + " özellik" else "Embedding üretilemedi"
                    }
                } catch (modelError: Exception) {
                    semanticFailure = (modelError.cause ?: modelError).message ?: modelError.javaClass.simpleName
                    semanticModelState = "Model hatası: " + semanticFailure!!.take(90)
                    null
                }
            } else {
                semanticModelState = "Derin benzerlik kapalı"
                null
            }
            val input = InputImage.fromBitmap(frame, 0)
            val fullLabels = try {
                Tasks.await(labeler.process(input), 12, TimeUnit.SECONDS)
            } catch (labelError: Exception) {
                runOnUiThread {
                    if (::scanFrameLabel.isInitialized) scanFrameLabel.text =
                        "Kare $frameNo • Genel etiket modeli yanıt vermedi; nesne tespiti deneniyor."
                }
                emptyList<com.google.mlkit.vision.label.ImageLabel>()
            }
            val detectedObjects = if (objectDetectionEnabled) try {
                Tasks.await(objectDetector.process(input), 3, TimeUnit.SECONDS)
            } catch (_: Exception) { emptyList<com.google.mlkit.vision.objects.DetectedObject>() }
            else emptyList()
            val collected = linkedSetOf<String>()
            fullLabels.filter { it.confidence >= 0.58f }.sortedByDescending { it.confidence }.take(10).forEach { collected.add(it.text) }
            detectedObjects.take(6).forEach { obj ->
                obj.labels.filter { it.confidence >= 0.58f }.forEach { collected.add(it.text) }
                val box = obj.boundingBox
                val left = box.left.coerceIn(0, frame.width - 1)
                val top = box.top.coerceIn(0, frame.height - 1)
                val right = box.right.coerceIn(left + 1, frame.width)
                val bottom = box.bottom.coerceIn(top + 1, frame.height)
                if (right - left >= 24 && bottom - top >= 24) {
                    val crop = Bitmap.createBitmap(frame, left, top, right - left, bottom - top)
                    try {
                        val cropLabels = try {
                            Tasks.await(labeler.process(InputImage.fromBitmap(crop, 0)), 5, TimeUnit.SECONDS)
                        } catch (_: Exception) { emptyList<com.google.mlkit.vision.label.ImageLabel>() }
                        cropLabels.filter { it.confidence >= 0.58f }.sortedByDescending { it.confidence }.take(4).forEach { collected.add(it.text) }
                    } finally { crop.recycle() }
                }
            }
            if (collected.isEmpty()) {
                runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Anlamlı etiket bulunamadı; bu kare kaydedilmedi." }
                return
            }
            val labelText = collected.take(12).joinToString(", ")
            val category = inferCategory(labelText)
            val strongLabelCount = fullLabels.count { it.confidence >= 0.68f }
            val strongObjectCount = detectedObjects.count { obj -> obj.labels.any { it.confidence >= 0.68f } }
            val meaningfulFinding = category != "Diğer" && (strongLabelCount >= 1 || strongObjectCount >= 1)
            if (!meaningfulFinding) {
                runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Güvenilir/ayırt edici bulgu yok; kaydedilmedi." }
                return
            }
            if (!autoSaveEnabled) {
                runOnUiThread {
                    status.text = "Babel Scout analiz etti: " + inferCategory(labelText) + " • " + labelText
                    if (::scanFrameLabel.isInitialized) scanFrameLabel.text =
                        "Kare $frameNo • Analiz tamamlandı; kayıt kapalı. " +
                        (if (semanticEmbedding != null) "MobileNetV3 " + semanticEmbedding.size + " özellik çıkardı."
                         else "Derin model kullanılamadı: " + (semanticFailure ?: semanticModelState))
                }
                return
            }
            val visualHash = perceptualHash(frame)
            val all = JSONArray(prefs.getString("gallery_items", "[]"))
            if (all.length() >= galleryLimit) {
                runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Galeri kapasitesi dolu; kaydedilmedi." }
                return
            }
            if (isNearDuplicate(all, visualHash)) {
                runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Neredeyse aynı görsel; tekrar kaydedilmedi." }
                return
            }
            val semanticMatch = semanticEmbedding?.let { findSemanticCollection(all, it) }
            val similar = semanticMatch ?: findSimilarCollection(all, visualHash, labelText)
            val groupId = similar?.groupId ?: ("koleksiyon_" + System.currentTimeMillis())
            val file = File(filesDir, "babel_" + System.currentTimeMillis() + ".jpg")
            FileOutputStream(file).use { frame.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            all.put(JSONObject().apply {
                put("file", file.name); put("url", capturedUrl); put("labels", labelText)
                put("category", category); put("savedAt", System.currentTimeMillis())
                put("phash", visualHash); put("groupId", groupId); put("similarity", similar?.score ?: 0)
                put("similarityMethod", if (semanticMatch != null) "MobileNetV3 cosine" else if (semanticEmbedding != null) "MobileNetV3 yeni koleksiyon" else "pHash/etiket fallback")
                if (semanticEmbedding != null) put("embedding", JSONArray().apply { semanticEmbedding.forEach { put(it.toDouble()) } })
            })
            prefs.edit().putString("gallery_items", all.toString()).apply()
            runOnUiThread {
                status.text = "Babel Scout: $category • $labelText"
                if (::scanFrameLabel.isInitialized) scanFrameLabel.text =
                    "Kare $frameNo • $labelText • Kaydedildi. " +
                    (if (semanticEmbedding != null) "MobileNetV3 aktif." else "Derin model kullanılamadı; " + (semanticFailure ?: "pHash yedeği"))
            }
        } catch (e: Exception) {
            val rootError = e.cause ?: e
            runOnUiThread {
                if (::scanFrameLabel.isInitialized) scanFrameLabel.text =
                    "Kare $frameNo • Analiz hatası: " + rootError.javaClass.simpleName +
                    (rootError.message?.let { " — " + it.take(120) } ?: "")
            }
        } finally {
            if (!frame.isRecycled) frame.recycle()
            analysisBusy = false
            if (scrolling && scanningActive) {
                val speedDelay = (2200L - speed * 160L).coerceAtLeast(650L)
                handler.postDelayed(autoTourTask, speedDelay + scanIntervalMs.toLong())
            }
        }
    }

    private fun analyzeAndMaybeSave(imageUrl: String) {
        if (analysisBusy || seenUrls.contains(imageUrl) || !scanningUrls.add(imageUrl)) return
        analysisBusy = true
        scanFrameCount++
        val frameNo = scanFrameCount
        runOnUiThread {
            if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Görsel alınıyor ve analiz kuyruğunda…"
        }
        worker.execute {
            var bitmap: Bitmap? = null
            try {
                bitmap = fetchBitmap(imageUrl)
                if (bitmap == null) {
                    seenUrls.add(imageUrl)
                    runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Görsel okunamadı; sonraki kareye geçiliyor." }
                    return@execute
                }
                val preview = Bitmap.createScaledBitmap(bitmap, 240, 180, true)
                runOnUiThread {
                    if (::scanPreview.isInitialized) scanPreview.setImageBitmap(preview)
                    if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Babel Scout görüntüyü inceliyor…"
                }
                val labels = Tasks.await(labeler.process(InputImage.fromBitmap(bitmap, 0)), 8, TimeUnit.SECONDS)
                val strong = labels.filter { it.confidence >= 0.52f }.sortedByDescending { it.confidence }.take(6)
                seenUrls.add(imageUrl)
                if (strong.isEmpty()) {
                    bitmap.recycle()
                    runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Anlamlı bulgu yok; sonraki görsele geçiliyor." }
                    return@execute
                }
                val labelText = strong.joinToString(", ") { it.text }
                val visualHash = perceptualHash(bitmap)
                val category = inferCategory(labelText)
                val all = JSONArray(prefs.getString("gallery_items", "[]"))
                if (isNearDuplicate(all, visualHash)) {
                    seenUrls.add(imageUrl)
                    runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Tekrar görsel; atlandı." }
                    bitmap.recycle()
                    return@execute
                }
                if (all.length() >= galleryLimit) { bitmap.recycle(); runOnUiThread { status.text = "Galeri sınırı doldu; ayarlardan artırabilirsin." }; return@execute }
                val similar = findSimilarCollection(all, visualHash, labelText)
                val groupId = similar?.groupId ?: ("koleksiyon_" + System.currentTimeMillis())
                val file = File(filesDir, "babel_" + System.currentTimeMillis() + ".jpg")
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 86, it) }
                bitmap.recycle()
                all.put(JSONObject().apply {
                    put("file", file.name); put("url", imageUrl); put("labels", labelText)
                    put("category", category); put("savedAt", System.currentTimeMillis())
                    put("phash", visualHash); put("groupId", groupId)
                    put("similarity", similar?.score ?: 0)
                })
                prefs.edit().putString("gallery_items", all.toString()).apply()
                runOnUiThread {
                    status.text = "Bulundu: " + category + " • " + labelText + " • Galeri: " + all.length() + "/" + galleryLimit
                    if (::scanFrameLabel.isInitialized) scanFrameLabel.text =
                        if (similar != null) "Kare $frameNo • Benzer görsel bulundu (%${similar.score}); koleksiyona eklendi."
                        else "Kare $frameNo • Yeni görsel bulundu; yeni koleksiyon oluşturuldu."
                }
            } catch (_: Exception) {
                seenUrls.add(imageUrl)
                runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Analiz tamamlanamadı; sonraki görsele geçiliyor." }
            } finally {
                scanningUrls.remove(imageUrl)
                analysisBusy = false
                val pending = pendingScanUrl
                pendingScanUrl = null
                if (scrolling && !pending.isNullOrBlank() && pending != imageUrl) handler.post { analyzeAndMaybeSave(pending) }
            }
        }
    }

    private fun showSettings() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(4))
        }
        val objectSwitch = Switch(this).apply {
            text = "Nesne tespitini kullan"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("object_detection_enabled", true)
        }
        val saveSwitch = Switch(this).apply {
            text = "Yalnızca seçilen kaliteli görselleri özel galeriye kaydet"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("auto_save_enabled", false)
        }
        content.addView(objectSwitch)
        content.addView(TextView(this).apply {
            text = "Kayıt varsayılan olarak kapalıdır. Açarsan yalnızca güçlü ve anlamlı AI bulguları kaydedilir; sıradan veya geçersiz kareler atlanır."
            textSize = 11f; setTextColor(Color.LTGRAY); setPadding(0, 0, 0, dp(8))
        })
        content.addView(saveSwitch)
        content.addView(TextView(this).apply {
            text = "Özel galeri kapasitesi"
            textSize = 12f; setTextColor(Color.rgb(170, 195, 225)); setPadding(0, dp(14), 0, dp(5))
        })
        val options = arrayOf("25 fotoğraf", "50 fotoğraf", "100 fotoğraf", "250 fotoğraf", "500 fotoğraf", "Sınırsız")
        val values = intArrayOf(25, 50, 100, 250, 500, 100000)
        val selected = values.indexOf(prefs.getInt("gallery_limit", 100)).let { if (it < 0) 2 else it }
        val capacity = Spinner(this)
        capacity.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, options)
        capacity.setSelection(selected)
        content.addView(capacity)
        val semanticSwitch = Switch(this).apply {
            text = "MobileNetV3 derin görsel benzerliği"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("semantic_matching_enabled", true)
        }
        content.addView(semanticSwitch)
        content.addView(TextView(this).apply {
            text = "Model durumu: " + semanticModelState
            textSize = 11f; setTextColor(if (semanticModelState.startsWith("MobileNetV3 etkin")) Color.rgb(74, 222, 128) else Color.rgb(255, 190, 90)); setPadding(0, 0, 0, dp(5))
        })
        content.addView(TextView(this).apply {
            text = "Cihazda çalışan görsel embedding modeli; benzer kareleri öğrenilmiş görsel özellikleriyle eşleştirir."
            textSize = 11f; setTextColor(Color.LTGRAY); setPadding(0, 0, 0, dp(8))
        })
        val thresholdLabel = TextView(this).apply {
            text = "Benzerlik eşiği  " + String.format(Locale.US, "%.2f", prefs.getFloat("similarity_threshold", 0.78f))
            textSize = 12f; setTextColor(Color.rgb(170, 195, 225)); setPadding(0, dp(8), 0, dp(4))
        }
        content.addView(thresholdLabel)
        val thresholdSeek = SeekBar(this).apply {
            max = 40
            progress = ((prefs.getFloat("similarity_threshold", 0.78f) - 0.55f) * 100).toInt().coerceIn(0, 40)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seek: SeekBar?, value: Int, fromUser: Boolean) {
                    thresholdLabel.text = "Benzerlik eşiği  " + String.format(Locale.US, "%.2f", 0.55f + value * 0.01f)
                }
                override fun onStartTrackingTouch(seek: SeekBar?) {}
                override fun onStopTrackingTouch(seek: SeekBar?) {}
            })
        }
        content.addView(thresholdSeek)
        AlertDialog.Builder(this).setTitle("Babel Scout • yapay zekâ ayarları").setView(content)
            .setPositiveButton("Kaydet") { _, _ ->
                objectDetectionEnabled = objectSwitch.isChecked
                autoSaveEnabled = saveSwitch.isChecked
                galleryLimit = values[capacity.selectedItemPosition]
                semanticMatchingEnabled = semanticSwitch.isChecked
                similarityThreshold = 0.55f + thresholdSeek.progress * 0.01f
                prefs.edit()
                    .putBoolean("object_detection_enabled", objectDetectionEnabled)
                    .putBoolean("auto_save_enabled", autoSaveEnabled)
                    .putInt("gallery_limit", galleryLimit)
                    .putBoolean("semantic_matching_enabled", semanticMatchingEnabled)
                    .putFloat("similarity_threshold", similarityThreshold)
                    .apply()
                status.text = "Babel Scout ayarları kaydedildi."
            }.setNegativeButton("İptal", null).show()
    }

    private fun showGallery() {
        fun loadItems() = JSONArray(prefs.getString("gallery_items", "[]"))
        val items = loadItems()
        if (items.length() == 0) {
            AlertDialog.Builder(this).setTitle("Babel Hunter Galerisi").setMessage("Henüz kayıt yok. Otomatik turu başlat; AI bulduğu görselleri buraya ekleyecek.").setPositiveButton("Tamam", null).show()
            return
        }
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val dialog = AlertDialog.Builder(this).setTitle("Babel Hunter Galerisi (" + items.length() + ")").setView(scroll).setNegativeButton("Kapat", null).create()
        fun refresh() {
            list.removeAllViews()
            val current = loadItems()
            dialog.setTitle("Babel Hunter Galerisi (" + current.length() + ")")
            for (i in current.length() - 1 downTo 0) {
                val item = current.getJSONObject(i)
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(7), 0, dp(7)) }
                val image = ImageView(this).apply {
                    val file = File(filesDir, item.optString("file"))
                    if (file.exists()) setImageBitmap(BitmapFactory.decodeFile(file.absolutePath))
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
                row.addView(image, LinearLayout.LayoutParams(dp(104), dp(78)))
                row.addView(TextView(this).apply { text = item.optString("category") + "\n" + item.optString("labels") + "\nKoleksiyon: " + item.optString("groupId", "tekil"); textSize = 12f; setTextColor(Color.WHITE); setPadding(dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
                row.setOnClickListener {
                    val detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(4)) }
                    val full = ImageView(this).apply { setImageBitmap(BitmapFactory.decodeFile(File(filesDir, item.optString("file")).absolutePath)); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER }
                    detail.addView(full, LinearLayout.LayoutParams(-1, dp(240)))
                    detail.addView(TextView(this).apply { text = item.optString("category") + "\n" + item.optString("labels") + "\nKoleksiyon: " + item.optString("groupId", "tekil"); setTextColor(Color.WHITE); textSize = 14f; setPadding(0, dp(8), 0, dp(8)) })
                    AlertDialog.Builder(this).setTitle("Fotoğraf detayı").setView(detail)
                        .setNegativeButton("Sil") { _, _ ->
                            val updated = loadItems()
                            val rebuilt = JSONArray()
                            for (j in 0 until updated.length()) {
                                val candidate = updated.getJSONObject(j)
                                if (candidate.optString("file") != item.optString("file")) rebuilt.put(candidate)
                            }
                            File(filesDir, item.optString("file")).delete()
                            prefs.edit().putString("gallery_items", rebuilt.toString()).apply()
                            refresh()
                        }.setPositiveButton("Kapat", null).show()
                }
                list.addView(row)
                list.addView(View(this).apply { setBackgroundColor(Color.rgb(55, 68, 86)) }, LinearLayout.LayoutParams(-1, dp(1)))
            }
        }
        scroll.addView(list)
        dialog.setOnShowListener { refresh() }
        dialog.show()
    }

    private fun fetchBitmap(imageUrl: String): Bitmap? {
        if (!imageUrl.startsWith("https://") && !imageUrl.startsWith("http://")) return null
        val connection = URL(imageUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 6000
        connection.readTimeout = 8000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
        connection.setRequestProperty("Referer", "https://galleryofbabel.com/")
        try {
            connection.connect()
            if (connection.responseCode !in 200..299 || connection.contentLength > 8 * 1024 * 1024) return null
            val bytes = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > 8 * 1024 * 1024) return null
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } finally { connection.disconnect() }
    }

    private fun showMatches(id: Int, matches: List<Match>, checked: Int) {
        if (id != scanId) return
        scanButton.isEnabled = true
        scanButton.text = "TEKRAR TARA"
        results.removeAllViews()
        if (matches.isEmpty()) {
            resultScroller.visibility = View.GONE
            status.text = if (checked == 0) "Analiz edilebilir görsel bulunamadı." else checked.toString() + " görsel incelendi; eşleşme yok."
            return
        }
        resultScroller.visibility = View.VISIBLE
        matches.forEach { item ->
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = bg(Color.rgb(29, 43, 64), 11); setPadding(dp(6), dp(6), dp(6), dp(6)) }
            card.addView(ImageView(this).apply { setImageBitmap(item.bitmap); scaleType = ImageView.ScaleType.CENTER_CROP }, LinearLayout.LayoutParams(dp(112), dp(76)))
            card.addView(TextView(this).apply { text = item.labels; textSize = 10f; maxLines = 3; setTextColor(Color.WHITE); setPadding(0, dp(5), 0, 0) }, LinearLayout.LayoutParams(dp(112), LinearLayout.LayoutParams.WRAP_CONTENT))
            card.setOnClickListener { web.loadUrl(item.url) }
            results.addView(card, LinearLayout.LayoutParams(dp(124), LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) })
        }
        status.text = checked.toString() + " görsel analiz edildi • " + matches.size + " eşleşme"
    }

    private fun finishEmpty(id: Int) {
        if (id != scanId) return
        scanButton.isEnabled = true
        scanButton.text = "TEKRAR TARA"
        status.text = "Sayfada taranabilir görsel bulunamadı."
    }

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        stopScroll()
        scanningActive = false
        scanId++
        if (::web.isInitialized) web.destroy()
        labeler.close()
        objectDetector.close()
        worker.shutdownNow()
        try { imageEmbedder?.close() } catch (_: Exception) {}
        imageEmbedder = null
        super.onDestroy()
    }
}
