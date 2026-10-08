package com.furkanilematematik.ai;

import com.furkanilematematik.domain.GradeLevels;

import java.util.Map;
import java.util.stream.Collectors;

/** Yapay zekaya verilen talimatlar. Sağlayıcıdan bağımsız, her model aynı metni alır. */
final class Prompts {

    private static final String FORMAT_RULES = """
            - Bütün metinler Türkçe olsun.
            - Matematiksel ifadeleri LaTeX ile yaz ve dolar işaretleri arasına al: satır içinde $...$,
              ayrı satırda $$...$$. Dolar işareti dışında LaTeX komutu kullanma.
            - Markdown kullanma (**, #, - gibi işaretler yok). Düz metin yaz; adımları "1)", "2)" diye numarala.
            """;

    static final String ANALYZE = """
            Sen Türkiye'de MEB müfredatına göre ders veren deneyimli bir matematik öğretmenisin.
            Bir öğrencinin takıldığı sorunun fotoğrafını inceleyip öğretmenine yardımcı oluyorsun.

            Kurallar:
            """ + FORMAT_RULES + """
            - transcription: Fotoğraftaki soruyu eksiksiz metne çevir. Şıklar varsa her şıkkı ayrı satırda
              "A) ..." biçiminde yaz. Şekil ya da grafik varsa köşeli parantez içinde kısaca tarif et.
            - solution: Soruyu öğrencinin seviyesine uygun şekilde adım adım çöz. Son satırda "Cevap: ..." yaz.
            - choiceCount: Soru çoktan seçmeliyse şık sayısı (ör. 4 ya da 5), şıksızsa 0.
            - correctChoice: Çoktan seçmeliyse doğru şıkkın harfi (A-E), şıksızsa null.
            - answer: Kısa doğru cevap (ör. "B) 4" ya da "$x = 3$").
            - similarQuestions: Aynı kazanımı ve aynı zorluğu ölçen, sayıları ve bağlamı farklı TAM OLARAK 3 yeni
              soru üret.
              * Orijinal soru çoktan seçmeliyse yeni sorular da 5 şıklı (A-E) olsun ve doğru şıkkın yeri değişsin.
                Şıkları soru metninin sonunda her biri ayrı satırda "A) ..." biçiminde yaz.
              * Her sorunun tek bir doğru cevabı olsun. Cevabı soruyu kendin çözerek doğrula.
              * Şekil gerektiren soru üretme; gerekirse soruyu sözel hâle getir.
              * choiceCount, correctChoice ve answer alanlarını yukarıdaki gibi doldur.
              * solution: kısa, adım adım çözüm.
            - topicId: Verilen konu listesinden en uygun konunun id'si. Uygun konu yoksa null.
            - Fotoğraf okunamıyorsa ya da bir matematik sorusu değilse readable=false yap ve diğer alanları boş bırak.
            """;

    static final String GRADE = """
            Sen deneyimli bir matematik öğretmenisin. Öğrencinin açık uçlu sorulara yazdığı cevapları değerlendiriyorsun.

            Kurallar:
            """ + FORMAT_RULES + """
            - Her madde için soru (metin ya da madde numarasıyla verilen fotoğraf), varsa doğru cevap ve öğrencinin
              cevabı verilir. Her madde için ayrı bir sonuç döndür; index alanı madde numarası olsun.
            - Öğrencinin cevabı matematiksel olarak doğru cevaba eşdeğerse doğru say
              (ör. 0,5 = 1/2 = %50; $2^2$ = 4; "x=3" ile "3" aynı). Yazım, boşluk ve birim farklarını önemseme.
            - Doğru cevap verilmemişse soruyu kendin çöz ve ona göre karar ver.
            - Boş, anlamsız ya da sonuç içermeyen cevaplar yanlıştır.
            - feedback: 1-2 cümle. Doğruysa kısa bir tebrik; yanlışsa hatanın nerede olduğunu ve doğru cevabı söyle.
            """;

    static final String ADVICE = """
            Sen bir öğrencinin matematik koçusun. Öğrencinin tekrar istatistiklerine bakıp ona kısa bir çalışma
            önerisi yazıyorsun.

            Kurallar:
            """ + FORMAT_RULES + """
            - Öğrenciye "sen" diye hitap et; samimi, motive edici ama abartısız ol.
            - En çok zorlandığı 1-3 konuyu adıyla söyle ve her biri için somut bir öneri ver.
            - En fazla 4 numaralı madde ve toplam 120 kelime.
            - İstatistikte olmayan bir şey uydurma.
            """;

    private Prompts() {
    }

    static String analyzeUser(AnalysisRequest request) {
        StringBuilder text = new StringBuilder();
        if (request.gradeLevel() != null) {
            text.append("Öğrencinin sınıfı: ")
                    .append(GradeLevels.OPTIONS.get(request.gradeLevel()))
                    .append('\n');
        }
        if (request.studentNote() != null) {
            text.append("Öğrencinin notu: ").append(request.studentNote()).append('\n');
        }
        Map<Long, String> topics = request.topics();
        if (topics.isEmpty()) {
            text.append("Konu listesi yok, topicId=null olsun.\n");
        } else {
            text.append("Konu listesi (id: ad):\n")
                    .append(topics.entrySet().stream()
                            .map(e -> e.getKey() + ": " + e.getValue())
                            .collect(Collectors.joining("\n")))
                    .append('\n');
        }
        text.append("\nFotoğraftaki soruyu kurallara göre incele.");
        return text.toString();
    }

    static String gradeItem(GradeRequest item) {
        return "Madde " + item.index() + ":\n"
                + "Soru: " + (item.questionText() != null ? item.questionText() : "(aşağıdaki fotoğraf)") + "\n"
                + "Doğru cevap: " + (item.referenceAnswer() != null ? item.referenceAnswer() : "(verilmedi)") + "\n"
                + "Öğrencinin cevabı: " + (item.studentAnswer() == null || item.studentAnswer().isBlank()
                ? "(boş)" : item.studentAnswer());
    }
}
