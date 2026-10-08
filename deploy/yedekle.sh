#!/bin/sh
# Her gün veritabanını ve fotoğrafları yedekler; 14 günden eski yedekleri siler.
# Geri yükleme adımları DEPLOY.md dosyasında.

while true; do
  TARIH=$(date +%Y-%m-%d_%H%M)
  if pg_dump -h db -U furkan_app -d furkanilematematik -Fc -f "/yedekler/veritabani_$TARIH.dump"; then
    tar -czf "/yedekler/fotograflar_$TARIH.tar.gz" -C /uploads .
    find /yedekler -name 'veritabani_*.dump' -mtime +14 -delete
    find /yedekler -name 'fotograflar_*.tar.gz' -mtime +14 -delete
    echo "Yedek alındı: $TARIH"
  else
    echo "UYARI: veritabanı yedeği alınamadı ($TARIH), 1 saat sonra tekrar denenecek"
    sleep 3600
    continue
  fi
  sleep 86400
done
