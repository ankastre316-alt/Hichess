package com.babelhunter.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
    private val labeler by lazy { ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS) }
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var scrolling = false
    private var speed = 3
    private var scanIntervalMs = 700
    private var scanId = 0
    private val scanningUrls = mutableSetOf<String>()
    private val prefs by lazy { getSharedPreferences("babel_hunter", MODE_PRIVATE) }
    private var galleryLimit = 100
    private val seenUrls = mutableSetOf<String>()
    private val autoScanTask = object : Runnable { override fun run() { if (scrolling) { web.evaluateJavascript("(function(){var a=[...document.images].filter(i=>i.getClientRects().length&&i.naturalWidth>180&&i.naturalHeight>120).sort((x,y)=>(y.naturalWidth*y.naturalHeight)-(x.naturalWidth*x.naturalHeight));return a.length?(a[0].currentSrc||a[0].src):'';})()") { raw -> val u=try { JSONTokener(raw).nextValue() as? String ?: "" } catch (_:Exception) { "" }; if(u.startsWith("http")) analyzeAndMaybeSave(u) }; handler.postDelayed(this, scanIntervalMs.toLong()) } } }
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
        brand.addView(TextView(this).apply { text = "WEB KEŞİF  •  AI GÖRSEL ANALİZİ"; textSize = 9f; letterSpacing = .08f; setTextColor(Color.rgb(132, 154, 185)) })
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
                    status.text = "Gallery of Babel turu yüklendi • Kontroller aranıyor"
                    if (!scrolling) postDelayed({ startScroll() }, 1800)
                }
            }
            webChromeClient = WebChromeClient()
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))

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
        autoControls.addView(button("▶ OTOMATİK", true) { startScroll() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        autoControls.addView(button("Ⅱ DURDUR", false) { stopScroll() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        panel.addView(autoControls)
        val manualControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        manualControls.addView(button("◀ Önceki", false) { navigateTour("back") }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        manualControls.addView(button("Rastgele", false) { navigateTour("random") }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4); rightMargin = dp(4) })
        manualControls.addView(button("Sonraki ▶", false) { navigateTour("next") }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        panel.addView(manualControls)

        val speedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val speedText = TextView(this).apply { text = "OTOMATİK TUR HIZI  " + speed; textSize = 9f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.rgb(150, 170, 198)) }
        speedRow.addView(speedText)
        val seek = SeekBar(this).apply {
            max = 9
            progress = 2
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(65, 132, 242))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    speed = p + 1
                    speedText.text = "OTOMATİK TUR HIZI  " + speed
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
            progress = ((scanIntervalMs - 500) / 500).coerceIn(0, 9)
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(43, 170, 160))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    scanIntervalMs = 500 + p * 500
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
        scanPreview = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(Color.rgb(29, 43, 65)) }
        liveScanRow.addView(scanPreview, LinearLayout.LayoutParams(dp(76), dp(58)))
        scanFrameLabel = TextView(this).apply { text = "Babel Scout beklemede • Tarama kareleri burada gösterilir"; textSize = 10f; setTextColor(Color.rgb(177, 194, 219)); setPadding(dp(9), 0, 0, 0) }
        liveScanRow.addView(scanFrameLabel, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(liveScanRow)
        resultScroller = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; visibility = View.GONE }
        results = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        resultScroller.addView(results)
        panel.addView(resultScroller)
        root.addView(panel, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        setContentView(root)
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
        handler.removeCallbacks(autoScanTask)
        handler.post(autoScanTask)
        status.text = "Tur kontrolleri aranıyor…"
        val script = """
            (function(){
              if(window.__bhTimer) clearInterval(window.__bhTimer);
              window.__bhSpeed=${speed}; window.__bhStarted=false;
              window.__bhFind=function(pattern){var nodes=Array.from(document.querySelectorAll("button,[role=button],a,[title],[aria-label]"));return nodes.find(function(el){var t=[el.innerText,el.textContent,el.getAttribute("aria-label"),el.getAttribute("title")].filter(Boolean).join(" ").replace(/\\s+/g," ").trim();return pattern.test(t)&&el.getClientRects().length>0;});};
              window.__bhClick=function(el){if(!el)return false;try{el.click();return true;}catch(e){return false;}};
              window.__bhStep=function(){
                var play=window.__bhFind(/play\\s*tour\\s*forward|tour\\s*forward|play\\s*forward/i);
                var pause=window.__bhFind(/pause\\s*tour|pause\\s*forward/i);
                if(!window.__bhStarted&&play){window.__bhStarted=window.__bhClick(play);return;}
                if(window.__bhStarted&&pause)return;
                var next=window.__bhFind(/^(next|forward|right|next exhibit|ileri|sonraki)($|\\s)/i)||window.__bhFind(/arrow.?right|chevron.?right/i);
                if(next){window.__bhClick(next);return;}
                try{document.dispatchEvent(new KeyboardEvent("keydown",{key:"ArrowRight",code:"ArrowRight",keyCode:39,which:39,bubbles:true}));document.dispatchEvent(new KeyboardEvent("keyup",{key:"ArrowRight",code:"ArrowRight",keyCode:39,which:39,bubbles:true}));}catch(e){}
              };
              window.__bhTimer=setInterval(window.__bhStep,Math.max(900,Math.round(1500/Math.max(1,window.__bhSpeed/3))));window.__bhStep();return "tour automation active";
            })();
        """.trimIndent()
        web.evaluateJavascript(script) { result -> status.text = if (result?.contains("active") == true) "Otomatik tur başladı • İleri gezinme aktif" else "Tur kontrolleri yükleniyor…" }
    }
    private fun navigateTour(direction: String) {
        val script = """(function(){var d="$direction";var labels=d==="back"?/previous|back|left|geri|önceki/i:d==="random"?/random|lucky|rastgele/i:/next|forward|right|ileri|sonraki/i;var es=[...document.querySelectorAll("button,[role=button],a,[title],[aria-label]")];var e=es.find(x=>x.getClientRects().length&&labels.test([x.innerText,x.getAttribute("aria-label"),x.title].filter(Boolean).join(" ")));if(e){e.click();return "clicked"}var key=d==="back"?"ArrowLeft":"ArrowRight";document.dispatchEvent(new KeyboardEvent("keydown",{key:key,code:key,which:key==="ArrowLeft"?37:39,keyCode:key==="ArrowLeft"?37:39,bubbles:true}));document.dispatchEvent(new KeyboardEvent("keyup",{key:key,code:key,which:key==="ArrowLeft"?37:39,keyCode:key==="ArrowLeft"?37:39,bubbles:true}));return "key";})()"""
        web.evaluateJavascript(script, null)
    }

    private fun stopScroll() {
        scrolling = false
        handler.removeCallbacks(autoScanTask)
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
                val labels = Tasks.await(labeler.process(InputImage.fromBitmap(bitmap, 0)), 3, TimeUnit.SECONDS)
                val strong = labels.filter { it.confidence >= 0.52f }.sortedByDescending { it.confidence }.take(6)
                seenUrls.add(imageUrl)
                if (strong.isEmpty()) {
                    bitmap.recycle()
                    runOnUiThread { if (::scanFrameLabel.isInitialized) scanFrameLabel.text = "Kare $frameNo • Anlamlı bulgu yok; sonraki görsele geçiliyor." }
                    return@execute
                }
                val labelText = strong.joinToString(", ") { it.text }
                val visualHash = perceptualHash(bitmap)
                val lower = labelText.lowercase(Locale.ROOT)
                val category = when {
                    listOf("person","people","human","face","crowd","man","woman","child").any { lower.contains(it) } -> "İnsan"
                    listOf("animal","dog","cat","bird","horse","fish","wildlife","bear","insect").any { lower.contains(it) } -> "Hayvan"
                    listOf("building","house","architecture","skyscraper","church","castle","bridge").any { lower.contains(it) } -> "Bina"
                    listOf("tree","flower","plant","forest","mountain","beach","lake","ocean","landscape").any { lower.contains(it) } -> "Doğa"
                    listOf("car","vehicle","truck","bicycle","motorcycle","airplane","boat").any { lower.contains(it) } -> "Araç"
                    listOf("text","document","book","poster","sign","receipt").any { lower.contains(it) } -> "Yazı / Belge"
                    else -> "Diğer"
                }
                val all = JSONArray(prefs.getString("gallery_items", "[]"))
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
            }
        }
    }

    private fun showSettings() {
        val options = arrayOf("25 fotoğraf", "50 fotoğraf", "100 fotoğraf", "250 fotoğraf", "500 fotoğraf", "Sınırsız")
        val values = intArrayOf(25, 50, 100, 250, 500, 100000)
        val selected = values.indexOf(galleryLimit).let { if (it < 0) 2 else it }
        AlertDialog.Builder(this).setTitle("Ayarlar • Galeri kayıt sınırı").setSingleChoiceItems(options, selected) { dialog, which ->
            galleryLimit = values[which]; prefs.edit().putInt("gallery_limit", galleryLimit).apply(); dialog.dismiss()
            status.text = "Galeri sınırı: " + options[which]
        }.setNegativeButton("Kapat", null).show()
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
        connection.connectTimeout = 400
        connection.readTimeout = 400
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
        connection.setRequestProperty("Referer", web.url ?: "")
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
        scanId++
        if (::web.isInitialized) web.destroy()
        labeler.close()
        worker.shutdownNow()
        super.onDestroy()
    }
}
