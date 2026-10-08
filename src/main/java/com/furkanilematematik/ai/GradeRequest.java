package com.furkanilematematik.ai;

/**
 * Değerlendirilecek tek bir açık uçlu cevap.
 *
 * @param index           sonuçları eşleştirmek için sıra numarası
 * @param questionText    soru metni (yoksa fotoğraf kullanılır)
 * @param image           soru fotoğrafı (metin yoksa), yoksa null
 * @param imageMimeType   fotoğraf türü, ör. "image/jpeg"
 * @param referenceAnswer bilinen doğru cevap (yoksa null; yapay zeka kendisi çözer)
 * @param studentAnswer   öğrencinin yazdığı cevap
 */
public record GradeRequest(int index, String questionText, byte[] image, String imageMimeType,
                           String referenceAnswer, String studentAnswer) {
}
