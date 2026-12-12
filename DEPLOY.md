# Sunucuya kurulum

Uygulamayı Docker ile kuruyorum: uygulama, veritabanı, otomatik https (Caddy) ve günlük yedek tek komutla kalkıyor.
Ben ücretsiz bir Oracle Cloud sunucusu (Ubuntu) ve DuckDNS adresi kullanıyorum.

## 1. Sunucu

- Ubuntu bir sunucu aç ve 80 ile 443 portlarını aç.
- Alan adını (ya da DuckDNS adresini) sunucunun IP'sine yönlendir.
- Docker'ı kur:
  ```bash
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker $USER
  ```

## 2. Kurulum

Projeyi sunucuya kopyala, sonra klasörün içinde:

```bash
cp .env.example .env
nano .env          # alan adı, şifreler ve anahtarlar
docker compose up -d --build
```

Birkaç dakika sonra site `https://alan-adin` adresinde açılır. Yönetici olmak için **ilk kaydı sen yap**.

## 3. Güncelleme

Yeni kodu kopyalayıp `docker compose up -d --build` demek yeterli. Veritabanı değişiklikleri açılışta
kendiliğinden uygulanıyor.

## 4. Yedek

Her gün `yedekler/` klasörüne veritabanı ve dosya yedeği alınıyor, 14 günden eskileri siliniyor.
Ara sıra bir yedeği kendi bilgisayarına da indir.

Yedekten geri dönmek için:

```bash
docker compose stop app
docker compose exec -T db pg_restore -U furkan_app -d furkanilematematik --clean --if-exists < yedekler/veritabani_TARIH.dump
docker compose start app
```

## Faydalı komutlar

| Ne | Komut |
|---|---|
| Durum | `docker compose ps` |
| Log | `docker compose logs -f --tail=100 app` |
| Yeniden başlat | `docker compose restart app` |
