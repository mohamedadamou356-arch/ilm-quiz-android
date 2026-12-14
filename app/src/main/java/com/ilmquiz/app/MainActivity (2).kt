package com.ilmquiz.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.os.Handler
import android.os.Looper
import java.util.Locale
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var web: WebView
    private var pendingGo: String? = null
    private lateinit var splash: View
    private lateinit var splashLabel: TextView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var geoOrigin: String? = null
    private var geoCallback: GeolocationPermissions.Callback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Demande les autorisations utiles : micro (récitation) et photos (photo de profil).
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) {
            wanted.add(Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            wanted.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 1)
        }

        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#0F2B3D"))
        val root = FrameLayout(this)
        root.addView(web, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        splash = buildSplash()
        root.addView(splash, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
        showSplash(intent?.getStringExtra("go"))

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.settings.setGeolocationEnabled(true)
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                deliverGo()
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                request.grant(request.resources)
            }

            // Le site demande la position : on donne la permission Android si elle est accordée
            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                val has = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (has) {
                    callback?.invoke(origin, true, false)
                } else {
                    geoOrigin = origin
                    geoCallback = callback
                    requestPermissions(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        GEO_REQUEST
                    )
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = filePathCallback
                val intent = fileChooserParams?.createIntent() ?: return false
                startActivityForResult(intent, FILE_REQUEST)
                return true
            }
        }
        web.addJavascriptInterface(Bridge(this, web), "IlmAndroid")
        pendingGo = intent?.getStringExtra("go")
        web.loadUrl(SITE)
    }

    /** Un bouton du widget a été touché alors que l'application était déjà ouverte. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingGo = intent?.getStringExtra("go")
        if (pendingGo != null && pendingGo != "home") showSplash(pendingGo)
        deliverGo()
    }

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()

    /** Écran de chargement : pièce Ilm Coin, nom de l'application et message. */
    private fun buildSplash(): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setBackgroundColor(Color.parseColor("#0F2B3D"))
        box.isClickable = true
        val coin = ImageView(this)
        coin.setImageResource(R.drawable.ilm_coin)
        box.addView(coin, LinearLayout.LayoutParams(dp(110), dp(110)))
        val title = TextView(this)
        title.text = "Ilm Quiz"
        title.setTextColor(Color.WHITE)
        title.textSize = 24f
        title.gravity = Gravity.CENTER
        title.setPadding(0, dp(12), 0, dp(4))
        box.addView(title)
        splashLabel = TextView(this)
        splashLabel.setTextColor(Color.parseColor("#F5C542"))
        splashLabel.textSize = 16f
        splashLabel.gravity = Gravity.CENTER
        box.addView(splashLabel)
        val bar = ProgressBar(this)
        val lp = LinearLayout.LayoutParams(dp(40), dp(40))
        lp.topMargin = dp(16)
        box.addView(bar, lp)
        return box
    }

    /** Affiche l'écran de chargement avec un message adapté, puis le retire tout seul au bout de 8 s au plus. */
    private fun showSplash(go: String?) {
        splashLabel.text = when (go) {
            "quiz" -> "Lancement du quiz…"
            "quran" -> "Ouverture du Coran…"
            "dua" -> "Ouverture des invocations…"
            "tasbih" -> "Ouverture du Tasbih…"
            else -> "Chargement…"
        }
        splash.visibility = View.VISIBLE
        Handler(Looper.getMainLooper()).postDelayed({ hideSplash() }, 8000)
    }

    /** Retire l'écran de chargement (appelé par le site quand la page est prête). */
    fun hideSplash() {
        if (::splash.isInitialized) splash.visibility = View.GONE
    }

    /** Dit au site quelle page ouvrir (quiz, quran, dua, tasbih). */
    private fun deliverGo() {
        val g = pendingGo ?: return
        if (g == "home") { pendingGo = null; return }
        pendingGo = null
        web.evaluateJavascript("window.ilmGo&&ilmGo('" + g + "')", null)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == FILE_REQUEST) {
            val result = WebChromeClient.FileChooserParams.parseResult(resultCode, data)
            fileCallback?.onReceiveValue(result)
            fileCallback = null
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (requestCode == GEO_REQUEST) {
            val granted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            geoCallback?.invoke(geoOrigin, granted, false)
            geoCallback = null
            geoOrigin = null
            return
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    companion object {
        const val SITE = "https://mohamedadamou356-arch.github.io/ilm-quiz/"
        const val FILE_REQUEST = 1001
        const val GEO_REQUEST = 1002
        const val CHANNEL_ID = "ilm"
    }
}

/** Pont JavaScript : le site envoie les points, le niveau, la série et demande les notifications. */
class Bridge(private val ctx: Context, private val web: WebView) {

    // Synthèse vocale Android (la voix du téléphone), utilisée par le site
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    private val main = Handler(Looper.getMainLooper())

    private fun ensureTts() {
        if (tts != null) return
        tts = TextToSpeech(ctx) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    main.post { web.evaluateJavascript("if(window.stNativeDone)stNativeDone()", null) }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    main.post { web.evaluateJavascript("if(window.stNativeDone)stNativeDone()", null) }
                }
            })
        }
    }

    /** Lit un texte avec la voix Android. Retourne 1 = lu, 0 = langue/voix absente, -1 = moteur en cours de démarrage. */
    @JavascriptInterface
    fun speak(text: String, lang: String): Int {
        ensureTts()
        if (!ttsReady) return -1
        val engine = tts ?: return 0
        val loc = Locale.forLanguageTag(lang)
        val r = engine.setLanguage(loc)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) return 0
        main.post { engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ilm-" + System.currentTimeMillis()) }
        return 1
    }

    /** Indique si la voix d'une langue est installée : 1 = oui, 0 = non, -1 = moteur en démarrage. */
    @JavascriptInterface
    fun langStatus(lang: String): Int {
        ensureTts()
        if (!ttsReady) return -1
        val engine = tts ?: return 0
        val r = engine.isLanguageAvailable(Locale.forLanguageTag(lang))
        return if (r == TextToSpeech.LANG_AVAILABLE || r == TextToSpeech.LANG_COUNTRY_AVAILABLE || r == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE) 1 else 0
    }

    /** Arrête la lecture en cours. */
    @JavascriptInterface
    fun stopSpeak() {
        main.post { tts?.stop() }
    }


    @JavascriptInterface
    fun setPoints(points: Int, plan: String, nick: String) {
        val prefs = ctx.getSharedPreferences("ilm", Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("points", points)
            .putString("plan", plan)
            .putString("nick", nick)
            .apply()
        refreshWidgets()
    }

    /** Niveau, XP, XP du niveau suivant et série de jours (pour le widget). */
    @JavascriptInterface
    fun setDetails(level: Int, xp: Int, nextXp: Int, streak: Int) {
        val prefs = ctx.getSharedPreferences("ilm", Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("level", level)
            .putInt("xp", xp)
            .putInt("nextXp", nextXp)
            .putInt("streak", streak)
            .apply()
        refreshWidgets()
    }

    private fun refreshWidgets() {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, IlmWidget::class.java))
        IlmWidget.updateAll(ctx, mgr, ids)
    }

    /** Vrai si le téléphone autorise les notifications de l'application. */
    @JavascriptInterface
    fun notifEnabled(): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val permOk = Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permOk && nm.areNotificationsEnabled()
    }

    /** Demande l'autorisation des notifications (Android 13 et plus). */
    /** Reçoit les horaires des 7 prochains jours (JSON) et pose les alarmes si les rappels sont activés. */
    @JavascriptInterface
    fun setPrayerTimes(json: String): Int {
        PrayerAlarms.prefs(ctx).edit().putString("pending", json).apply()
        if (!PrayerAlarms.prefs(ctx).getBoolean("on", false)) return -1
        return PrayerAlarms.schedule(ctx, json)
    }

    /** Active ou coupe les rappels avec le son choisi. Retour : 1 exactes, 0 approximatives, 2 pas encore d'horaires, -1 coupés. */
    @JavascriptInterface
    fun setPrayerAlarms(on: Boolean, sound: String): Int {
        val p = PrayerAlarms.prefs(ctx)
        p.edit().putBoolean("on", on).putString("sound", sound).apply()
        if (!on) {
            PrayerAlarms.cancelAll(ctx)
            return -1
        }
        PrayerAlarms.ensureChannels(ctx)
        val json = p.getString("pending", null) ?: p.getString("times", null) ?: return 2
        return PrayerAlarms.schedule(ctx, json)
    }

    /** Ouvre le réglage « Alarmes exactes » du téléphone (Android 12 et plus). */
    @JavascriptInterface
    fun openExactAlarmSettings() {
        val act = ctx as? Activity ?: return
        act.runOnUiThread {
            if (Build.VERSION.SDK_INT >= 31) {
                val i = Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                i.data = Uri.parse("package:" + ctx.packageName)
                act.startActivity(i)
            }
        }
    }

    @JavascriptInterface
    fun ready() {
        val act = ctx as? MainActivity ?: return
        act.runOnUiThread { act.hideSplash() }
    }

    @JavascriptInterface
    fun askNotif() {
        val act = ctx as? Activity ?: return
        act.runOnUiThread {
            if (Build.VERSION.SDK_INT >= 33) {
                act.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            }
        }
    }

    /** Affiche une notification sur le téléphone. */
    @JavascriptInterface
    fun notify(title: String, body: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(MainActivity.CHANNEL_ID, "Ilm Quiz", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(
            ctx, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val note = Notification.Builder(ctx, MainActivity.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % 100000).toInt(), note)
    }
}
