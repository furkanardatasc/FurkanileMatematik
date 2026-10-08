-- Sınıf seviyelerine göre başlangıç konu listesi (öğretmen sonradan genişletebilir)

INSERT INTO topics (grade_level, name, sort_order)
SELECT 1, name, ord FROM unnest(ARRAY[
    'Sayılar ve sayma', 'Toplama', 'Çıkarma', 'Geometrik şekiller', 'Ölçme (uzunluk, para, zaman)'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 2, name, ord FROM unnest(ARRAY[
    'Doğal sayılar', 'Toplama ve çıkarma', 'Çarpma', 'Bölme', 'Kesirler (bütün, yarım, çeyrek)',
    'Geometrik şekiller', 'Ölçme', 'Veri toplama'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 3, name, ord FROM unnest(ARRAY[
    'Doğal sayılar', 'Toplama ve çıkarma', 'Çarpma', 'Bölme', 'Kesirler', 'Zaman ölçme',
    'Uzunluk ve çevre', 'Alan', 'Geometrik cisimler ve şekiller', 'Veri toplama'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 4, name, ord FROM unnest(ARRAY[
    'Doğal sayılar', 'Dört işlem', 'Problemler', 'Kesirler', 'Zaman ölçme', 'Uzunluk ve çevre',
    'Alan ölçme', 'Tartma ve sıvı ölçme', 'Geometrik şekiller', 'Veri'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 5, name, ord FROM unnest(ARRAY[
    'Doğal sayılar', 'Doğal sayılarla işlemler', 'Problemler', 'Kesirler', 'Ondalık gösterim', 'Yüzdeler',
    'Temel geometrik kavramlar', 'Üçgenler ve dörtgenler', 'Uzunluk ve zaman ölçme', 'Alan ölçme',
    'Geometrik cisimler', 'Veri işleme'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 6, name, ord FROM unnest(ARRAY[
    'Üslü ifadeler ve işlem önceliği', 'Çarpanlar ve katlar', 'Kümeler', 'Tam sayılar', 'Kesirlerle işlemler',
    'Ondalık gösterim', 'Oran', 'Cebirsel ifadeler', 'Veri analizi', 'Açılar', 'Alan ölçme', 'Çember',
    'Geometrik cisimler ve hacim', 'Sıvı ölçme'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 7, name, ord FROM unnest(ARRAY[
    'Tam sayılarla işlemler', 'Rasyonel sayılar', 'Rasyonel sayılarla işlemler', 'Cebirsel ifadeler',
    'Eşitlik ve denklem', 'Oran ve orantı', 'Yüzdeler', 'Doğrular ve açılar', 'Çokgenler',
    'Çember ve daire', 'Veri analizi', 'Cisimlerin farklı yönlerden görünümleri'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 8, name, ord FROM unnest(ARRAY[
    'Çarpanlar ve katlar', 'Üslü ifadeler', 'Kareköklü ifadeler', 'Veri analizi',
    'Basit olayların olma olasılığı', 'Cebirsel ifadeler ve özdeşlikler', 'Doğrusal denklemler',
    'Eşitsizlikler', 'Üçgenler', 'Eşlik ve benzerlik', 'Dönüşüm geometrisi', 'Geometrik cisimler'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 9, name, ord FROM unnest(ARRAY[
    'Mantık', 'Kümeler', 'Sayı kümeleri ve bölünebilme', 'Üslü ve köklü ifadeler', 'Mutlak değer',
    'Birinci dereceden denklemler ve eşitsizlikler', 'Problemler', 'Fonksiyonlara giriş', 'Üçgenler',
    'Veri ve istatistik'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 10, name, ord FROM unnest(ARRAY[
    'Sayma ve olasılık (permütasyon, kombinasyon)', 'Binom açılımı', 'Fonksiyonlar', 'Polinomlar',
    'İkinci dereceden denklemler', 'Problemler', 'Dörtgenler ve çokgenler', 'Katı cisimler'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 11, name, ord FROM unnest(ARRAY[
    'Trigonometri', 'Doğrunun analitik incelenmesi', 'Fonksiyonlarda uygulamalar (parabol)',
    'Denklem ve eşitsizlik sistemleri', 'Çember ve daire', 'Uzay geometri', 'Olasılık', 'Problemler'
]) WITH ORDINALITY AS t(name, ord);

INSERT INTO topics (grade_level, name, sort_order)
SELECT 12, name, ord FROM unnest(ARRAY[
    'Üstel ve logaritmik fonksiyonlar', 'Diziler', 'Trigonometri (toplam-fark, denklemler)',
    'Dönüşümler', 'Limit ve süreklilik', 'Türev', 'İntegral', 'Çemberin analitik incelenmesi', 'Problemler'
]) WITH ORDINALITY AS t(name, ord);
