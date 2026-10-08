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
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Soru ve çözüm fotoğraflarını diskte saklar. Veritabanında sadece göreli yol tutulur. */
@Service
public class FileStorageService {

    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "image/gif", "gif",
            "image/heic", "heic",
            "image/heif", "heif");

    private final Path root;

    public FileStorageService(@Value("${app.upload-dir}") String uploadDir) throws IOException {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    public String store(MultipartFile file) {
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        String extension = EXTENSIONS.get(contentType);
        if (extension == null) {
            throw new BusinessException("Sadece fotoğraf yükleyebilirsin (JPG, PNG, WEBP veya HEIC).");
        }
        LocalDate today = LocalDate.now();
        String relative = "%d/%02d/%s.%s".formatted(today.getYear(), today.getMonthValue(), UUID.randomUUID(), extension);
        Path target = resolve(relative);
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        } catch (IOException e) {
            throw new UncheckedIOException("Fotoğraf kaydedilemedi", e);
        }
        return relative;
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
        return EXTENSIONS.entrySet().stream()
                .filter(e -> e.getValue().equals(extension))
                .map(e -> MediaType.parseMediaType(e.getKey()))
                .findFirst()
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
    }
}
