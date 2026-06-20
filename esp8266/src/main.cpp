/**
 * ============================================================
 * Fails&Makes Hibrit Akıllı Pencere Sensörü - Firmware V11
 * ============================================================
 * Donanım : NodeMCU V3 (ESP8266)
 * Güç     : Li-ion 3.7V–4.2V, Reed Switch ana besleme hattında
 * İletişim: WiFi → MQTT (LWT) + Firebase Realtime Database
 * Uyku    : 3600 sn Deep Sleep (D0 → RST bağlı olmalı)
 * Güvenlik: Firebase token web arayüzünden girilir, EEPROM'a kaydedilir
 * ============================================================
 */

#include <Arduino.h>
#include <ESP8266WiFi.h>
#include <ESP8266WebServer.h>
#include <ESP8266mDNS.h>
#include <PubSubClient.h>
#include <FirebaseESP8266.h>
#include <ArduinoJson.h>
#include <EEPROM.h>
#include <time.h>

// ============================================================
// EEPROM Yapısı
// ============================================================
#define EEPROM_SIZE        704
#define EEPROM_MAGIC       0xAD   // Versiyon değiştiğinde magic'i güncelle
#define EEPROM_MAGIC_ADDR  0
#define EEPROM_CONFIG_ADDR 1

struct DeviceConfig {
  char wifi_ssid[64];
  char wifi_pass[64];
  char mqtt_host[64];
  int  mqtt_port;
  char mqtt_user[32];
  char mqtt_pass[32];
  char fb_host[128];
  char fb_api_key[64];
  char fb_token[64];
  char device_name[40];       // ← Kullanıcı dostu cihaz adı (YENİ) — örn: "Dış Kapı"
  float voltage_multiplier;
};

DeviceConfig config;

#define DEFAULT_DEVICE_NAME "FailsMakes Sensör"

// ============================================================
// Sabitler & Pin Tanımları
// ============================================================
#define AWAKE_DURATION_MS   180000UL
#define DEEP_SLEEP_US       3600e6
#define WIFI_TIMEOUT_MS     30000UL
#define MQTT_TIMEOUT_MS     10000UL
#define FIREBASE_TIMEOUT_MS 10000UL
#define ADC_PIN             A0

#define AP_SSID_PREFIX      "FailsMakes-MagSensor-"
#define AP_PASS             "12345678"
#define AP_IP               IPAddress(192,168,4,1)
#define AP_SUBNET           IPAddress(255,255,255,0)
#define MDNS_HOSTNAME_PREFIX "failsmakes-magsensor-"   // → http://failsmakes-magsensor-XXXX.local

// ============================================================
// Küresel Nesneler
// ============================================================
ESP8266WebServer webServer(80);
WiFiClient       wifiClient;
PubSubClient     mqttClient(wifiClient);
FirebaseData     fbData;
FirebaseAuth     fbAuth;
FirebaseConfig   fbConfig;

String deviceID;
String mdnsHostname;   // örn: "failsmakes-magsensor-a4b1c9"

float  batteryVoltage  = 0.0;
int    batteryPercent  = 0;
bool   wifiConnected   = false;
bool   mqttConnected   = false;
bool   firebaseOK      = false;
bool   apActive        = false;   // AP modu hâlâ açık mı?
bool   mdnsActive      = false;
unsigned long bootTime = 0;

// ============================================================
// Cihaz ID
// ============================================================
String getDeviceID() {
  uint8_t mac[6];
  WiFi.macAddress(mac);
  char buf[7];
  snprintf(buf, sizeof(buf), "%02X%02X%02X", mac[3], mac[4], mac[5]);
  return String(buf);
}

