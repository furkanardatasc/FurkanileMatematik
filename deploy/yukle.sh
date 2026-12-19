#!/usr/bin/env bash
# Siteyi az internetle günceller: sadece değişen kısım (~1 MB) gider.
# Kullanım (proje klasöründe, Git Bash):  SUNUCU=ubuntu@<ip> deploy/yukle.sh
# Önce ./mvnw package ile jar'ı hazırla.
set -euo pipefail

SUNUCU="${SUNUCU:?SUNUCU=kullanici@adres olarak ver}"
ANAHTAR="${ANAHTAR:-$HOME/.ssh/id_ed25519}"
JAR="target/FurkanileMatematik-0.0.1-SNAPSHOT.jar"
GECICI="$(mktemp -d)"
trap 'rm -rf "$GECICI"' EXIT
ssh_() { ssh -i "$ANAHTAR" "$SUNUCU" "$@"; }

[ -f "$JAR" ] || { echo "Önce ./mvnw package çalıştır"; exit 1; }
PY="$(command -v py || command -v python3)"

echo "1/5 Sunucuya yardımcı betik gönderiliyor"
scp -q -i "$ANAHTAR" deploy/yama.py "$SUNUCU":app/yama.py

echo "2/5 Sunucudaki kütüphaneler okunuyor, yedek alınıyor"
ssh_ 'cd ~/app && cp app.jar yedekler/app-onceki.jar \
  && docker compose exec -T db pg_dump -U furkan_app -Fc furkanilematematik > yedekler/guncelleme-oncesi-$(date +%F-%H%M).dump \
  && python3 yama.py liste app.jar' > "$GECICI/liste.txt"

echo "3/5 Yama hazırlanıyor"
"$PY" deploy/yama.py yap "$JAR" "$GECICI/liste.txt" "$GECICI/yama.zip"
ls -la "$GECICI/yama.zip" | awk '{printf "    yama boyutu: %.1f MB\n", $5/1e6}'

echo "4/5 Yama gönderiliyor ve kuruluyor"
scp -q -i "$ANAHTAR" "$GECICI/yama.zip" "$SUNUCU":app/yama.zip
ssh_ 'cd ~/app && python3 yama.py uygula app.jar yama.zip app.jar.yeni && mv app.jar.yeni app.jar && rm yama.zip \
  && docker compose up -d --build app 2>&1 | tail -1'

echo "5/5 Site kontrol ediliyor"
ssh_ 'cd ~/app; for i in $(seq 1 25); do sleep 6; c=$(curl -s -o /dev/null -w "%{http_code}" https://furkanilematematik.duckdns.org/giris); [ "$c" = 200 ] && break; done; echo "    site: $c"; echo "    hata sayısı: $(docker compose logs --since 4m app | grep -cE "Exception|ERROR" || true)"'
