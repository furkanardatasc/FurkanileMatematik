package com.furkanilematematik.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Soru ve çözüm fotoğraflarını, ödeme dekontlarını diskte saklar. Veritabanında sadece göreli yol tutulur. */
@Service
public class FileStorageService {

    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "image/gif", "gif",
            "image/heic", "heic",
            "image/heif", "heif");

    /** Dekontta PDF de olabilir (banka uygulamaları çoğunlukla PDF verir). */
    private static final Map<String, String> RECEIPT_EXTENSIONS = withPdf();

    private final Path root;

    public FileStorageService(@Value("${app.upload-dir}") String uploadDir) throws IOException {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    public String store(MultipartFile file) {
        String extension = extensionOf(file, EXTENSIONS);
        if (extension == null) {
            throw new BusinessException("Sadece fotoğraf yükleyebilirsin (JPG, PNG, WEBP veya HEIC).");
        }
        return save(file, extension);
    }

    /** Öğretmenin paylaştığı belgeler: uzantıya göre kabul edilir (telefonlar Word/Excel türünü çoğu zaman bildirmez). */
    static final Map<String, String> DOCUMENT_TYPES = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("odt", "application/vnd.oasis.opendocument.text"),
            Map.entry("ods", "application/vnd.oasis.opendocument.spreadsheet"),
            Map.entry("odp", "application/vnd.oasis.opendocument.presentation"),
            Map.entry("rtf", "application/rtf"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("png", "image/png"),
            Map.entry("webp", "image/webp"),
            Map.entry("gif", "image/gif"),
            Map.entry("heic", "image/heic"),
            Map.entry("heif", "image/heif"));

    /** Paylaşılan belge. Dosya adının uzantısı izinli türlerden biri olmalı. */
    public String storeDocument(MultipartFile file) {
        String extension = documentExtension(file.getOriginalFilename());
        if (extension == null) {
            throw new BusinessException(
                    "Bu dosya türü gönderilemez. PDF, Word, Excel, PowerPoint, metin ya da fotoğraf gönderebilirsin.");
        }
        return save(file, extension);
    }

    /** İzinli belge uzantısı (küçük harf) ya da null. */
    static String documentExtension(String fileName) {
        if (fileName == null) {
            return null;
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return null;
        }
        String extension = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return DOCUMENT_TYPES.containsKey(extension) ? extension : null;
    }

    /** Ödeme dekontu: fotoğraf ya da PDF. */
    public String storeReceipt(MultipartFile file) {
        String extension = extensionOf(file, RECEIPT_EXTENSIONS);
        if (extension == null) {
            throw new BusinessException("Dekont fotoğraf ya da PDF olmalı.");
        }
        return save(file, extension);
    }

    private static String extensionOf(MultipartFile file, Map<String, String> allowed) {
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        return allowed.get(contentType);
    }

    private String save(MultipartFile file, String extension) {
        LocalDate today = LocalDate.now();
        String relative = "%d/%02d/%s.%s".formatted(today.getYear(), today.getMonthValue(), UUID.randomUUID(), extension);
        Path target = resolve(relative);
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        } catch (IOException e) {
            throw new UncheckedIOException("Dosya kaydedilemedi", e);
        }
        return relative;
    }

    /** Dosyayı siler; yoksa ya da silinemezse sessizce geçer. */
    public void deleteQuietly(String relative) {
        if (relative == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(relative));
        } catch (IOException | IllegalArgumentException e) {
            // yetim dosya kalması sorun değil
        }
    }

    public Path resolve(String relative) {
        Path path = root.resolve(relative).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Geçersiz dosya yolu: " + relative);
        }
        return path;
    }

    public static MediaType mediaTypeOf(String relative) {
        String extension = relative.substring(relative.lastIndexOf('.') + 1);
        if (DOCUMENT_TYPES.containsKey(extension)) {
            return MediaType.parseMediaType(DOCUMENT_TYPES.get(extension));
        }
        return RECEIPT_EXTENSIONS.entrySet().stream()
                .filter(e -> e.getValue().equals(extension))
                .map(e -> MediaType.parseMediaType(e.getKey()))
                .findFirst()
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
    }

    private static Map<String, String> withPdf() {
        Map<String, String> map = new HashMap<>(EXTENSIONS);
        map.put("application/pdf", "pdf");
        return Map.copyOf(map);
    }
}
