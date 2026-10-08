package com.furkanilematematik.ai;

import java.util.Map;

/**
 * @param image       soru fotoğrafı
 * @param mimeType    ör. "image/jpeg"
 * @param gradeLevel  öğrencinin sınıfı (bilinmiyorsa null)
 * @param studentNote öğrencinin "nerede takıldım" notu (yoksa null)
 * @param topics      yapay zekanın seçebileceği konular: id → ad
 */
public record AnalysisRequest(byte[] image, String mimeType, Integer gradeLevel, String studentNote,
                              Map<Long, String> topics) {
}
