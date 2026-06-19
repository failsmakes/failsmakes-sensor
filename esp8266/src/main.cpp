/**
 * ============================================================
 * Fails&Makes Hibrit Akıllı Pencere Sensörü - Firmware V11
 * ============================================================
 * Donanım : NodeMCU V3 (ESP8266)
 * Güç     : Li-ion 3.7V–4.2V, Reed Switch ana besleme hattında
 * İletişim: WiFi → MQTT (LWT) + Firebase Realtime Database
 * Uyku    : 3600 sn Deep Sleep (D0 → RST bağlı olmalı)
 * ============================================================
 */

#include <Arduino.h>
#include <ESP8266WiFi.h>
#include <ESP8266WebServer.h>
#include <PubSubClient.h>
#include <FirebaseESP8266.h>
#include <ArduinoJson.h>
#include <EEPROM.h>
#include <time.h>

// ============================================================
// EEPROM Yapısı (512 byte)
// ============================================================
#define EEPROM_SIZE         512
#define EEPROM_MAGIC        0xAB  // Config geçerliliği kontrolü
#define EEPROM_MAGIC_ADDR   0
#define EEPROM_CONFIG_ADDR  1

struct DeviceConfig {
  char wifi_ssid[64];
  char wifi_pass[64];
  char mqtt_host[64];
  int  mqtt_port;
  char mqtt_user[32];
  char mqtt_pass[32];
  char fb_host[128];
  char fb_api_key[64];
  float voltage_multiplier;  // ADC kalibrasyon çarpanı
};

DeviceConfig config;

// ============================================================
// Sabitler & Pin Tanımları
// ============================================================
#define AWAKE_DURATION_MS   180000UL   // 3 dakika uyanık kal
#define DEEP_SLEEP_US       3600e6     // 1 saat deep sleep
#define WIFI_TIMEOUT_MS     30000UL    // WiFi bağlantı timeout
#define MQTT_TIMEOUT_MS     10000UL    // MQTT bağlantı timeout
#define FIREBASE_TIMEOUT_MS 10000UL    // Firebase timeout

#define ADC_PIN             A0         // Pil voltaj ölçümü

// AP Modu
#define AP_SSID_PREFIX      "FailsMakes-Sensor-"
#define AP_PASS             "12345678"
#define AP_IP               IPAddress(192,168,4,1)
#define AP_SUBNET           IPAddress(255,255,255,0)

// ============================================================
// Küresel Nesneler
// ============================================================
ESP8266WebServer webServer(80);
WiFiClient       wifiClient;
PubSubClient     mqttClient(wifiClient);
FirebaseData     fbData;
FirebaseAuth     fbAuth;
FirebaseConfig   fbConfig;

// ============================================================
// Cihaz Kimliği
// ============================================================
String deviceID;   // Örn: "A4B1C9"

// ============================================================
// Durum Değişkenleri
// ============================================================
float  batteryVoltage   = 0.0;
int    batteryPercent   = 0;
bool   wifiConnected    = false;
bool   mqttConnected    = false;
bool   firebaseOK       = false;
unsigned long bootTime  = 0;

// ============================================================
// Yardımcı: Cihaz ID Üretimi
// ============================================================
String getDeviceID() {
  uint8_t mac[6];
  WiFi.macAddress(mac);
  char buf[7];
  snprintf(buf, sizeof(buf), "%02X%02X%02X", mac[3], mac[4], mac[5]);
  return String(buf);
}

// ============================================================
// EEPROM Okuma / Yazma
// ============================================================
bool loadConfig() {
  EEPROM.begin(EEPROM_SIZE);
  uint8_t magic = EEPROM.read(EEPROM_MAGIC_ADDR);
  if (magic != EEPROM_MAGIC) {
    Serial.println("[EEPROM] Config bulunamadı, varsayılan değerler kullanılıyor.");
    EEPROM.end();
    return false;
  }
  EEPROM.get(EEPROM_CONFIG_ADDR, config);
  EEPROM.end();
  Serial.println("[EEPROM] Config yüklendi.");
  return true;
}

void saveConfig() {
  EEPROM.begin(EEPROM_SIZE);
  EEPROM.write(EEPROM_MAGIC_ADDR, EEPROM_MAGIC);
  EEPROM.put(EEPROM_CONFIG_ADDR, config);
  EEPROM.commit();
  EEPROM.end();
  Serial.println("[EEPROM] Config kaydedildi.");
}

