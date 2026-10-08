package com.furkanilematematik.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Google Gemini ile yapay zeka işlemleri. Yapılandırılmış cevaplar verilen JSON şemasına uygun döner. */
@Component
public class GeminiMathAssistant implements MathAssistant {

    private static final Logger log = LoggerFactory.getLogger(GeminiMathAssistant.class);
    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    // ---------- JSON şemaları ----------

    private static final Map<String, Object> CHOICE = Map.of(
            "type", "STRING", "nullable", true, "enum", List.of("A", "B", "C", "D", "E"));

    private static final Map<String, Object> SIMILAR_QUESTION = object(props(
            "question", type("STRING"),
            "choiceCount", type("INTEGER"),
            "correctChoice", CHOICE,
            "answer", type("STRING"),
            "solution", type("STRING")), List.of("question", "choiceCount", "answer", "solution"));

    /** AiAnalysis ile aynı alanlar. */
    private static final Map<String, Object> ANALYSIS_SCHEMA = object(props(
            "readable", type("BOOLEAN"),
            "transcription", type("STRING"),
            "topicId", Map.of("type", "INTEGER", "nullable", true),
            "solution", type("STRING"),
            "choiceCount", type("INTEGER"),
            "correctChoice", CHOICE,
            "answer", type("STRING"),
            "similarQuestions", Map.of("type", "ARRAY", "items", SIMILAR_QUESTION)),
            List.of("readable", "transcription", "solution", "choiceCount", "answer", "similarQuestions"));

    private static final Map<String, Object> GRADE_SCHEMA = object(props(
            "results", Map.of("type", "ARRAY", "items", object(props(
                    "index", type("INTEGER"),
                    "correct", type("BOOLEAN"),
                    "feedback", type("STRING")), List.of("index", "correct", "feedback")))),
            List.of("results"));

    /** Denemeler arası bekleme: 1. hatadan sonra 3 sn, 2. hatadan sonra 8 sn. */
    private static final Duration[] RETRY_DELAYS = {Duration.ofSeconds(3), Duration.ofSeconds(8), Duration.ZERO};

    private final String apiKey;
    private final String model;
    private final String fallbackModel;
    private final RestClient http;
    private final JsonMapper json;

