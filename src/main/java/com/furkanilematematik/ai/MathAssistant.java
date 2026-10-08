package com.furkanilematematik.ai;

import java.util.List;

/**
 * Uygulamanın yapay zeka yardımcısı. Şimdilik Gemini; ileride Ollama ya da başka bir sağlayıcı bu arayüzü
 * uygulayarak eklenebilir.
 */
public interface MathAssistant {

    /** API anahtarı gibi ayarlar yapılmış mı? */
    boolean isConfigured();

    /** Soru fotoğrafını okur, çözer, cevap anahtarını çıkarır ve benzer sorular üretir. */
    AiAnalysis analyze(AnalysisRequest request);

    /** Öğrencinin açık uçlu sorulara yazdığı cevapları değerlendirir. */
    List<GradeResult> grade(List<GradeRequest> items);

    /** Öğrencinin tekrar istatistiklerinden kısa bir çalışma önerisi yazar. */
    String studyAdvice(String studentSummary);
}