// ============================================================
// Pil Ölçümü
// ============================================================
void measureBattery() {
  // NodeMCU ADC: 0–1V → 0–1023 (3.3V referanslı, bölücü ile)
  int raw = analogRead(ADC_PIN);
  batteryVoltage  = (raw / 1023.0) * 1.0 * config.voltage_multiplier;

  // Li-ion: 3.0V = %0, 4.2V = %100
  batteryPercent  = constrain((int)((batteryVoltage - 3.0) / 1.2 * 100.0), 0, 100);

  Serial.printf("[BAT] Ham: %d  Voltaj: %.2fV  Yüzde: %d%%\n",
                raw, batteryVoltage, batteryPercent);
}

// ============================================================
// WiFi Bağlantısı
// ============================================================
bool connectWiFi() {
  if (strlen(config.wifi_ssid) == 0) return false;

  Serial.printf("[WiFi] Bağlanılıyor: %s\n", config.wifi_ssid);
  WiFi.mode(WIFI_AP_STA);
  WiFi.begin(config.wifi_ssid, config.wifi_pass);

  unsigned long t = millis();
  while (WiFi.status() != WL_CONNECTED) {
    if (millis() - t > WIFI_TIMEOUT_MS) {
      Serial.println("[WiFi] Timeout! Bağlanamadı.");
      return false;
    }
    delay(200);
    Serial.print(".");
  }
  Serial.printf("\n[WiFi] Bağlandı: %s\n", WiFi.localIP().toString().c_str());
  return true;
}

// ============================================================
// MQTT – LWT ile Bağlantı
// ============================================================
String mqttTopicStatus;
String mqttTopicBattery;
String mqttTopicLWT;

bool connectMQTT() {
  if (strlen(config.mqtt_host) == 0) return false;

  mqttTopicStatus  = "sensors/" + deviceID + "/status";
  mqttTopicBattery = "sensors/" + deviceID + "/battery";
  mqttTopicLWT     = "sensors/" + deviceID + "/lwt";

  mqttClient.setServer(config.mqtt_host, config.mqtt_port);
  mqttClient.setKeepAlive(60);

  // LWT: Bağlantı koparsa broker "closed" yayınlar
  StaticJsonDocument<128> lwtDoc;
  lwtDoc["status"]   = "closed";
  lwtDoc["deviceId"] = deviceID;
  char lwtBuf[128];
  serializeJson(lwtDoc, lwtBuf);

  Serial.printf("[MQTT] Broker: %s:%d\n", config.mqtt_host, config.mqtt_port);

  unsigned long t = millis();
  while (!mqttClient.connected()) {
    if (millis() - t > MQTT_TIMEOUT_MS) {
      Serial.println("[MQTT] Timeout!");
      return false;
    }

    bool ok = (strlen(config.mqtt_user) > 0)
      ? mqttClient.connect(
          deviceID.c_str(),
          config.mqtt_user, config.mqtt_pass,
          mqttTopicLWT.c_str(), 1, true, lwtBuf)
      : mqttClient.connect(
          deviceID.c_str(),
          nullptr, nullptr,
          mqttTopicLWT.c_str(), 1, true, lwtBuf);

    if (!ok) {
      Serial.printf("[MQTT] Bağlantı hatası: %d\n", mqttClient.state());
      delay(500);
    }
  }

  Serial.println("[MQTT] Bağlandı.");
  return true;
}

void publishMQTT() {
  if (!mqttClient.connected()) return;

  // Durum: open
  StaticJsonDocument<128> statusDoc;
  statusDoc["status"]   = "open";
  statusDoc["deviceId"] = deviceID;
  statusDoc["battery"]  = batteryPercent;
  statusDoc["voltage"]  = batteryVoltage;
  char statusBuf[128];
  serializeJson(statusDoc, statusBuf);
  mqttClient.publish(mqttTopicStatus.c_str(), statusBuf, true);

  // Pil
  StaticJsonDocument<64> batDoc;
  batDoc["percent"] = batteryPercent;
  batDoc["voltage"] = batteryVoltage;
  char batBuf[64];
  serializeJson(batDoc, batBuf);
  mqttClient.publish(mqttTopicBattery.c_str(), batBuf, true);

  mqttClient.loop();
  Serial.println("[MQTT] Veriler yayınlandı.");
}

