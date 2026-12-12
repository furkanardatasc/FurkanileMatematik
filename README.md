# FurkanileMatematik

Özel ders öğrencilerim için yazdığım bir uygulama. Öğrencilerim takıldıkları sorunun fotoğrafını gönderiyor,
ben çözümü aynı yerden yazıyorum. Ders programı, tekrar testleri, veli paneli ve canlı ders de içinde.

Şu an kendi öğrencilerimle kullanıyorum: https://furkanilematematik.duckdns.org

**Kullandıklarım:** Java 17, Spring Boot, PostgreSQL, Thymeleaf, Docker

## Özellikler

- **Soru kutusu:** Öğrenci fotoğrafı gönderir, ben çözerim. Formüller düzgün görünür.
- **Yapay zeka (Gemini):** Soruyu okur, bana çözüm önerir, benzer sorular hazırlar. Benzer sorular ancak ben onaylarsam öğrenciye gider.
- **Tekrar testleri:** Öğrencinin kendi soruları aralıklarla tekrar karşısına çıkar. En çok zorlandığı konular en üstte görünür.
- **Ders programı:** Haftalık sabit ders saati. Tek bir haftayı iptal edebilir ya da başka güne taşıyabilirim.
- **Veli paneli:** Ders notları, ödevler, ödeme durumu ve benimle yazışma.
- **Ödeme takibi:** Bakiye kendiliğinden hesaplanır. Veli dekont gönderebilir.
- **Canlı ders:** Görüntülü görüşme ve ortak tahta. Tahtada PDF'in üstüne birlikte yazıp çizebiliyoruz. Mikrofonu olmayan öğrenci için yazışma kutusu da var.
- **Dosya paylaşımı** ve **telefon bildirimleri**
- **Android uygulaması** (ayrı bir projede)

## Çalıştırma

1. PostgreSQL'de veritabanını oluştur (bir kez):
   ```powershell
   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -f veritabani\kurulum.sql
   ```
2. Uygulamayı başlat ve http://localhost:8080 adresini aç:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

İlk kayıt olan öğretmen yönetici olur. Yapay zeka için `GEMINI_API_KEY` ortam değişkenine bir
[Google AI Studio](https://aistudio.google.com/apikey) anahtarı yaz. Anahtar yoksa uygulama yapay zekasız çalışır.

## Sunucuya kurulum

[DEPLOY.md](DEPLOY.md) dosyasında anlattım. Ayarlar `.env` dosyasından okunuyor; örneği `.env.example`'da.