    public GeminiMathAssistant(@Value("${app.ai.gemini.api-key:}") String apiKey,
                               @Value("${app.ai.gemini.model}") String model,
                               @Value("${app.ai.gemini.fallback-model:}") String fallbackModel,
                               JsonMapper json) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.fallbackModel = fallbackModel == null ? "" : fallbackModel.trim();
        this.json = json;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(90));
        this.http = RestClient.builder().baseUrl(BASE_URL).requestFactory(requestFactory).build();
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Override
    public AiAnalysis analyze(AnalysisRequest request) {
        List<Map<String, Object>> parts = List.of(
                image(request.image(), request.mimeType()),
                Map.of("text", Prompts.analyzeUser(request)));
        return json.readValue(generate(Prompts.ANALYZE, parts, ANALYSIS_SCHEMA, 0.4), AiAnalysis.class);
    }

    @Override
    public List<GradeResult> grade(List<GradeRequest> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> parts = new ArrayList<>();
        for (GradeRequest item : items) {
            parts.add(Map.of("text", Prompts.gradeItem(item)));
            if (item.questionText() == null && item.image() != null) {
                parts.add(image(item.image(), item.imageMimeType()));
            }
        }
        GradeResponse response = json.readValue(generate(Prompts.GRADE, parts, GRADE_SCHEMA, 0.1), GradeResponse.class);
        return response.results() == null ? List.of() : response.results();
    }

    @Override
    public String studyAdvice(String studentSummary) {
        return generate(Prompts.ADVICE, List.of(Map.of("text", studentSummary)), null, 0.7).strip();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GradeResponse(List<GradeResult> results) {
    }

    // ---------- Gemini çağrısı ----------

    /** schema null ise düz metin, değilse şemaya uygun JSON metni döner. */
    private String generate(String system, List<Map<String, Object>> parts, Map<String, Object> schema, double temperature) {
        if (!isConfigured()) {
            throw new AiException("Yapay zeka ayarlanmamış (GEMINI_API_KEY yok).");
        }
        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("temperature", temperature);
        if (schema != null) {
            generationConfig.put("responseMimeType", "application/json");
            generationConfig.put("responseSchema", schema);
        }
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", system))),
                "contents", List.of(Map.of("role", "user", "parts", parts)),
                "generationConfig", generationConfig);
        try {
            return extractText(call(body));
        } catch (JacksonException e) {
            throw new AiException("Yapay zekanın cevabı anlaşılamadı. Tekrar dene.", e);
        }
    }

    /**
     * Ücretsiz katmanda model bazen "yoğunum" (503) ya da "çok istek" (429) der. Kısa beklemelerle tekrar
     * dener; son denemede yedek modele geçer.
     */
    private String call(Map<String, Object> body) {
        List<String> attempts = fallbackModel.isBlank() || fallbackModel.equals(model)
                ? List.of(model, model, model)
                : List.of(model, model, fallbackModel);
        AiException last = null;
        for (int i = 0; i < attempts.size(); i++) {
            try {
                return callOnce(attempts.get(i), body);
            } catch (RetryableAiException e) {
                last = e;
                log.info("Gemini ({}) geçici hata verdi, deneme {}/{}", attempts.get(i), i + 1, attempts.size());
                sleep(RETRY_DELAYS[i]);
            }
        }
        throw last;
    }

    private String callOnce(String modelName, Map<String, Object> body) {
        try {
            return http.post()
                    .uri("/models/{model}:generateContent", modelName)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            if (status == 429 || status >= 500) {
                throw new RetryableAiException(messageFor(e.getStatusCode()), e);
            }
            log.warn("Gemini hata döndü: {} {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new AiException(messageFor(e.getStatusCode()), e);
        } catch (ResourceAccessException e) {
            throw new RetryableAiException("Yapay zekaya bağlanılamadı (internet bağlantısını kontrol et).", e);
        } catch (RestClientException e) {
            // Ör. model cevabı zamanında bitiremedi (okuma zaman aşımı)
            throw new RetryableAiException("Yapay zeka zamanında cevap vermedi. Biraz sonra tekrar dene.", e);
        }
    }

    private String extractText(String raw) {
        JsonNode root = json.readTree(raw);
        JsonNode candidate = root.path("candidates").path(0);
        if (candidate.isMissingNode()) {
            String reason = root.path("promptFeedback").path("blockReason").asString("bilinmiyor");
            throw new AiException("Yapay zeka bu isteği işlemeyi reddetti (" + reason + ").");
        }
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            // Düşünme özetleri (thought) cevaba dahil değil
            if (!part.path("thought").asBoolean(false) && part.has("text")) {
                text.append(part.get("text").asString());
            }
        }
        if (text.isEmpty()) {
            throw new AiException("Yapay zeka boş cevap döndü (" + candidate.path("finishReason").asString("?") + ").");
        }
        return text.toString();
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException("Yapay zeka isteği iptal edildi.", e);
        }
    }

    /** Tekrar denemeye değer hata (yoğunluk, kota, bağlantı). */
    private static class RetryableAiException extends AiException {
        RetryableAiException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private static String messageFor(HttpStatusCode status) {
        return switch (status.value()) {
            case 429 -> "Yapay zekanın ücretsiz kullanım sınırı doldu. Birkaç dakika sonra tekrar dene.";
            case 400 -> "Yapay zeka isteği kabul etmedi (fotoğraf biçimi desteklenmiyor olabilir).";
            case 401, 403 -> "Gemini API anahtarı geçersiz ya da yetkisiz.";
            case 404 -> "Gemini modeli bulunamadı (app.ai.gemini.model ayarını kontrol et).";
            case 500, 502, 503, 504 -> "Gemini şu an yoğun ya da erişilemiyor. Biraz sonra tekrar dene.";
            default -> "Yapay zeka hata verdi (" + status.value() + ").";
        };
    }

    // ---------- Şema yardımcıları ----------

    private static Map<String, Object> image(byte[] data, String mimeType) {
        return Map.of("inlineData", Map.of("mimeType", mimeType, "data", Base64.getEncoder().encodeToString(data)));
    }

    private static Map<String, Object> type(String type) {
        return Map.of("type", type);
    }

    /** Sıralı özellik listesi: props("ad", şema, "ad2", şema2, ...) */
    private static LinkedHashMap<String, Object> props(Object... nameSchemaPairs) {
        LinkedHashMap<String, Object> properties = new LinkedHashMap<>();
        for (int i = 0; i < nameSchemaPairs.length; i += 2) {
            properties.put((String) nameSchemaPairs[i], nameSchemaPairs[i + 1]);
        }
        return properties;
    }

    private static Map<String, Object> object(LinkedHashMap<String, Object> properties, List<String> required) {
        return Map.of(
                "type", "OBJECT",
                "properties", properties,
                "required", required,
                "propertyOrdering", List.copyOf(properties.keySet()));
    }
}
