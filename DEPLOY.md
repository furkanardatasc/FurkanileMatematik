# Sunucuya kurulum rehberi

Bu rehber uygulamayı internette, öğrencilerin evden girebileceği şekilde yayınlamak için. Kurulum Docker ile
yapılır: **uygulama + veritabanı + otomatik https + günlük yedek** tek komutla çalışır.

> **Gerçek öğrencilere açmadan önce** sondaki "Yayın öncesi kontrol listesi"ne mutlaka bak (KVKK ve Gemini).

---

## Ücretsiz kurulum: Oracle Cloud + DuckDNS

Ücretli sunucu ve alan adı yerine başlangıç için tamamen ücretsiz seçenek. Bu bölümü bitirince aşağıdaki
**4. adımdan** devam et.

**A) Ücretsiz adres (DuckDNS)**
1. [duckdns.org](https://www.duckdns.org) → Google ya da GitHub hesabınla giriş yap.
2. Bir ad yaz (ör. `furkanilematematik`) → **add domain**. Adresin: `furkanilematematik.duckdns.org`.
   IP kısmını sunucu açılınca dolduracağız.

**B) Ücretsiz sunucu (Oracle Cloud Always Free)**
1. [cloud.oracle.com](https://cloud.oracle.com) → *Sign up*. Kart doğrulaması ister; ücretsiz sınırlar içinde
   ücret alınmaz. **Home region: Germany Central (Frankfurt)** seç; sonradan değişmez.
2. Bilgisayarında SSH anahtarı üret (PowerShell): `ssh-keygen -t ed25519` (sorulara Enter).
3. *Compute → Instances → Create instance*:
   - **Image:** Canonical Ubuntu 24.04
   - **Shape:** Ampere → `VM.Standard.A1.Flex`, **2 OCPU, 12 GB** bellek
   - **SSH keys:** *Upload public key* → `C:\Users\fb-fu\.ssh\id_ed25519.pub`
   - **Public IPv4** adresi atanmış olsun → *Create*.
   - "Out of capacity" hatası alırsan başka bir *availability domain* seç ya da birkaç saat sonra tekrar dene.
4. Sunucunun **Public IP** adresini kopyala ve DuckDNS sayfasında adresinin yanındaki *current ip* kutusuna yaz
   → *update ip*.
5. Oracle'ın güvenlik duvarında 80 ve 443'ü aç: Instance sayfası → *Subnet* → *Security Lists* →
   *Default Security List* → *Add Ingress Rules*: Source `0.0.0.0/0`, TCP, Destination port `80,443`.
   Görüntülü ders için bir kural daha ekle: Source `0.0.0.0/0`, **UDP**, Destination port `10000`.

**C) Sunucuya bağlan**

```powershell
ssh ubuntu@SUNUCU_IP
```

Oracle'ın Ubuntu imajında ayrıca iptables kuralları var; 80 ve 443'ü orada da aç (**ufw kullanma**):

```bash
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
sudo iptables -I INPUT 6 -p udp --dport 10000 -j ACCEPT
sudo netfilter-persistent save
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker ubuntu
sudo mkdir -p /opt/furkanilematematik && sudo chown ubuntu /opt/furkanilematematik
exit
```

Tekrar `ssh ubuntu@SUNUCU_IP` ile bağlan (Docker yetkisi için) ve **4. adımdan** devam et. Komutlarda
`root@SUNUCU_IP` yerine `ubuntu@SUNUCU_IP` kullan; `.env` içinde `ALAN_ADI=furkanilematematik.duckdns.org` yaz.

**Dikkat:** Oracle, uzun süre çok az işlemci kullanan Always Free sunucuları geri alabiliyor. Bunu önlemek için
hesabı *Pay As You Go*'ya yükseltebilirsin (Always Free kaynaklar ücretsiz kalır); yükseltirsen
*Billing → Budgets* altında küçük bir bütçe uyarısı kur. Her durumda **yedeklerini düzenli olarak bilgisayarına indir**
(9. adım).

---

## 1. Gerekenler

