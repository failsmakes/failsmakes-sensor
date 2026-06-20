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

---

### ADIM 1 — Firebase Projesi Oluşturma

1. Tarayıcıda [https://console.firebase.google.com](https://console.firebase.google.com) adresine gidin ve Google hesabınızla giriş yapın.

2. **"Proje oluştur"** butonuna tıklayın.
   - Proje adı girin (örn: `failsmakes-sensor`)
   - Google Analytics sorusunda "Şimdilik atla" seçebilirsiniz
   - **"Proje oluştur"** butonuna tıklayın ve hazır olmasını bekleyin

---

### ADIM 2 — Android Uygulamasını Firebase'e Kaydetme

1. Firebase proje anasayfasında ortadaki **Android ikonuna** (robot simgesi) tıklayın.

2. Açılan forma şunları girin:
   - **Android paket adı:** `com.failsmakes.windowsensor`  ← Tam olarak bu şekilde
   - Uygulama takma adı: `FailsMakes Sensör` (isteğe bağlı)
   - SHA-1: şimdilik boş bırakın
   - **"Uygulamayı kaydet"** butonuna tıklayın

3. **`google-services.json` dosyasını indirin.**
   - "google-services.json'ı indir" butonuna tıklayın
   - İndirilen dosyayı projedeki şu konuma kopyalayın:
     ```
     android/app/google-services.json
     ```
   - Orada halihazırda bulunan `google-services.json.TEMPLATE` dosyasını silebilirsiniz
   - Firebase kurulum sihirbazındaki "Sonraki" adımlarını atlayıp direkt Console'a geçebilirsiniz

---

### ADIM 3 — Realtime Database Oluşturma

1. Firebase Console sol menüsünde **"Derleme" → "Realtime Database"** seçin.

2. **"Veritabanı oluştur"** butonuna tıklayın.
   - Konum: `europe-west1` (Avrupa — Belçika) seçin
   - Güvenlik kuralları: **"Kilitli modda başla"** seçin
   - **"Etkinleştir"** butonuna tıklayın

3. Veritabanı oluşturulduktan sonra üst menüden **"Kurallar"** sekmesine tıklayın.

4. Mevcut kuralları tamamen silip yerine şunu yapıştırın:
   ```json
   {
     "rules": {
       "sensors": {
         "$deviceId": {
           "$token": {
             ".read":  true,
             ".write": true
           }
         }
       }
     }
   }
   ```
   - **"Yayınla"** butonuna tıklayın

   > **Güvenlik notu:** Veriler `/sensors/{deviceId}/{token}/` yolunda saklanır. Token, path'in bir parçası olduğu için bir nevi gizli anahtar gibi davranır — token'ı bilmeyen biri bu path'i tahmin edemez. ESP8266 web arayüzünde oluşturduğunuz token ile bu yola yazar; Android uygulaması ise Ayarlar ekranına aynı `deviceId` + `token` çiftini girerek aynı yoldan okur. Üst seviye `/sensors/{deviceId}` veya `/sensors` köküne erişimde çocuk düğümler (token'lar) listelenmez, doğrudan doğru token bilinmeden veri görüntülenemez.

5. **Token'ı tanımlayın** (sensör çalışmaya başladıktan sonra yapılacak, şimdilik not edin):
   - Sensörün web arayüzünde (`192.168.4.1`) Firebase bölümündeki **⚡ Oluştur** butonuyla rastgele bir token üretip kaydedin
   - Android uygulamasında sağ üstteki **⚙ Ayarlar** ekranından **"Sensörü Ekle"** formuna aynı `Cihaz ID` ve `Token`'ı girin
   - Birden fazla sensörünüz varsa her biri için ayrı bir deviceId + token çifti eklenir; dashboard hepsini birlikte listeler
   - Bu adım ADIM 5'te uygulamayı çalıştırdıktan sonra da yapılabilir

---

### ADIM 4 — Projeyi Android Studio'da Açma

