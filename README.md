# FailsMakes Hibrit Akıllı Pencere Sensörü
## Teknik Tasarım Dokümanı — Final V11

---

## Proje Yapısı

```
failsmakes-sensor/
├── esp8266/                              ← PlatformIO projesi
│   ├── platformio.ini
│   └── src/main.cpp                      ← Ana firmware
└── android/                              ← Android Studio projesi (Jetpack Compose)
    ├── app/
    │   ├── build.gradle
    │   └── src/main/
    │       ├── AndroidManifest.xml
    │       ├── java/com/failsmakes/windowsensor/
    │       │   ├── model/
    │       │   │   ├── SensorData.kt           ← Firebase'den gelen sensör verisi
    │       │   │   └── RegisteredSensor.kt     ← Kullanıcının kayıtlı sensör listesi
    │       │   ├── repository/
    │       │   │   ├── SensorRepository.kt     ← Firebase Realtime Database katmanı
    │       │   │   └── SensorRegistry.kt       ← SharedPreferences kayıt yönetimi
    │       │   ├── service/
    │       │   │   └── WindowFCMService.kt     ← Push bildirim servisi
    │       │   └── ui/
    │       │       ├── MainActivity.kt          ← Tek Activity, Compose Navigation host
    │       │       ├── Navigation.kt             ← Alt navigasyon rotaları
    │       │       ├── DashboardViewModel.kt     ← ViewModel (StateFlow)
    │       │       ├── theme/                    ← Material 3 tasarım token sistemi
    │       │       │   ├── Color.kt              ← Light/Dark renk şeması
    │       │       │   ├── Type.kt                ← Tipografi ölçeği
    │       │       │   ├── Shape.kt                ← Köşe yuvarlaklığı (16dp/24dp)
    │       │       │   ├── Theme.kt                 ← WindowSensorTheme composable
    │       │       │   └── GlassEffect.kt            ← Glassmorphism modifier
    │       │       ├── screens/                   ← Tam ekranlar
    │       │       │   ├── DashboardScreen.kt        ← Bento Grid sensör listesi
    │       │       │   ├── SensorDetailScreen.kt      ← Sensör detay ekranı
    │       │       │   └── SettingsScreen.kt           ← Sensör ekleme/yönetim
    │       │       └── components/                 ← Yeniden kullanılabilir bileşenler
    │       │           ├── SummaryBentoCard.kt        ← Hero özet kutusu
    │       │           ├── SensorBentoCard.kt          ← Sensör kartı
    │       │           └── EmptyState.kt                ← Boş durum gösterimi
    │       └── res/
    │           ├── values/{colors,strings,themes}.xml  ← Yalnızca launch teması
    │           ├── drawable/ic_notification.xml         ← Bildirim ikonu
    │           └── mipmap-*/                              ← Launcher ikonları
    └── functions/
        └── index.js                             ← Firebase Cloud Functions
```

**UI mimarisi notu:** Uygulama tamamen Jetpack Compose ile yazılmıştır (XML layout, View, ViewBinding kullanılmaz). Tasarım dili Material 3 (Material You) standartlarını izler: Bento Grid yerleşim, 16–24dp yuvarlatılmış köşeler, glassmorphism yüzeyler, açık/koyu tema desteği ve alt navigasyon. Detaylar için aşağıdaki **Tasarım Sistemi** bölümüne bakın.

---

## Tasarım Sistemi

### Renk Paleti — "Sakin Cam"
Birincil renk, jenerik mor/indigo Material demo paletlerinden kasıtlı olarak uzak duran, doygunluğu düşürülmüş bir adaçayı-teal tonudur (`#4D6A5E` ışık modunda). İkincil renk sıcak kum tonu, üçüncül renk ise toz mavisidir. Tüm roller (`surface`, `onSurface`, `surfaceVariant`, `surfaceContainer*`) Material 3'ün tam rol sistemiyle türetilmiştir.

Pencere durumu (açık/kapalı) ve pil seviyesi renkleri Material rolünden bağımsız, kendi semantic token'larına (`LocalStatusColors`) bağlıdır — bu sayede tema değişse de "açık = yeşil, kapalı = terracotta" anlamı sabit kalır.

### Karanlık Mod
Sistemin karanlık mod tercihini otomatik izler. Arka plan saf siyah (`#000000`) değil, derin gece-grisi/lacivert bir tondur (`#12151A`) — bu, OLED ekranlarda göz yormadan kontrastı korur.

### Bento Grid ve Glassmorphism
Dashboard, büyük bir hero özet kutusu (toplam/açık/kapalı sayısı + "nefes alan" canlı durum noktası) ve altında 2 kolonlu sensör kart grid'inden oluşur. Tüm kartlar `glassSurface` modifier'ı ile hafif buzlu cam hissi verir: yarı saydam katman + ince kenarlık + üstten-alta parlaklık geçişi.

### Navigasyon
Alt navigasyon çubuğu (Bottom Navigation) iki sekme içerir: **Sensörler** (Dashboard) ve **Ayarlar**. Sensör detay ekranı navigasyon yığınına (back stack) eklenir, bu ekrandayken alt navigasyon gizlenir.

---

## ESP8266 Kurulumu

### 1. PlatformIO Kurulumu
- VSCode'a **PlatformIO IDE** eklentisini kurun
- `esp8266/` klasörünü VSCode ile açın — `platformio.ini` otomatik tanınır
- Kütüphaneler (`ArduinoJson`, `PubSubClient`, Firebase ESP8266 Client) `lib_deps` üzerinden otomatik indirilir, manuel kurulum gerekmez
- Board: NodeMCU 1.0 (ESP-12E Module), CPU 80 MHz, Flash 4MB

### 2. Derleme ve Yükleme
- `Ctrl+Shift+B` → Build
- `Ctrl+Shift+U` → Upload (seri port `platformio.ini` içinde belirtilmeli)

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

   > Bu proje Jetpack Compose kullanır; **Android Studio Koala (2024.1) veya daha yeni** bir sürüm önerilir.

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
