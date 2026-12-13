package com.ilmquiz.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Reçoit l'alarme d'une prière et affiche la notification. */
class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PrayerAlarms.notifyPrayer(context, intent.getStringExtra("n") ?: "", intent.getStringExtra("t") ?: "", intent.getStringExtra("k") ?: "now")
    }
}