// ============================================================
// EEPROM
// ============================================================
bool loadConfig() {
  EEPROM.begin(EEPROM_SIZE);
  uint8_t magic = EEPROM.read(EEPROM_MAGIC_ADDR);
  if (magic != EEPROM_MAGIC) {
    Serial.println("[EEPROM] Config bulunamadı.");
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
  int raw = analogRead(ADC_PIN);
  batteryVoltage = (raw / 1023.0) * 1.0 * config.voltage_multiplier;
  batteryPercent = constrain((int)((batteryVoltage - 3.0) / 1.2 * 100.0), 0, 100);
  Serial.printf("[BAT] Ham: %d  Voltaj: %.2fV  Yüzde: %d%%\n",
                raw, batteryVoltage, batteryPercent);
}

// ============================================================
// WiFi
// ============================================================
bool connectWiFi() {
  if (strlen(config.wifi_ssid) == 0) return false;
  Serial.printf("[WiFi] Bağlanılıyor: %s\n", config.wifi_ssid);
  WiFi.mode(WIFI_AP_STA);
  WiFi.begin(config.wifi_ssid, config.wifi_pass);
  unsigned long t = millis();
  while (WiFi.status() != WL_CONNECTED) {
    if (millis() - t > WIFI_TIMEOUT_MS) {
      Serial.println("[WiFi] Timeout!");
      return false;
    }
    delay(200);
    Serial.print(".");
  }
  Serial.printf("\n[WiFi] Bağlandı: %s\n", WiFi.localIP().toString().c_str());
  return true;
}

// ============================================================
// MQTT – LWT ile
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

  StaticJsonDocument<128> lwtDoc;
  lwtDoc["status"]   = "closed";
  lwtDoc["deviceId"] = deviceID;
  char lwtBuf[128];
  serializeJson(lwtDoc, lwtBuf);

  Serial.printf("[MQTT] Broker: %s:%d\n", config.mqtt_host, config.mqtt_port);
  unsigned long t = millis();
  while (!mqttClient.connected()) {
    if (millis() - t > MQTT_TIMEOUT_MS) { Serial.println("[MQTT] Timeout!"); return false; }
    bool ok = (strlen(config.mqtt_user) > 0)
      ? mqttClient.connect(deviceID.c_str(), config.mqtt_user, config.mqtt_pass,
                           mqttTopicLWT.c_str(), 1, true, lwtBuf)
      : mqttClient.connect(deviceID.c_str(), nullptr, nullptr,
                           mqttTopicLWT.c_str(), 1, true, lwtBuf);
    if (!ok) { Serial.printf("[MQTT] Hata: %d\n", mqttClient.state()); delay(500); }
  }
  Serial.println("[MQTT] Bağlandı.");
  return true;
}

void publishMQTT() {
  if (!mqttClient.connected()) return;
  StaticJsonDocument<192> statusDoc;
  statusDoc["status"]     = "open";
  statusDoc["deviceId"]   = deviceID;
  statusDoc["deviceName"] = config.device_name;
  statusDoc["battery"]    = batteryPercent;
  statusDoc["voltage"]    = batteryVoltage;
  char statusBuf[192];
  serializeJson(statusDoc, statusBuf);
  mqttClient.publish(mqttTopicStatus.c_str(), statusBuf, true);

  StaticJsonDocument<64> batDoc;
  batDoc["percent"] = batteryPercent;
  batDoc["voltage"] = batteryVoltage;
  char batBuf[64];
  serializeJson(batDoc, batBuf);
  mqttClient.publish(mqttTopicBattery.c_str(), batBuf, true);
  mqttClient.loop();
  Serial.println("[MQTT] Yayınlandı.");
}

// ============================================================
// Firebase – Token, veri yolunun bir parçası olarak kullanılır
// ============================================================
// Not: Bu kütüphane versiyonunda custom claims (auth.token.claims)
// yalnızca Service Account (Admin) kimlik doğrulamasıyla çalışıyor.
// Basit api_key tabanlı bağlantıda claim eklenemediği için,
// güvenlik token'ı path'in parçası yapılır: /sensors/{deviceId}/{token}/...
// Token'ı bilmeyen biri bu path'i tahmin edemez; Firebase kuralı
// '.read'/'​.write' izinlerini bu path derinliğinde herkese açık tutar,
// ama path'in kendisi gizli bir anahtar gibi davranır.
bool connectFirebase() {
  if (strlen(config.fb_host) == 0 || strlen(config.fb_api_key) == 0) return false;
  if (strlen(config.fb_token) == 0) {
    Serial.println("[Firebase] Token tanımlı değil, bağlantı atlanıyor.");
    return false;
  }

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

  // Token, path'in bir parçası: /sensors/{deviceId}/{fb_token}/
  String basePath = "/sensors/" + deviceID + "/" + String(config.fb_token);

  configTime(3 * 3600, 0, "pool.ntp.org", "time.nist.gov");
  time_t now = time(nullptr);
  unsigned long ts = (now > 1000000000UL) ? (unsigned long)now : 0;

  FirebaseJson json;
  json.set("status",     "open");
  json.set("batteryPct", batteryPercent);
  json.set("voltage",    batteryVoltage);
  json.set("timestamp",  (int)ts);
  json.set("deviceId",   deviceID.c_str());
  json.set("deviceName", config.device_name);
  json.set("lastBoot",   (int)bootTime);

  if (Firebase.updateNode(fbData, basePath.c_str(), json)) {
    Serial.println("[Firebase] Veriler güncellendi.");
    firebaseOK = true;
  } else {
    Serial.printf("[Firebase] Hata: %s\n", fbData.errorReason().c_str());
  }
}

