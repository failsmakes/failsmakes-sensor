/**
 * FailsMakes Pencere Sensörü — Firebase Cloud Functions
 *
 * Kurulum:
 *   npm install -g firebase-tools
 *   firebase init functions
 *   firebase deploy --only functions
 */

const { onValueWritten } = require("firebase-functions/v2/database");
const { initializeApp }  = require("firebase-admin/app");
const { getMessaging }   = require("firebase-admin/messaging");

initializeApp();

/**
 * Tetikleyici: /sensors/{deviceId}/status değeri "open" olduğunda
 * FCM topic "window_alerts"e bildirim gönderir.
 *
 * Android uygulaması şu topic'e abone olmalıdır:
 *   FirebaseMessaging.getInstance().subscribeToTopic("window_alerts")
 */
exports.onWindowStatusChange = onValueWritten(
  "/sensors/{deviceId}/status",
  async (event) => {
    const after    = event.data.after.val();
    const before   = event.data.before.val();
    const deviceId = event.params.deviceId;

    // Yalnızca "kapalı/bilinmiyor → açık" geçişinde bildirim gönder
    if (after !== "open" || before === "open") {
      console.log(`[${deviceId}] Durum: ${before} → ${after} — bildirim gerekmez`);
      return null;
    }

    console.log(`[${deviceId}] Pencere AÇILDI! Bildirim gönderiliyor...`);

    const message = {
      notification: {
        title: "🪟 Pencere Açık!",
        body : `Sensör ${deviceId} pencerenin açıldığını bildiriyor.`,
      },
      data: {
        deviceId : deviceId,
        status   : "open",
        timestamp: String(Math.floor(Date.now() / 1000)),
      },
      android: {
        priority: "high",
        notification: {
          channelId : "window_sensor_channel",
          icon      : "ic_window_open",
          color     : "#7EE8A2",
          sound     : "default",
        },
      },
      topic: "window_alerts",
    };

    try {
      const response = await getMessaging().send(message);
      console.log(`[${deviceId}] Bildirim gönderildi: ${response}`);
    } catch (error) {
      console.error(`[${deviceId}] Bildirim hatası:`, error);
    }

    return null;
  }
);

/**
 * İsteğe bağlı: Pil seviyesi düşük olduğunda uyarı
 */
exports.onLowBattery = onValueWritten(
  "/sensors/{deviceId}/batteryPct",
  async (event) => {
    const pct      = event.data.after.val();
    const deviceId = event.params.deviceId;

    if (typeof pct !== "number" || pct > 20) return null;

    const message = {
      notification: {
        title: "🔋 Düşük Pil",
        body : `Sensör ${deviceId} pil seviyesi: %${pct}`,
      },
      data: { deviceId, batteryPct: String(pct) },
      android: {
        priority: "normal",
        notification: { channelId: "window_sensor_channel", color: "#FBBF24" },
      },
      topic: "window_alerts",
    };

    try {
      await getMessaging().send(message);
      console.log(`[${deviceId}] Düşük pil bildirimi gönderildi (%${pct})`);
    } catch (error) {
      console.error(`[${deviceId}] Pil bildirim hatası:`, error);
    }

    return null;
  }
);