| Ne | Not |
|---|---|
| **Sunucu (VPS)** | Ubuntu 24.04, en az **2 GB RAM**. Hetzner, DigitalOcean, Contabo veya yerli bir firma olabilir. Aylık birkaç euro/dolar civarı (güncel fiyata bak). |
| **Alan adı** | Ör. `furkanilematematik.com`. Telefon bildirimleri ve güvenli bağlantı (https) için gerekli. |
| **E-posta adresin** | `.env` dosyasında kullanılacak. |

## 2. Alan adını sunucuya yönlendir

Alan adını aldığın firmanın panelinde **DNS** ayarlarına gir ve bir **A kaydı** ekle:

| Tür | Ad | Değer |
|---|---|---|
| A | `@` | sunucunun IP adresi |

Yayılması birkaç dakika ile birkaç saat sürebilir. Kontrol etmek için PowerShell'de `nslookup alan-adin.com` yaz;
sunucunun IP'sini görmelisin.

## 3. Sunucuya bağlan ve Docker'ı kur

Windows PowerShell'den (IP'yi kendininkiyle değiştir):

```powershell
ssh root@SUNUCU_IP
```

Sunucuda:

```bash
curl -fsSL https://get.docker.com | sh
ufw allow OpenSSH && ufw allow 80 && ufw allow 443 && ufw --force enable
mkdir -p /opt/furkanilematematik
```

## 4. Projeyi sunucuya kopyala

Bilgisayarında **yeni bir PowerShell** penceresinde:

```powershell
cd C:\Users\fb-fu\IdeaProjects
tar --exclude=FurkanileMatematik/target --exclude=FurkanileMatematik/uploads --exclude=FurkanileMatematik/.idea -czf fm.tgz FurkanileMatematik
scp fm.tgz root@SUNUCU_IP:/opt/
```

Sunucuda:

```bash
cd /opt && tar -xzf fm.tgz -C /opt/furkanilematematik --strip-components=1 && rm fm.tgz
cd /opt/furkanilematematik
```

## 5. Ayarları yap

```bash
cp .env.example .env
openssl rand -base64 32   # çıkan değeri DB_PASSWORD için kopyala
openssl rand -base64 32   # çıkan değeri REMEMBER_ME_KEY için kopyala
nano .env
```

`.env` içinde doldur: `ALAN_ADI`, `YONETICI_EPOSTA`, `DB_PASSWORD`, `REMEMBER_ME_KEY`, `GEMINI_API_KEY`.
Kaydetmek için `Ctrl+O`, `Enter`, çıkmak için `Ctrl+X`.

## 6. Başlat

```bash
docker compose up -d --build
docker compose logs -f app
```

İlk derleme birkaç dakika sürer. Logda `Started FurkanileMatematikApplication` görünce `Ctrl+C` ile izlemeyi bırak
(uygulama çalışmaya devam eder). Tarayıcıda `https://alan-adin.com` adresini aç.

> **Önemli:** İlk kayıt olan öğretmen **yönetici** olur. Yayına alır almaz **ilk kaydı sen yap.**

## 6b. Görüntülü ders (kendi Jitsi sunucumuz)

Dersler kendi sunucumuzdan geçer; ücretsiz ve süre sınırı yok. Giriş sadece uygulamanın verdiği jetonla olur,
yani sadece o dersin öğretmeni ve öğrencisi girebilir.

1. Oracle güvenlik listesinde **UDP 10000** açık olmalı ve iptables kuralı eklenmiş olmalı (yukarıdaki Oracle bölümü).
2. `.env` içinde:
   ```
   COMPOSE_PROFILES=goruntulu
   VIDEO_ALAN_ADI=meet.furkanilematematik.duckdns.org
   SUNUCU_IP=sunucunun-public-ip-adresi
   JITSI_JWT_SECRET=...   # openssl rand -hex 32
   JICOFO_SIFRE=...       # openssl rand -hex 32
   JVB_SIFRE=...          # openssl rand -hex 32
   ```
   DuckDNS alt adları kendiliğinden çalışır (`meet.` için ayrıca bir şey eklemen gerekmez).
