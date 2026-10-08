-- FurkanileMatematik veritabanı kurulumu
-- Bu dosyayı "postgres" kullanıcısıyla BİR KEZ çalıştırın (pgAdmin Query Tool veya psql).
-- Tablolar uygulama ilk açıldığında Flyway tarafından otomatik oluşturulur.

CREATE ROLE furkan_app WITH LOGIN PASSWORD 'furkan_dev_2026';

CREATE DATABASE furkanilematematik OWNER furkan_app;
