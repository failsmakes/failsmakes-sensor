package com.failsmakes.windowsensor.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.failsmakes.windowsensor.R
import com.failsmakes.windowsensor.ui.MainActivity
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Firebase Cloud Messaging servisi.
 * Cloud Function, pencere açıldığında (status == "open") bu token'a bildirim gönderir.
 *
 * Cloud Function örneği (index.js):
 * ──────────────────────────────────────────────
 * exports.onWindowOpen = functions.database
 *   .ref('/sensors/{deviceId}/status')
 *   .onWrite(async (change, context) => {
 *     const after = change.after.val();
 *     if (after !== 'open') return null;
 *     const deviceId = context.params.deviceId;
 *     const payload = {
 *       notification: {
 *         title: '🪟 Pencere Açık!',
 *         body : `Sensör ${deviceId} pencenenin açıldığını bildiriyor.`
 *       },
 *       data: { deviceId }
 *     };
 *     // Tüm tokenlara gönder (topic tabanlı önerilir)
 *     return admin.messaging().sendToTopic('window_alerts', payload);
 *   });
 * ──────────────────────────────────────────────
 */
class WindowFCMService : FirebaseMessagingService() {

    companion object {
        const val CHANNEL_ID   = "window_sensor_channel"
        const val CHANNEL_NAME = "Pencere Uyarıları"
        private var notifId    = 1000
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Token yenilendiğinde sunucuya kaydet (isteğe bağlı)
        // Burada Firestore/RTDB'ye kaydedebilirsiniz
        android.util.Log.d("FCM", "Yeni FCM Token: $token")
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val title    = message.notification?.title ?: "Pencere Uyarısı"
        val body     = message.notification?.body  ?: "Bir pencere durumu değişti."
        val deviceId = message.data["deviceId"] ?: ""

        showNotification(title, body, deviceId)
    }

    private fun showNotification(title: String, body: String, deviceId: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Kanal oluştur (Android 8+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Akıllı pencere sensörü bildirimleri"
                enableLights(true)
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }

        // Bildirime tıklanınca MainActivity aç
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("deviceId", deviceId)
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()

        manager.notify(notifId++, notification)
    }
}
