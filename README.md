# FurkanileMatematik

Özel ders öğrencilerinin takıldıkları soruları fotoğrafla öğretmenlerine gönderdiği, öğretmenin çözümü aynı yerden yazdığı uygulama.

**Teknoloji:** Java 17 · Spring Boot 4 · PostgreSQL · Thymeleaf · Flyway

## İlk kurulum (bir kez)

1. Veritabanını oluştur. `veritabani/kurulum.sql` dosyasını `postgres` kullanıcısıyla çalıştır:
   - **pgAdmin:** Sunucuya sağ tık → *Query Tool* → dosyayı aç → ▶ Çalıştır
   - **Terminal:** `& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -f veritabani\kurulum.sql`
2. Tablolar uygulama ilk açıldığında otomatik oluşturulur (Flyway).

## Çalıştırma

- **IntelliJ:** `FurkanileMatematikApplication` sınıfını aç → ▶ Run
- **Terminal:** `.\mvnw.cmd spring-boot:run`

Tarayıcıda http://localhost:8080 adresini aç.

> **İlk kayıt olan öğretmen hesabı yönetici olur.** Sonra kayıt olan öğretmenleri *Yönetim* sayfasından onaylarsın.

### Telefondan denemek

Telefon ve bilgisayar aynı Wi-Fi'ye bağlıysa telefonda `http://<bilgisayarın-IP-adresi>:8080` adresini aç
(IP adresi için PowerShell'de `ipconfig` → *IPv4 Address*). Windows Güvenlik Duvarı izin isterse *Özel ağ* için izin ver.

## Nasıl çalışır?

1. Öğretmen *Öğrencilerim* sayfasındaki davet linkini öğrencisine gönderir.
2. Öğrenci linkle kayıt olur ve otomatik olarak öğretmene bağlanır.
3. Öğrenci sorunun fotoğrafını çekip gönderir. Soru öğretmenin **Bekliyor** sekmesine düşer.
4. Öğretmen çözümü yazı ve/veya fotoğrafla gönderir. Soru **Cevaplandı** olur.
5. Öğrenci anlamadığı yeri yazarsa soru tekrar **Bekliyor** durumuna döner.
6. Öğretmen ya da öğrenci **Çözüldü** olarak işaretler (gerekirse *Tekrar aç*).

Mesajlarda `$x^2$`, `$\frac{a}{b}$` gibi formüller düzgün görünür (KaTeX).

### Yapay zeka (Gemini)

Öğrenci soru gönderdiğinde yapay zeka arka planda (yaklaşık 10-20 saniyede):

1. Fotoğraftaki soruyu metne çevirir (formüllerle).
2. Öğrenci konu seçmediyse konuyu tahmin eder.
3. Öğretmene adım adım bir çözüm önerir. **Öğrenci bu çözümü görmez.**
4. Cevap anahtarını çıkarır (şık sayısı, doğru şık, kısa cevap). Öğretmen sorunun sayfasından düzeltebilir.
5. 3 benzer soru üretir (cevap + çözümüyle). Öğretmen bunları *Benzer sorular* sayfasında ya da sorunun
   altında düzenleyip **onaylar** veya **siler**. Sadece onaylananlar öğrencinin *Pratik* bölümüne düşer.

Öğretmen sorunun sayfasından "Yeni benzer sorular üret" diyebilir. Onaylananlar korunur, onaysızlar yenilenir.

**Kurulum:** [aistudio.google.com/apikey](https://aistudio.google.com/apikey) adresinden ücretsiz anahtar al,
PowerShell'de `setx GEMINI_API_KEY "anahtar"` yaz, IntelliJ'i yeniden başlat. Anahtar yoksa uygulama
yapay zekasız çalışmaya devam eder.

Model yoğunsa uygulama birkaç kez tekrar dener, son denemede yedek modele geçer
(`GEMINI_MODEL`, `GEMINI_FALLBACK_MODEL` ile değiştirilebilir). Canlı Gemini testi:
`.\mvnw.cmd test -Dtest=GeminiMathAssistantLiveTest -Dgemini.live=true`

### Tekrar ve testler (öğrenci)

Öğrencinin gönderdiği her soru ve öğretmenin onayladığı her benzer soru bir **tekrar kartı** olur.

- **Tekrar** sayfası: en çok zorlanılan konu en üstte (konuyu yapay zeka belirler), konu konu ilerleme ve başarı oranı,
  yapay zekanın kişisel çalışma önerisi.
- **Tekrar testi:** Zamanı gelen sorular (en fazla 20). Öğrencinin kendi sorusu **fotoğrafıyla** gelir.
- **Konu testi** ve sorunun sayfasındaki **"Bu soruya özel test"** (asıl soru + onaylı benzerleri).
- Test sırasında doğru/yanlış **gösterilmez**; sonuçlar en sonda çözümleriyle birlikte gelir.
  Şıklı sorular cevap anahtarıyla, açık uçlu cevaplar yapay zekayla değerlendirilir (ör. `5^1` = `5` doğru sayılır).
  Yapay zeka değerlendiremezse öğrenci doğru cevaba bakıp kendisi işaretler.
- **Aralıklı tekrar:** Doğru yapılan soru 1, 3, 7, 14, 30 gün sonra tekrar gelir; 30 günlükten sonra da doğruysa
  "öğrenildi" sayılır. Yanlış ya da boş bırakılan soru ertesi gün baştan gelir.
- Öğretmen *Öğrencilerim* → öğrenci adı ile aynı analizi görür.

### Haftalık özel ders

1. Öğretmen *Takvim* sayfasında **Özel ders veriyorum** anahtarını açar, ders süresini ve müsait saatlerini girer.
   Kapalıyken (ve haftalık dersi yoksa) öğrenci takvim bölümünü hiç görmez.
2. Haftalık sabit ders iki yolla oluşur:
   - Öğrenci müsait saatlerden birine dokunup **haftalık ders ister**, öğretmen onaylar.
   - WhatsApp gibi başka yerden anlaşıldıysa öğretmen saati **doğrudan atar**.
3. Ders her hafta aynı gün ve saatte tekrarlanır. Özel bir durumda **sadece öğretmen** o haftayı iptal eder ya da
   başka bir güne/saate taşır (diğer haftalar etkilenmez, "Geri al" ile eski hâline döner).

### Veli bölümü

- Öğrenci (ya da öğretmen) **veli davet linkini** paylaşır; veli "Veliyim" seçerek kayıt olur, onay verir ve çocuğuna
  bağlanır. Bir veliye birden çok çocuk, bir çocuğa birden çok veli bağlanabilir.
- **KVKK:** 18 yaşından küçük öğrencide (kayıtta "18 yaşındayım" işaretlenmediyse) veli onayı gelene kadar
  **yapay zeka kapalıdır**; fotoğraflar yurt dışına gönderilmez. Onay gelince bekleyen sorular otomatik incelenir.
- **Veli paneli:** son 7 gün özeti, ders programı (iptal/taşıma), ders notları ve ödevler, soru takibi (içerik değil;
  öğretmen çözdü mü, tekrar edildi mi, soruya özel test ve benzer sorular çözüldü mü), zorlandığı konular,
  ödeme durumu, öğretmenle mesajlaşma. Veli soru fotoğraflarını ve öğrenci–öğretmen yazışmalarını **göremez**.
- **Dersler ve ödeme:** Haftalık programdaki dersler saati geçince otomatik "yapıldı" kaydedilir (iptaller hariç).
  Öğretmen her derse not/ödev yazar ya da "gelmedi" işaretler; ders başı ücret ve alınan ödemeleri girer, bakiye
  hesaplanır. Online ödeme yoktur.
- **Ödeme bildirimi:** Veli sayfanın en üstünde "Ödenecek" tutarı görür, "Ödeme yaptım, bildir" ile tutar, tarih,
  ödeme şekli ve isteğe bağlı dekont (fotoğraf ya da PDF) gönderir. Öğretmen öğrenci sayfasında **Onayla** derse bakiyeye
  işlenir, **Reddet** derse veliye notuyla bildirim gider. Öğretmen elden aldığı ödemeyi de doğrudan girebilir.
- **IBAN ve hatırlatma:** Öğretmen *Öğrencilerim → Ödeme bilgilerim* bölümüne IBAN'ını girer (kontrol hanesi doğrulanır);
  veli "Kopyala" butonuyla görür. Ayın son günü 19:00'da borcu olan veliye kibar bir hatırlatma gider (kapatılabilir).
  Borç etiketleri sadece öğretmenin öğrenci listesinde görünür.
- **Bildirimler:** veliye ders iptal/taşıma, ders notu, ödeme kaydı, mesaj ve her Pazar 20:00 haftalık özet.

### Bildirimler

- 🔔 **Uygulama içi:** Menüdeki zilde okunmamış bildirim sayısı. Tıklayınca ilgili sayfa açılır ve okundu olur.
- 📱 **Telefon bildirimi (Web Push):** 🔔 → *Telefon bildirimleri → Aç*. Android'de doğrudan, iPhone'da
  (iOS 16.4+) önce *Ana Ekrana Ekle* yapılınca çalışır. **https gerekir**, yani yerelde değil sunucuda çalışır
  (Chrome'da `localhost` istisnadır). Ücretsizdir; harici servis hesabı gerekmez. Anahtar (VAPID) ilk
  kullanımda otomatik üretilip veritabanına kaydedilir.
- **Kime ne gider:** Öğretmene yeni soru, öğrencinin ek mesajı, ders talebi, yapay zekanın hazırladığı benzer
  sorular. Öğrenciye cevap, ders onayı/iptali/taşınması, yeni pratik soruları ve her akşam 18:00'de
  "tekrar zamanı" hatırlatması (günde en fazla bir kez).

### Yönetim paneli (yönetici)

- **Yönetim → + Yeni hesap:** Öğrenci ya da öğretmen hesabını sen açarsın. Kullanıcı adı addan üretilir
  (ör. `ayse.yilmaz`), geçici şifre bir kez gösterilir; **Bilgileri kopyala** ile WhatsApp'tan gönderirsin.
  Öğrenci ilk girişte kendi şifresini belirler (ve aydınlatma metnini onaylar).
- Öğrenciler kendileri de kayıt olabilir (davet kodu ile); iki yol birlikte çalışır.
- **Yönetim → Öğrenciler:** arama, öğrenci sayfası: öğretmen atama, veli davet bağlantısı, şifre sıfırlama,
  hesabı dondurma (dondurulan hesabın açık oturumu da kapanır).
- Herkes **👤 Hesabım** sayfasından şifresini değiştirebilir.

### Görüntülü ders

- Öğretmen öğrenci sayfasında **🎥 Görüntülü ders → Başlat**. Öğrenciye telefon bildirimi ve 6 haneli kod gider;
  öğrencinin her sayfasının üstünde "Katıl" bandı çıkar. Bildirim gelmezse **Canlı ders** sayfasına kodu yazar.
- Kod tek başına yetmez: derse sadece o dersin öğretmeni ve öğrencisi girebilir. Ders 6 saat sonra kendiliğinden kapanır.
- Görüntü kendi Jitsi sunucumuzdan geçer (kurulum: DEPLOY.md 6b). `VIDEO_DOMAIN` boşsa sayfa "sunucu kurulmadı" der.

### Sunucuya kurulum

Adım adım rehber: **[DEPLOY.md](DEPLOY.md)** (Docker: uygulama + PostgreSQL + otomatik https + günlük yedek).

## Ayarlar

Sunucuda bu ortam değişkenleri ile değiştirilir (yerelde varsayılanlar yeterli):

| Değişken | Açıklama |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | PostgreSQL bağlantısı |
| `UPLOAD_DIR` | Fotoğrafların saklandığı klasör (varsayılan `./uploads`) |
| `REMEMBER_ME_KEY` | "Beni hatırla" çerezi anahtarı. **Sunucuda mutlaka değiştir.** |
| `GEMINI_API_KEY` | Google AI Studio anahtarı (yapay zeka için). Koda yazılmaz. |
| `GEMINI_MODEL`, `GEMINI_FALLBACK_MODEL` | Kullanılan modeller (varsayılan `gemini-3.5-flash`, yedek `gemini-flash-lite-latest`) |
| `PUSH_SUBJECT` | Bildirim servislerinin ulaşabileceği adres, ör. `mailto:sen@ornek.com` |
| `REMINDER_CRON` | Günlük tekrar hatırlatması zamanı (varsayılan her gün 18:00, İstanbul saati) |
| `PAYMENT_REMINDER_CRON` | Ay sonu ödeme hatırlatması (varsayılan ayın son günü 19:00) |
| `GUVENLI_CEREZ` | Sunucuda oturum çerezi sadece https ile (varsayılan `true`) |
| `VIDEO_DOMAIN` | Görüntülü ders sunucusu (Jitsi) adresi, ör. `meet.alan-adi.com`. Boşsa görüntülü ders kapalı |
| `JITSI_JWT_SECRET` | Jitsi giriş jetonlarını imzalayan gizli anahtar (Jitsi sunucusundakiyle aynı) |

## Yol haritası

- [x] **Aşama 1:** Giriş/kayıt, davet kodu, soru gönderme, çözüm, çözüldü işareti
- [x] **Haftalık ders:** Öğrenci talebi ya da öğretmen ataması, haftalık iptal/taşıma
- [x] **Yapay zeka (Gemini):** Soruyu okuma, konu tahmini, öğretmene çözüm, öğretmen onaylı benzer sorular
- [x] **Tekrar ve testler:** Zayıf konu analizi, tekrar/konu/soruya özel testler, yapay zeka değerlendirmesi, aralıklı tekrar
- [x] **Bildirimler:** Uygulama içi zil, telefon bildirimi (Web Push), günlük tekrar hatırlatması
- [x] **Yayına hazırlık:** Docker kurulumu, otomatik https, günlük yedek, KVKK aydınlatma metni taslağı
- [x] **Veli bölümü:** Veli hesabı ve KVKK onayı, veli paneli, ders notları/ödev, ödeme takibi, veli mesajlaşması
- [ ] **Yayın:** Sunucu ve alan adı seçimi, aydınlatma metninin tamamlanması, Gemini ücretli katman