1. [https://developer.android.com/studio](https://developer.android.com/studio) adresinden Android Studio'yu indirip kurun (henüz kurulu değilse).

2. Android Studio'yu açın → **"Open"** seçin → ZIP'ten çıkardığınız klasörde `android/` klasörünü seçin → **"OK"** tıklayın.

3. Android Studio projeyi yüklerken sağ altta **"Gradle sync"** başlayacaktır. İnternet bağlantısı gerektirir, ilk seferde birkaç dakika sürebilir. Altta **"Build"** sekmesinde işlemin tamamlandığını bekleyin.

4. Eğer **"SDK not found"** gibi bir hata çıkarsa:
   - Üst menü → **File → Project Structure → SDK Location**
   - Android SDK yolunu gösterin (genellikle `C:\Users\KULLANICI\AppData\Local\Android\Sdk`)

---

### ADIM 5 — Uygulamayı Derleme ve Çalıştırma

1. Telefonu USB ile bilgisayara bağlayın.

2. Telefonda **Geliştirici Seçenekleri**'ni açın:
   - Ayarlar → Telefon Hakkında → "Yapı Numarası"na 7 kez dokunun
   - Geri dönün → Geliştirici Seçenekleri → **USB Hata Ayıklama**'yı açın

3. Android Studio'da sağ üstte telefonunuzun adı açılır menüde görünmelidir.

4. Yeşil **▶ Run** butonuna basın. Uygulama derlenir ve telefona yüklenir.

   > Not: `window_alerts` FCM topic aboneliği `MainActivity.kt` içinde otomatik yapılır, ek kod eklemenize gerek yoktur.

---

## (Opsiyonel) Push Bildirim — Cloud Functions Deploy

Uygulama bu adım olmadan da tam çalışır: dashboard, gerçek zamanlı durum takibi ve pil bilgisi Realtime Database üzerinden zaten gelir. Bu bölüm yalnızca **pencere açıldığında telefona anlık push bildirimi** göndermek istiyorsanız gereklidir.

> **Windows kullanıcıları için not:** Bu adımların tamamı Windows'ta sorunsuz çalışır. Terminal olarak **PowerShell** veya **Command Prompt (cmd)** kullanabilirsiniz; WSL veya Linux gerekmez. Tek fark komut satırı görünümüdür, komutların kendisi aynıdır.

1. Bilgisayarınıza Node.js kurun: [https://nodejs.org](https://nodejs.org) (LTS sürüm, Windows Installer `.msi`)
   - Kurulum sihirbazında tüm varsayılan seçenekleri kabul edebilirsiniz
   - Kurulum bitince **PowerShell'i kapatıp yeniden açın** (PATH güncellemesi için)

2. PowerShell'i açın (Başlat menüsü → "powershell" yazın) ve Firebase CLI'yı kurun:
   ```powershell
   npm install -g firebase-tools
   ```
   - Eğer `npm : programını çalıştırma izniniz yok` türünde bir **execution policy** hatası alırsanız, PowerShell'i **"Yönetici olarak çalıştır"** ile açıp şunu çalıştırın, sonra tekrar deneyin:
     ```powershell
     Set-ExecutionPolicy -Scope CurrentUser RemoteSigned
     ```

3. Firebase'e giriş yapın:
   ```powershell
   firebase login
   ```
   Varsayılan tarayıcınız açılır, Google hesabınızla onaylayın.

4. Proje klasörüne gidin ve Firebase projesini bağlayın:
   ```powershell
   cd android/
   firebase use --add
   ```
   Listeden oluşturduğunuz Firebase projesini seçin.

5. Functions bağımlılıklarını yükleyin:
   ```powershell
   cd functions/
   npm install
   ```

6. Deploy edin:
   ```powershell
   firebase deploy --only functions
   ```
   Terminalde `✔ Deploy complete!` görünce bildirimler aktif olmuştur.

---

## Firebase Veri Yapısı

```json
/sensors/
  A4B1C9/
    FM_xK9mP2qR7vL4n8Hs3Tz6Aw/        ← Token (gizli anahtar gibi davranır)
      status:     "open"
      batteryPct: 78
      voltage:    3.91
      timestamp:  1718790000
      deviceId:   "A4B1C9"
      lastBoot:   1718789820
```

Token, path'in bir parçası olduğu için veriye yalnızca doğru `deviceId` + `token` çiftini bilenler erişebilir.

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
