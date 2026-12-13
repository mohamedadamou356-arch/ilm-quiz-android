package com.ilmquiz.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Après un redémarrage du téléphone, on remet les alarmes en place. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val p = PrayerAlarms.prefs(context)
        if (!p.getBoolean("on", false)) return
        val json = p.getString("times", null) ?: return
        PrayerAlarms.schedule(context, json)
    }
}
