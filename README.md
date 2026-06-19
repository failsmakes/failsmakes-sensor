# FailsMakes Hibrit Akıllı Pencere Sensörü
## Teknik Tasarım Dokümanı — Final V11

---

## Proje Yapısı

```
window-sensor/
├── esp8266/
│   ├── window_sensor.ino      ← Ana firmware
│   └── libraries.txt          ← Bağımlılıklar
└── android/
    ├── app/
    │   ├── build.gradle
    │   └── src/main/
    │       ├── AndroidManifest.xml
    │       ├── java/com/failsmakes/windowsensor/
    │       │   ├── model/SensorData.kt          ← Veri modeli
    │       │   ├── repository/SensorRepository.kt ← Firebase veri katmanı
    │       │   ├── ui/DashboardViewModel.kt     ← ViewModel
    │       │   ├── ui/MainActivity.kt           ← Dashboard
    │       │   ├── ui/SensorAdapter.kt          ← RecyclerView adaptörü
    │       │   ├── ui/SensorDetailActivity.kt   ← Detay ekranı
    │       │   └── service/WindowFCMService.kt  ← Push bildirim
    │       └── res/
    │           ├── layout/activity_main.xml
    │           ├── layout/activity_sensor_detail.xml
    │           ├── layout/item_sensor_card.xml
    │           └── values/colors.xml
    └── functions/
        └── index.js                             ← Firebase Cloud Functions
```

---

## ESP8266 Kurulumu

### 1. Arduino IDE Ayarları
- **Board URL:** `https://arduino.esp8266.com/stable/package_esp8266com_index.json`
- **Board:** NodeMCU 1.0 (ESP-12E Module)
- **CPU:** 80 MHz | **Flash:** 4MB (FS:2MB)

### 2. Gerekli Kütüphaneler (Kütüphane Yöneticisi)
```
ArduinoJson       v6.21.5
PubSubClient      v2.8.0
Firebase ESP8266 Client  v4.4.17   (Mobizt)
```

### 3. Donanım Bağlantısı
```
Reed Switch → VCC (ana besleme) ─── NodeMCU 3.3V
D0 (GPIO16) → RST  ←── Deep Sleep için ZORUNLU
A0          → Voltaj bölücü (100kΩ, 3.7-4.2V arası ölçüm)
```

### 4. Güç Mimarisi
- Pencere **kapalı** → Reed switch açık → Devre yok → **0 tüketim**
- Pencere **açık**   → Reed switch kapalı → Cihaz BOOT → 180sn uyanık → 1sa sleep

---

## Android Kurulumu

### 1. Firebase Console
1. Yeni proje oluştur
2. Android app ekle (`com.failsmakes.windowsensor`)
3. `google-services.json` dosyasını `app/` klasörüne koy
4. Realtime Database'i etkinleştir
5. Cloud Messaging'i etkinleştir

### 2. Firebase Realtime Database Güvenlik Kuralları
```json
{
  "rules": {
    "sensors": {
      "$deviceId": {
        ".read": "auth != null",
        ".write": true
      }
    }
  }
}
```

### 3. FCM Topic Aboneliği (MainActivity içine ekle)
```kotlin
FirebaseMessaging.getInstance()
    .subscribeToTopic("window_alerts")
    .addOnCompleteListener { task ->
        if (task.isSuccessful) Log.d("FCM", "Topic aboneliği OK")
    }
```

### 4. Cloud Functions Deployment
```bash
npm install -g firebase-tools
cd functions/
npm install firebase-admin firebase-functions
firebase deploy --only functions
```

---

## Firebase Veri Yapısı

```json
/sensors/
  A4B1C9/
    status:     "open"
    batteryPct: 78
    voltage:    3.91
    timestamp:  1718790000
    deviceId:   "A4B1C9"
    lastBoot:   1718789820
```

---

## MQTT Konu Yapısı

| Topic                        | Payload Örneği                              | QoS | Retain |
|------------------------------|---------------------------------------------|-----|--------|
| `sensors/A4B1C9/status`      | `{"status":"open","battery":78}`            | 1   | ✓      |
| `sensors/A4B1C9/battery`     | `{"percent":78,"voltage":3.91}`             | 1   | ✓      |
| `sensors/A4B1C9/lwt`         | `{"status":"closed","deviceId":"A4B1C9"}`   | 1   | ✓      |

**LWT mantığı:** Broker bağlantısı koparsa (cihaz kapandı/uyudu) LWT mesajı otomatik yayınlanır.

---

## Sensör Kurulum Akışı

1. Sensörü ilk açın → `FailsMakes-Sensor-XXXXXX` WiFi ağı görünür
2. Telefon/PC ile bu ağa bağlanın (Şifre: `12345678`)
3. Tarayıcıda `192.168.4.1` adresine gidin
4. WiFi, MQTT ve Firebase bilgilerini girin → Kaydet
5. Sensör test yapıp onaylar, sonraki boot'ta normal çalışmaya başlar

---

## Zaman Aşımı Mantığı (Android)

```
lastSeen = Firebase'den gelen timestamp (Unix, saniye)
eğer (şimdikiZaman - lastSeen × 1000) > 70 × 60 × 1000 ms:
    → Durum = "Kapalı" (ikon kırmızı)
    → Açıklama: "70+ dakika sinyal yok — fiziksel kapalı"
```

Cihaz her 1 saatte bir heartbeat gönderir. 70 dakika sinyal yoksa pencere kapalıdır.