// ============================================================
// AP Modu
// ============================================================
void startAPMode() {
  String apSSID = AP_SSID_PREFIX + deviceID;
  WiFi.softAPConfig(AP_IP, AP_IP, AP_SUBNET);
  WiFi.softAP(apSSID.c_str(), AP_PASS);
  apActive = true;
  Serial.printf("[AP] SSID: %s  IP: %s\n",
                apSSID.c_str(), WiFi.softAPIP().toString().c_str());
}

void stopAPMode() {
  if (!apActive) return;
  WiFi.softAPdisconnect(true);
  WiFi.mode(WIFI_STA);   // Yalnızca istemci modunda kal
  apActive = false;
  Serial.println("[AP] Kapatıldı (WiFi'a bağlanıldığı için gerek kalmadı).");
}

// ============================================================
// mDNS — http://failsmakes-magsensor-XXXX.local üzerinden erişim
// ============================================================
void startMDNS() {
  mdnsHostname = String(MDNS_HOSTNAME_PREFIX) + deviceID;
  mdnsHostname.toLowerCase();

  if (MDNS.begin(mdnsHostname.c_str())) {
    MDNS.addService("http", "tcp", 80);
    mdnsActive = true;
    Serial.printf("[mDNS] Aktif: http://%s.local\n", mdnsHostname.c_str());
  } else {
    mdnsActive = false;
    Serial.println("[mDNS] Başlatılamadı.");
  }
}

