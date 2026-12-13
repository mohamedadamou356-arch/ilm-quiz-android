package com.ilmquiz.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import java.util.Calendar

/** Rappels de prière : alarmes exactes, notification avec le son choisi. */
object PrayerAlarms {
    private const val PREFS = "ilm_prayer"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun channelId(sound: String) = "prayer_$sound"

    /** Crée les canaux (un par son). Le son d'un canal ne peut pas changer après sa création. */
    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        for (s in listOf("default", "adhan", "silent")) {
            val ch = NotificationChannel(channelId(s), "Prières ($s)", NotificationManager.IMPORTANCE_HIGH)
            if (s == "silent") {
                ch.setSound(null, null)
                ch.enableVibration(true)
            } else if (s == "adhan") {
                // Mettre le fichier res/raw/adhan.mp3 (avec les droits) ; sinon le son par défaut est utilisé.
                val id = ctx.resources.getIdentifier("adhan", "raw", ctx.packageName)
                if (id != 0) {
                    val uri = Uri.parse("android.resource://" + ctx.packageName + "/" + id)
                    ch.setSound(uri, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
                }
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun millisOf(d: String, t: String): Long {
        val dp = d.split("-")
        val tp = t.split(":")
        val c = Calendar.getInstance()
        c.set(dp[0].toInt(), dp[1].toInt() - 1, dp[2].toInt(), tp[0].toInt(), tp[1].toInt(), 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun requestCode(n: String, d: String, t: String, k: String): Int = (k + n + d + t).hashCode()

    private fun pendingFor(ctx: Context, n: String, t: String, k: String, code: Int): PendingIntent {
        val i = Intent(ctx, PrayerReceiver::class.java)
        i.putExtra("n", n)
        i.putExtra("t", t)
        i.putExtra("k", k)
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Annule les alarmes déjà posées (d'après les horaires enregistrés). */
    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val old = prefs(ctx).getString("times", null) ?: return
        val arr = JSONArray(old)
        for (k in 0 until arr.length()) {
            val o = arr.getJSONObject(k)
            val code = requestCode(o.getString("n"), o.getString("d"), o.getString("t"), o.optString("k", "now"))
            val i = Intent(ctx, PrayerReceiver::class.java)
            val pi = PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pi != null) am.cancel(pi)
        }
    }

    /** Pose les alarmes pour les horaires donnés. Retourne 1 = exactes, 0 = approximatives. */
    fun schedule(ctx: Context, json: String): Int {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelAll(ctx)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        val arr = JSONArray(json)
        val now = System.currentTimeMillis()
        for (k in 0 until arr.length()) {
            val o = arr.getJSONObject(k)
            val n = o.getString("n")
            val d = o.getString("d")
            val t = o.getString("t")
            val k = o.optString("k", "now")
            val at = millisOf(d, t)
            if (at <= now) continue
            val pi = pendingFor(ctx, n, t, k, requestCode(n, d, t, k))
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        prefs(ctx).edit().putString("times", json).apply()
        return if (exact) 1 else 0
    }

    /** Affiche la notification de prière. */
    fun notifyPrayer(ctx: Context, name: String, time: String, kind: String) {
        ensureChannels(ctx)
        val sound = prefs(ctx).getString("sound", "default") ?: "default"
        val open = Intent(ctx, MainActivity::class.java)
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channelId(sound)) else Notification.Builder(ctx)
        b.setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(titleFor(kind, name))
            .setContentText(textFor(kind, time))
            .setContentIntent(pi)
            .setAutoCancel(true)
        if (Build.VERSION.SDK_INT < 26 && sound == "default") b.setDefaults(Notification.DEFAULT_SOUND or Notification.DEFAULT_VIBRATE)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify((kind + name).hashCode(), b.build())
    }

    private fun titleFor(kind: String, name: String): String = when (kind) {
        "pre" -> "🕌 Bientôt : $name"
        "quran" -> "📖 Moment du Coran"
        else -> "🕌 C'est l'heure de la prière : $name"
    }

    private fun textFor(kind: String, time: String): String = when (kind) {
        "pre" -> "La prière commence dans quelques minutes ($time)"
        "quran" -> "Lis ou écoute quelques versets"
        else -> time
    }
}