// ============================================================
// Firebase Realtime Database
// ============================================================
bool connectFirebase() {
  if (strlen(config.fb_host) == 0 || strlen(config.fb_api_key) == 0) return false;

  fbConfig.host    = config.fb_host;
  fbConfig.api_key = config.fb_api_key;

  Firebase.begin(&fbConfig, &fbAuth);
  Firebase.reconnectWiFi(true);

  unsigned long t = millis();
  while (!Firebase.ready()) {
    if (millis() - t > FIREBASE_TIMEOUT_MS) {
      Serial.println("[Firebase] Timeout!");
      return false;
    }
    delay(200);
  }
  Serial.println("[Firebase] Hazır.");
  return true;
}

void pushFirebase() {
  if (!Firebase.ready()) return;

  String basePath = "/sensors/" + deviceID;

  // Unix timestamp (NTP ile)
  configTime(3 * 3600, 0, "pool.ntp.org", "time.nist.gov");
  time_t now = time(nullptr);
  unsigned long ts = (now > 1000000000UL) ? (unsigned long)now : 0;

  FirebaseJson json;
  json.set("status",       "open");
  json.set("batteryPct",   batteryPercent);
  json.set("voltage",      batteryVoltage);
  json.set("timestamp",    (int)ts);
  json.set("deviceId",     deviceID.c_str());
  json.set("lastBoot",     (int)bootTime);

  if (Firebase.updateNode(fbData, basePath.c_str(), json)) {
    Serial.println("[Firebase] Veriler güncellendi.");
    firebaseOK = true;
  } else {
    Serial.printf("[Firebase] Hata: %s\n", fbData.errorReason().c_str());
  }
}

// ============================================================
// AP Modu & Web Sunucu (Kurulum Arayüzü)
// ============================================================
void startAPMode() {
  String apSSID = AP_SSID_PREFIX + deviceID;
  WiFi.softAPConfig(AP_IP, AP_IP, AP_SUBNET);
  WiFi.softAP(apSSID.c_str(), AP_PASS);
  Serial.printf("[AP] SSID: %s  IP: %s\n",
                apSSID.c_str(),
                WiFi.softAPIP().toString().c_str());
}

