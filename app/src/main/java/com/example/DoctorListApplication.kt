package com.example

import android.app.Application
import android.util.Log
import com.example.auth.GoogleAuthManager
import com.example.notifications.PushNotificationManager
import com.example.ui.ads.ConnectivityMonitor
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

/** Application entry point for Doctor List BD. Custom Direct Sponsor Ads are managed by Firebase. */
class DoctorListApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }.onFailure { err ->
            Log.w("DoctorListApp", "FirebaseApp init fallback warning: ${err.message}")
        }
        runCatching {
            GoogleAuthManager.startObserving()
        }.onFailure { err ->
            Log.w("DoctorListApp", "GoogleAuthManager start warning: ${err.message}")
        }
        runCatching {
            PushNotificationManager.ensureNotificationChannel(this)
            FirebaseMessaging.getInstance().isAutoInitEnabled = true
            PushNotificationManager.syncCurrentFcmToken(this, GoogleAuthManager.currentUser.value?.uid)
        }.onFailure { err ->
            Log.w("DoctorListApp", "Notification channel / FCM init warning: ${err.message}")
        }
        runCatching {
            ConnectivityMonitor.start(this)
        }.onFailure { err ->
            Log.w("DoctorListApp", "ConnectivityMonitor start warning: ${err.message}")
        }
    }
}