3. `docker compose up -d` → Caddy `meet.` adresi için de sertifika alır.
4. Dene: bilgisayarda öğrenci sayfası → **🎥 Görüntülü ders → Başlat**; telefonda öğrenci hesabıyla gelen
   bildirime dokun. Görüntü gelmiyorsa ilk bakılacak yer UDP 10000 ve `SUNUCU_IP`:
   `docker compose logs jitsi-jvb`.

Sunucu adresi ya da gizli anahtar değişirse `docker compose down` sonra `docker volume rm` ile `jitsi-*`
birimlerini silip yeniden başlat (Jitsi ayarları ilk açılışta bu birimlere yazılır).

## 7. (İsteğe bağlı) Bilgisayardaki verileri sunucuya taşı

Bilgisayarında (PowerShell):

```powershell
& "C:\Program Files\PostgreSQL\18\bin\pg_dump.exe" -U furkan_app -h localhost -d furkanilematematik -Fc -f yerel.dump
tar -czf fotograflar.tgz -C C:\Users\fb-fu\IdeaProjects\FurkanileMatematik\uploads .
scp yerel.dump fotograflar.tgz root@SUNUCU_IP:/opt/furkanilematematik/
```

Sunucuda (**bu işlem sunucudaki mevcut verilerin üzerine yazar**):

```bash
cd /opt/furkanilematematik
docker compose stop app
docker compose exec -T db pg_restore -U furkan_app -d furkanilematematik --clean --if-exists < yerel.dump
docker compose run --rm -v "$PWD:/tasi" --entrypoint sh app -c "tar -xzf /tasi/fotograflar.tgz -C /app/uploads"
docker compose start app
rm yerel.dump fotograflar.tgz
```

## 8. Güncelleme (yeni sürümü yükleme)

Adım 4'teki gibi yeni `fm.tgz` dosyasını kopyalayıp aç (`.env` dosyan korunur), sonra:

```bash
cd /opt/furkanilematematik && docker compose up -d --build
```

Veritabanı değişiklikleri (Flyway) uygulama açılırken otomatik uygulanır.

## 9. Yedekler

`yedek` servisi her gün `/opt/furkanilematematik/yedekler` klasörüne veritabanı ve fotoğraf yedeği alır ve
14 günden eskileri siler. Ara sıra bir yedeği **kendi bilgisayarına da indir** (sunucu bozulursa diye):

```powershell
scp "root@SUNUCU_IP:/opt/furkanilematematik/yedekler/*" C:\Users\fb-fu\Yedekler\
```

Yedekten geri yükleme (sunucuda):

```bash
docker compose stop app
docker compose exec -T db pg_restore -U furkan_app -d furkanilematematik --clean --if-exists < yedekler/veritabani_TARIH.dump
docker compose run --rm -v "$PWD/yedekler:/y" --entrypoint sh app -c "tar -xzf /y/fotograflar_TARIH.tar.gz -C /app/uploads"
docker compose start app
```

## 10. Faydalı komutlar

| Ne | Komut |
|---|---|
| Durum | `docker compose ps` |
| Uygulama logu | `docker compose logs -f --tail=100 app` |
| Yeniden başlat | `docker compose restart app` |
| Durdur / başlat | `docker compose down` / `docker compose up -d` |

---

## Yayın öncesi kontrol listesi

- [ ] **Aydınlatma metni:** `src/main/resources/templates/privacy.html` içindeki `[köşeli parantez]` alanlarını
      doldur ve metni bir hukukçuya kontrol ettir. Öğrencilerin çoğu 18 yaşından küçük; veli onayı ve
      yurt dışına aktarım (Google Gemini) konularına özellikle dikkat et.
- [ ] **Gemini ücretli katman:** Ücretsiz katmanda gönderilen veriler Google tarafından ürün geliştirmede
      kullanılabiliyor. Gerçek öğrencilere açmadan önce Google AI Studio'da faturalandırmayı aç (ücretli katman).
- [ ] **İlk kaydı sen yap** (yönetici olmak için).
- [ ] Telefonundan https adresini aç, **Ana ekrana ekle**, 🔔 → **Telefon bildirimleri → Aç** ile bir bildirim dene.
- [ ] Bir yedeğin oluştuğunu kontrol et: `ls -la yedekler/`