// HTML sayfası – Tek sayfa kurulum formu
void handleRoot() {
  String html = R"rawhtml(
<!DOCTYPE html><html lang="tr">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>FailsMakes Sensör Kurulum</title>
<style>
  *{box-sizing:border-box;margin:0;padding:0}
  body{font-family:'Segoe UI',sans-serif;background:#0f1117;color:#e0e0e0;min-height:100vh;display:flex;align-items:center;justify-content:center}
  .card{background:#1a1d27;border:1px solid #2d3148;border-radius:16px;padding:32px;width:100%;max-width:440px;box-shadow:0 8px 32px #0008}
  h1{font-size:1.3rem;font-weight:700;color:#7ee8a2;margin-bottom:4px}
  .sub{font-size:.8rem;color:#888;margin-bottom:24px}
  .chip{display:inline-block;background:#1f2937;border:1px solid #374151;border-radius:8px;padding:4px 12px;font-size:.75rem;color:#60a5fa;margin-bottom:24px;font-family:monospace}
  .section{margin-bottom:20px}
  .section-title{font-size:.7rem;font-weight:600;letter-spacing:.08em;text-transform:uppercase;color:#6b7280;margin-bottom:10px;display:flex;align-items:center;gap:8px}
  .section-title::after{content:'';flex:1;height:1px;background:#2d3148}
  label{display:block;font-size:.8rem;color:#9ca3af;margin-bottom:4px}
  input,select{width:100%;background:#0f1117;border:1px solid #374151;border-radius:8px;color:#e0e0e0;padding:9px 12px;font-size:.85rem;margin-bottom:12px;outline:none;transition:border .2s}
  input:focus,select:focus{border-color:#7ee8a2}
  .row{display:grid;grid-template-columns:1fr 80px;gap:8px}
  button{width:100%;background:linear-gradient(135deg,#7ee8a2,#3ecf8e);color:#000;font-weight:700;border:none;border-radius:10px;padding:12px;font-size:.9rem;cursor:pointer;margin-top:8px;transition:opacity .2s}
  button:hover{opacity:.85}
  #scanBtn{background:#1f2937;color:#7ee8a2;border:1px solid #374151;margin-bottom:12px;font-weight:600}
  #status{margin-top:16px;padding:10px 14px;border-radius:8px;font-size:.8rem;display:none}
  .ok{background:#052e16;border:1px solid #166534;color:#86efac}
  .err{background:#2d0a0a;border:1px solid #7f1d1d;color:#fca5a5}
  .info{background:#1e1b4b;border:1px solid #3730a3;color:#a5b4fc}
</style>
</head>
<body>
<div class="card">
  <h1>FailsMakes Sensör</h1>
  <p class="sub">Akıllı Pencere Sensörü — Kurulum</p>
  <div class="chip" id="chipId">ID: ...</div>

  <div class="section">
    <div class="section-title">WiFi Ağı</div>
    <label>Yakındaki Ağlar</label>
    <button type="button" id="scanBtn" onclick="scanWifi()">📡 Ağları Tara</button>
    <select id="ssid" onchange="document.getElementById('ssidManual').value=this.value">
      <option value="">— Ağ seçin —</option>
    </select>
    <label>SSID (Manuel)</label>
    <input id="ssidManual" type="text" placeholder="Ağ adı">
    <label>WiFi Şifresi</label>
    <input id="wifiPass" type="password" placeholder="••••••••">
  </div>

  <div class="section">
    <div class="section-title">MQTT Broker</div>
    <label>Broker Adresi</label>
    <input id="mqttHost" type="text" placeholder="broker.example.com">
    <div class="row">
      <div>
        <label>Port</label>
        <input id="mqttPort" type="number" value="1883" placeholder="1883">
      </div>
      <div></div>
    </div>
    <label>Kullanıcı Adı (opsiyonel)</label>
    <input id="mqttUser" type="text" placeholder="mqtt_user">
    <label>Şifre (opsiyonel)</label>
    <input id="mqttPass" type="password" placeholder="••••••••">
  </div>

  <div class="section">
    <div class="section-title">Firebase</div>
    <label>Database Host</label>
    <input id="fbHost" type="text" placeholder="project-id.firebaseio.com">
    <label>API Key</label>
    <input id="fbKey" type="text" placeholder="AIzaSy...">
  </div>

  <div class="section">
    <div class="section-title">Kalibrasyon</div>
    <label>Voltaj Çarpanı (varsayılan: 4.2)</label>
    <input id="voltMult" type="number" step="0.01" value="4.2" placeholder="4.20">
  </div>

  <button onclick="saveConfig()">💾 Kaydet &amp; Bağlantıyı Test Et</button>
  <div id="status"></div>
</div>

<script>
fetch('/info').then(r=>r.json()).then(d=>{
  document.getElementById('chipId').textContent='ID: '+d.id+' | '+d.mac;
  document.getElementById('ssidManual').value=d.ssid||'';
  document.getElementById('mqttHost').value=d.mqtt_host||'';
  document.getElementById('mqttPort').value=d.mqtt_port||1883;
  document.getElementById('mqttUser').value=d.mqtt_user||'';
  document.getElementById('fbHost').value=d.fb_host||'';
  document.getElementById('fbKey').value=d.fb_key||'';
  document.getElementById('voltMult').value=d.volt_mult||4.2;
});

function setStatus(msg,cls){
  const el=document.getElementById('status');
  el.textContent=msg; el.className=cls; el.style.display='block';
}

function scanWifi(){
  setStatus('Taranıyor...','info');
  document.getElementById('scanBtn').textContent='⏳ Taranıyor...';
  fetch('/scan').then(r=>r.json()).then(d=>{
    const sel=document.getElementById('ssid');
    sel.innerHTML='<option value="">— Ağ seçin —</option>';
    d.networks.sort((a,b)=>b.rssi-a.rssi).forEach(n=>{
      const opt=document.createElement('option');
      opt.value=n.ssid;
      opt.textContent=n.ssid+' ('+n.rssi+'dBm'+(n.enc?' 🔒':'')+')';
      sel.appendChild(opt);
    });
    document.getElementById('scanBtn').textContent='📡 Ağları Tara';
    setStatus(d.networks.length+' ağ bulundu.','info');
  }).catch(()=>{
    document.getElementById('scanBtn').textContent='📡 Ağları Tara';
    setStatus('Tarama başarısız.','err');
  });
}

function saveConfig(){
  const ssid=document.getElementById('ssidManual').value.trim()||document.getElementById('ssid').value;
  const body={
    ssid, wifi_pass:document.getElementById('wifiPass').value,
    mqtt_host:document.getElementById('mqttHost').value.trim(),
    mqtt_port:parseInt(document.getElementById('mqttPort').value)||1883,
    mqtt_user:document.getElementById('mqttUser').value.trim(),
    mqtt_pass:document.getElementById('mqttPass').value,
    fb_host:document.getElementById('fbHost').value.trim(),
    fb_key:document.getElementById('fbKey').value.trim(),
    volt_mult:parseFloat(document.getElementById('voltMult').value)||4.2
  };
  if(!ssid){setStatus('SSID boş olamaz.','err');return;}
  setStatus('Kaydediliyor ve test ediliyor...','info');
  fetch('/save',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)})
    .then(r=>r.json()).then(d=>{
      if(d.ok) setStatus('✅ Config kaydedildi! WiFi: '+d.wifi+' | MQTT: '+d.mqtt+' | Firebase: '+d.firebase,'ok');
      else setStatus('❌ Hata: '+d.error,'err');
    }).catch(()=>setStatus('❌ Sunucu hatası.','err'));
}
</script>
</body></html>
)rawhtml";
  webServer.send(200, "text/html", html);
}

void handleInfo() {
  StaticJsonDocument<256> doc;
  doc["id"]        = deviceID;
  doc["mac"]       = WiFi.macAddress();
  doc["ssid"]      = config.wifi_ssid;
  doc["mqtt_host"] = config.mqtt_host;
  doc["mqtt_port"] = config.mqtt_port;
  doc["mqtt_user"] = config.mqtt_user;
  doc["fb_host"]   = config.fb_host;
  doc["fb_key"]    = config.fb_api_key;
  doc["volt_mult"] = config.voltage_multiplier;
  String out;
  serializeJson(doc, out);
  webServer.send(200, "application/json", out);
}

void handleScan() {
  int n = WiFi.scanNetworks();
  StaticJsonDocument<1024> doc;
  JsonArray arr = doc.createNestedArray("networks");
  for (int i = 0; i < n && i < 20; i++) {
    JsonObject o = arr.createNestedObject();
    o["ssid"] = WiFi.SSID(i);
    o["rssi"] = WiFi.RSSI(i);
    o["enc"]  = (WiFi.encryptionType(i) != ENC_TYPE_NONE);
  }
  String out;
  serializeJson(doc, out);
  webServer.send(200, "application/json", out);
}

void handleSave() {
  if (!webServer.hasArg("plain")) {
    webServer.send(400, "application/json", "{\"ok\":false,\"error\":\"body yok\"}");
    return;
  }

  StaticJsonDocument<512> doc;
  DeserializationError err = deserializeJson(doc, webServer.arg("plain"));
  if (err) {
    webServer.send(400, "application/json", "{\"ok\":false,\"error\":\"JSON hatalı\"}");
    return;
  }

  strlcpy(config.wifi_ssid,  doc["ssid"]      | "", sizeof(config.wifi_ssid));
  strlcpy(config.wifi_pass,  doc["wifi_pass"]  | "", sizeof(config.wifi_pass));
  strlcpy(config.mqtt_host,  doc["mqtt_host"]  | "", sizeof(config.mqtt_host));
  config.mqtt_port = doc["mqtt_port"] | 1883;
  strlcpy(config.mqtt_user,  doc["mqtt_user"]  | "", sizeof(config.mqtt_user));
  strlcpy(config.mqtt_pass,  doc["mqtt_pass"]  | "", sizeof(config.mqtt_pass));
  strlcpy(config.fb_host,    doc["fb_host"]    | "", sizeof(config.fb_host));
  strlcpy(config.fb_api_key, doc["fb_key"]     | "", sizeof(config.fb_api_key));
  config.voltage_multiplier = doc["volt_mult"] | 4.2f;

  saveConfig();

  // Hızlı bağlantı testi
  String wifiStatus    = "test edilmedi";
  String mqttStatus    = "test edilmedi";
  String firebaseStatus= "test edilmedi";

  WiFi.mode(WIFI_AP_STA);
  WiFi.begin(config.wifi_ssid, config.wifi_pass);
  unsigned long t = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - t < 8000) delay(200);

  if (WiFi.status() == WL_CONNECTED) {
    wifiStatus = "✅ " + WiFi.localIP().toString();

    // MQTT test
    PubSubClient testMQTT(wifiClient);
    testMQTT.setServer(config.mqtt_host, config.mqtt_port);
    unsigned long tm = millis();
    while (!testMQTT.connected() && millis() - tm < 5000) {
      testMQTT.connect(deviceID.c_str(), config.mqtt_user, config.mqtt_pass);
      delay(300);
    }
    mqttStatus = testMQTT.connected() ? "✅ Bağlı" : "❌ Bağlanamadı";
    if (testMQTT.connected()) testMQTT.disconnect();

    // Firebase kısa test (host ping)
    firebaseStatus = (strlen(config.fb_host) > 4) ? "⚠️ Manuel test gerekli" : "❌ Host boş";
  } else {
    wifiStatus = "❌ Bağlanamadı";
  }

  StaticJsonDocument<256> resp;
  resp["ok"]       = true;
  resp["wifi"]     = wifiStatus;
  resp["mqtt"]     = mqttStatus;
  resp["firebase"] = firebaseStatus;
  String out;
  serializeJson(resp, out);
  webServer.send(200, "application/json", out);
}

// ============================================================
// Setup
// ============================================================
void setup() {
  Serial.begin(115200);
  delay(100);
  Serial.println("\n\n=== FailsMakes Pencere Sensörü ===");

  bootTime = millis();

  // Cihaz ID
  deviceID = getDeviceID();
  Serial.printf("[ID] Cihaz Kimliği: %s\n", deviceID.c_str());

  // Config yükle
  bool hasConfig = loadConfig();
  if (!hasConfig || config.voltage_multiplier < 0.1f) {
    config.voltage_multiplier = 4.2f;
    config.mqtt_port = 1883;
  }

  // Pil ölçümü (WiFi öncesi)
  measureBattery();

  // AP Modunu başlat (kurulum için her zaman açık)
  WiFi.mode(WIFI_AP_STA);
  startAPMode();

  // Web sunucu rotaları
  webServer.on("/",     handleRoot);
  webServer.on("/info", handleInfo);
  webServer.on("/scan", handleScan);
  webServer.on("/save", HTTP_POST, handleSave);
  webServer.begin();
  Serial.println("[Web] Sunucu başlatıldı.");

  // WiFi bağlantısı
  if (hasConfig && strlen(config.wifi_ssid) > 0) {
    wifiConnected = connectWiFi();
  } else {
    Serial.println("[INFO] Config yok, sadece AP modu aktif.");
  }

  // Veri gönderimi (WiFi bağlıysa)
  if (wifiConnected) {
    // MQTT
    mqttConnected = connectMQTT();
    if (mqttConnected) publishMQTT();

    // Firebase
    firebaseOK = connectFirebase();
    if (firebaseOK) pushFirebase();
  }

  Serial.printf("[BOOT] WiFi:%s MQTT:%s Firebase:%s\n",
    wifiConnected  ? "OK" : "FAIL",
    mqttConnected  ? "OK" : "FAIL",
    firebaseOK     ? "OK" : "FAIL");

  Serial.printf("[INFO] %lu ms boyunca uyanık, sonra deep sleep.\n",
    AWAKE_DURATION_MS);
}

// ============================================================
// Loop – non-blocking, millis tabanlı
// ============================================================
void loop() {
  webServer.handleClient();
  if (mqttClient.connected()) mqttClient.loop();

  unsigned long elapsed = millis() - bootTime;

  // 180 saniye sonunda deep sleep
  if (elapsed >= AWAKE_DURATION_MS) {
    Serial.println("[SLEEP] Deep sleep başlıyor (3600 saniye)...");
    if (mqttClient.connected()) {
      // MQTT bağlantısını temizle (LWT tetiklenmesin, zaten "open" yayınlandı)
      mqttClient.disconnect();
      delay(50);
    }
    WiFi.disconnect(true);
    delay(100);
    ESP.deepSleep(DEEP_SLEEP_US);
    // Bu satıra asla ulaşılmaz
  }
}