// ============================================================
// Web Arayüzü
// ============================================================
void handleRoot() {
  String html = R"rawhtml(
<!DOCTYPE html><html lang="tr">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>FailsMakes Sensör Kurulum</title>
<style>
  *{box-sizing:border-box;margin:0;padding:0}
  body{font-family:'Segoe UI',sans-serif;background:#0f1117;color:#e0e0e0;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:16px}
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
  .hint{font-size:.72rem;color:#4b5563;margin-top:-8px;margin-bottom:12px}
  .token-wrap{position:relative}
  .token-wrap input{padding-right:40px}
  .token-eye{position:absolute;right:10px;top:50%;transform:translateY(-60%);background:none;border:none;color:#6b7280;cursor:pointer;font-size:1rem;padding:0;margin:0;width:auto}
  button{width:100%;background:linear-gradient(135deg,#7ee8a2,#3ecf8e);color:#000;font-weight:700;border:none;border-radius:10px;padding:12px;font-size:.9rem;cursor:pointer;margin-top:8px;transition:opacity .2s}
  button:hover{opacity:.85}
  #scanBtn{background:#1f2937;color:#7ee8a2;border:1px solid #374151;margin-bottom:12px;font-weight:600}
  #genBtn{background:#1f2937;color:#a78bfa;border:1px solid #374151;margin-bottom:0;font-weight:600;width:auto;padding:6px 14px;font-size:.8rem;border-radius:8px;margin-left:8px}
  .token-row{display:flex;align-items:flex-end;gap:0}
  .token-row>div{flex:1}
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
  <div class="chip" id="chipAddr" style="display:none">🌐 ...</div>

  <div class="section">
    <div class="section-title">Cihaz</div>
    <label>Cihaz Adı</label>
    <input id="deviceName" type="text" placeholder="Örn: Dış Kapı, Ön Balkon" maxlength="39">
    <p class="hint">Bu isim Android uygulamasında sensörü tanımanıza yardımcı olur.</p>
  </div>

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
    <label>Port</label>
    <input id="mqttPort" type="number" value="1883">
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
    <label>
      Güvenlik Token'ı
      <button type="button" id="genBtn" onclick="generateToken()">⚡ Oluştur</button>
    </label>
    <p class="hint">Android uygulamasındaki Ayarlar ekranına aynı token'ı girin.</p>
    <div class="token-wrap">
      <input id="fbToken" type="password" placeholder="Örn: FM_xK9mP2qR7vL4...">
      <button type="button" class="token-eye" onclick="toggleToken()">👁</button>
    </div>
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

  if(d.mdns_host){
    const addrEl=document.getElementById('chipAddr');
    const mode=d.ap_active ? '📡 AP modu' : '✅ WiFi ağına bağlı';
    addrEl.textContent='🌐 http://'+d.mdns_host+'  •  '+mode;
    addrEl.style.display='inline-block';
  }

  document.getElementById('deviceName').value=d.device_name||'FailsMakes Sensör';
  document.getElementById('ssidManual').value=d.ssid||'';
  document.getElementById('mqttHost').value=d.mqtt_host||'';
  document.getElementById('mqttPort').value=d.mqtt_port||1883;
  document.getElementById('mqttUser').value=d.mqtt_user||'';
  document.getElementById('fbHost').value=d.fb_host||'';
  document.getElementById('fbKey').value=d.fb_key||'';
  document.getElementById('fbToken').value=d.fb_token||'';
  document.getElementById('voltMult').value=d.volt_mult||4.2;
});

function setStatus(msg,cls){
  const el=document.getElementById('status');
  el.textContent=msg; el.className=cls; el.style.display='block';
}

function toggleToken(){
  const inp=document.getElementById('fbToken');
  inp.type=(inp.type==='password')?'text':'password';
}

function generateToken(){
  const chars='ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
  let token='FM_';
  for(let i=0;i<24;i++) token+=chars.charAt(Math.floor(Math.random()*chars.length));
  document.getElementById('fbToken').value=token;
  document.getElementById('fbToken').type='text';
  setStatus('Token oluşturuldu. Android uygulamasına da aynı değeri girin.','info');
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
  const token=document.getElementById('fbToken').value.trim();
  const deviceName=document.getElementById('deviceName').value.trim()||'FailsMakes Sensör';
  if(!ssid){setStatus('SSID boş olamaz.','err');return;}
  if(!token){setStatus('Güvenlik token\'ı boş olamaz.','err');return;}
  const body={
    device_name:deviceName,
    ssid, wifi_pass:document.getElementById('wifiPass').value,
    mqtt_host:document.getElementById('mqttHost').value.trim(),
    mqtt_port:parseInt(document.getElementById('mqttPort').value)||1883,
    mqtt_user:document.getElementById('mqttUser').value.trim(),
    mqtt_pass:document.getElementById('mqttPass').value,
    fb_host:document.getElementById('fbHost').value.trim(),
    fb_key:document.getElementById('fbKey').value.trim(),
    fb_token:token,
    volt_mult:parseFloat(document.getElementById('voltMult').value)||4.2
  };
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
  StaticJsonDocument<448> doc;
  doc["id"]          = deviceID;
  doc["mac"]         = WiFi.macAddress();
  doc["device_name"] = config.device_name;
  doc["ssid"]        = config.wifi_ssid;
  doc["mqtt_host"]   = config.mqtt_host;
  doc["mqtt_port"]   = config.mqtt_port;
  doc["mqtt_user"]   = config.mqtt_user;
  doc["fb_host"]     = config.fb_host;
  doc["fb_key"]      = config.fb_api_key;
  doc["fb_token"]    = config.fb_token;
  doc["volt_mult"]   = config.voltage_multiplier;
  doc["mdns_host"]   = mdnsActive ? (mdnsHostname + ".local") : "";
  doc["local_ip"]    = wifiConnected ? WiFi.localIP().toString() : "";
  doc["ap_active"]   = apActive;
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
  StaticJsonDocument<576> doc;
  if (deserializeJson(doc, webServer.arg("plain"))) {
    webServer.send(400, "application/json", "{\"ok\":false,\"error\":\"JSON hatalı\"}");
    return;
  }

  const char* incomingName = doc["device_name"] | "";
  if (strlen(incomingName) > 0) {
    strlcpy(config.device_name, incomingName, sizeof(config.device_name));
  } else {
    strlcpy(config.device_name, DEFAULT_DEVICE_NAME, sizeof(config.device_name));
  }

  strlcpy(config.wifi_ssid,  doc["ssid"]      | "", sizeof(config.wifi_ssid));
  strlcpy(config.wifi_pass,  doc["wifi_pass"]  | "", sizeof(config.wifi_pass));
  strlcpy(config.mqtt_host,  doc["mqtt_host"]  | "", sizeof(config.mqtt_host));
  config.mqtt_port = doc["mqtt_port"] | 1883;
  strlcpy(config.mqtt_user,  doc["mqtt_user"]  | "", sizeof(config.mqtt_user));
  strlcpy(config.mqtt_pass,  doc["mqtt_pass"]  | "", sizeof(config.mqtt_pass));
  strlcpy(config.fb_host,    doc["fb_host"]    | "", sizeof(config.fb_host));
  strlcpy(config.fb_api_key, doc["fb_key"]     | "", sizeof(config.fb_api_key));
  strlcpy(config.fb_token,   doc["fb_token"]   | "", sizeof(config.fb_token));
  config.voltage_multiplier = doc["volt_mult"] | 4.2f;

  saveConfig();

  String wifiStatus = "test edilmedi", mqttStatus = "test edilmedi", firebaseStatus = "test edilmedi";

  WiFi.mode(WIFI_AP_STA);
  WiFi.begin(config.wifi_ssid, config.wifi_pass);
  unsigned long t = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - t < 8000) delay(200);

  if (WiFi.status() == WL_CONNECTED) {
    wifiStatus = "✅ " + WiFi.localIP().toString();
    wifiConnected = true;   // global durumu da güncelle

    PubSubClient testMQTT(wifiClient);
    testMQTT.setServer(config.mqtt_host, config.mqtt_port);
    unsigned long tm = millis();
    while (!testMQTT.connected() && millis() - tm < 5000) {
      testMQTT.connect(deviceID.c_str(), config.mqtt_user, config.mqtt_pass);
      delay(300);
    }
    mqttStatus = testMQTT.connected() ? "✅ Bağlı" : "❌ Bağlanamadı";
    if (testMQTT.connected()) testMQTT.disconnect();
    firebaseStatus = (strlen(config.fb_host) > 4 && strlen(config.fb_token) > 0)
      ? "⚠️ Manuel test gerekli" : "❌ Host veya token boş";
  } else {
    wifiStatus = "❌ Bağlanamadı";
  }

  StaticJsonDocument<256> resp;
  resp["ok"] = true; resp["wifi"] = wifiStatus;
  resp["mqtt"] = mqttStatus; resp["firebase"] = firebaseStatus;
  String out; serializeJson(resp, out);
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
  deviceID = getDeviceID();
  Serial.printf("[ID] %s\n", deviceID.c_str());

  bool hasConfig = loadConfig();
  if (!hasConfig || config.voltage_multiplier < 0.1f) {
    config.voltage_multiplier = 4.2f;
    config.mqtt_port = 1883;
  }
  if (!hasConfig || strlen(config.device_name) == 0) {
    strlcpy(config.device_name, DEFAULT_DEVICE_NAME, sizeof(config.device_name));
  }

  measureBattery();
  WiFi.mode(WIFI_AP_STA);
  startAPMode();

  webServer.on("/",     handleRoot);
  webServer.on("/info", handleInfo);
  webServer.on("/scan", handleScan);
  webServer.on("/save", HTTP_POST, handleSave);
  webServer.begin();
  Serial.println("[Web] Sunucu başlatıldı.");

  if (hasConfig && strlen(config.wifi_ssid) > 0) {
    wifiConnected = connectWiFi();
  }

  // WiFi ağına bağlanıldıysa: AP'ye artık gerek yok, kapat.
  // Bağlanılamadıysa AP açık kalır — kurulum sayfasına erişim için.
  if (wifiConnected) {
    stopAPMode();
  }

  // mDNS — hem AP modunda hem STA modunda çalışır.
  // AP açıkken: http://failsmakes-magsensor-XXXX.local (AP istemcileri için)
  // WiFi'a bağlıyken: aynı adres artık ev ağı üzerinden de erişilebilir
  startMDNS();

  if (wifiConnected) {
    mqttConnected = connectMQTT();
    if (mqttConnected) publishMQTT();
    firebaseOK = connectFirebase();
    if (firebaseOK) pushFirebase();
  }

  Serial.printf("[BOOT] WiFi:%s MQTT:%s Firebase:%s AP:%s mDNS:%s\n",
    wifiConnected ? "OK":"FAIL",
    mqttConnected ? "OK":"FAIL",
    firebaseOK    ? "OK":"FAIL",
    apActive      ? "AÇIK":"KAPALI",
    mdnsActive    ? "OK":"FAIL");

  if (wifiConnected) {
    Serial.printf("[ERİŞİM] http://%s.local  veya  http://%s\n",
      mdnsHostname.c_str(), WiFi.localIP().toString().c_str());
  } else {
    Serial.printf("[ERİŞİM] AP modu: http://%s.local  veya  http://%s\n",
      mdnsHostname.c_str(), AP_IP.toString().c_str());
  }
}

// ============================================================
// Loop
// ============================================================
void loop() {
  webServer.handleClient();
  if (mdnsActive) MDNS.update();
  if (mqttClient.connected()) mqttClient.loop();

  if (millis() - bootTime >= AWAKE_DURATION_MS) {
    Serial.println("[SLEEP] Deep sleep başlıyor...");
    if (mqttClient.connected()) { mqttClient.disconnect(); delay(50); }
    WiFi.disconnect(true);
    delay(100);
    ESP.deepSleep(DEEP_SLEEP_US);
  }
}
