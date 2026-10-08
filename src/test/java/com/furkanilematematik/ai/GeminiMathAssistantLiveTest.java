package com.furkanilematematik.ai;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Gerçek Gemini çağrısı yapar. Kotayı harcamamak için normal test çalıştırmasında atlanır; elle çalıştırmak için:
 * mvnw test -Dtest=GeminiMathAssistantLiveTest -Dgemini.live=true
 */
class GeminiMathAssistantLiveTest {

    private GeminiMathAssistant assistant;

    @BeforeEach
    void setUp() {
        assumeTrue(Boolean.getBoolean("gemini.live"), "Canlı Gemini testi kapalı (-Dgemini.live=true ile aç)");
        String key = System.getenv("GEMINI_API_KEY");
        assumeTrue(key != null && !key.isBlank(), "GEMINI_API_KEY yok, test atlandı");
        assistant = new GeminiMathAssistant(key,
                System.getenv().getOrDefault("GEMINI_MODEL", "gemini-3.5-flash"), "gemini-flash-lite-latest",
                JsonMapper.builder().build());
    }

    @Test
    void readsQuestionExtractsAnswerKeyAndGeneratesSimilarOnes() throws IOException {
        byte[] image;
        try (InputStream in = getClass().getResourceAsStream("/ornek-soru.png")) {
            image = in.readAllBytes();
        }
        Map<Long, String> topics = new LinkedHashMap<>();
        topics.put(72L, "Çarpanlar ve katlar");
        topics.put(73L, "Üslü ifadeler");
        topics.put(74L, "Kareköklü ifadeler");

        AiAnalysis result = assistant.analyze(new AnalysisRequest(image, "image/png", 8, "İkinci adımda takıldım", topics));

        System.out.println("OKUNAN SORU:\n" + result.transcription());
        System.out.println("CEVAP ANAHTARI: " + result.choiceCount() + " şık, doğru: " + result.correctChoice()
                + " (" + result.answer() + ")");
        result.similarQuestionsOrEmpty().forEach(s -> System.out.println(
                "\n--- BENZER SORU ---\n" + s.question() + "\nŞIK: " + s.correctChoice() + " / " + s.choiceCount()
                        + "  CEVAP: " + s.answer()));

        assertThat(result.readable()).isTrue();
        assertThat(result.topicId()).isEqualTo(73L);
        assertThat(result.choiceCount()).isEqualTo(4);
        assertThat(result.correctChoice()).isEqualTo("B");
        assertThat(result.similarQuestionsOrEmpty()).hasSize(3)
                .allSatisfy(s -> assertThat(s.correctChoice()).isNotNull());
    }

    @Test
    void gradesOpenAnswersAcceptingEquivalentForms() {
        List<GradeResult> results = assistant.grade(List.of(
                new GradeRequest(1, "$2^3 \\cdot 2^4 \\div 2^5$ işleminin sonucu kaçtır?", null, null, "4", "2^2"),
                new GradeRequest(2, "$\\frac{3}{4}$ kesrini ondalık sayı olarak yazınız.", null, null, "0,75", "0.75"),
                new GradeRequest(3, "$\\sqrt{49} + \\sqrt{16}$ kaçtır?", null, null, null, "13")));

        results.forEach(r -> System.out.println(r.index() + " → " + r.correct() + " : " + r.feedback()));

        assertThat(results).hasSize(3);
        assertThat(results).filteredOn(r -> r.index() == 1).singleElement().extracting(GradeResult::correct).isEqualTo(true);
        assertThat(results).filteredOn(r -> r.index() == 2).singleElement().extracting(GradeResult::correct).isEqualTo(true);
        assertThat(results).filteredOn(r -> r.index() == 3).singleElement().extracting(GradeResult::correct).isEqualTo(false);
    }
}
