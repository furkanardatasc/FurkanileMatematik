package com.furkanilematematik.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Yapay zekanın bir soru fotoğrafı için döndürdüğü sonuç. Alan adları modelden gelen JSON ile aynı.
 * choiceCount şıksız sorularda 0, correctChoice şıksız sorularda null.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiAnalysis(boolean readable, String transcription, Long topicId, String solution,
                         Integer choiceCount, String correctChoice, String answer,
                         List<SimilarQuestion> similarQuestions) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SimilarQuestion(String question, Integer choiceCount, String correctChoice, String answer,
                                  String solution) {
    }

    public List<SimilarQuestion> similarQuestionsOrEmpty() {
        return similarQuestions == null ? List.of() : similarQuestions;
    }
}
