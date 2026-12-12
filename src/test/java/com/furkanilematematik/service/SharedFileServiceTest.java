package com.furkanilematematik.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SharedFileServiceTest {

    @Test
    void acceptsOnlyDocumentAndImageExtensions() {
        assertThat(FileStorageService.documentExtension("Ödev 3.PDF")).isEqualTo("pdf");
        assertThat(FileStorageService.documentExtension("deneme.docx")).isEqualTo("docx");
        assertThat(FileStorageService.documentExtension("tablo.xlsx")).isEqualTo("xlsx");
        assertThat(FileStorageService.documentExtension("foto.heic")).isEqualTo("heic");
        assertThat(FileStorageService.documentExtension("virus.exe")).isNull();
        assertThat(FileStorageService.documentExtension("sayfa.html")).isNull();
        assertThat(FileStorageService.documentExtension("app.apk")).isNull();
        assertThat(FileStorageService.documentExtension("uzantisiz")).isNull();
        assertThat(FileStorageService.documentExtension("nokta.")).isNull();
        assertThat(FileStorageService.documentExtension(null)).isNull();
    }

    @Test
    void cleansDisplayName() {
        assertThat(SharedFileService.cleanName("C:\\Users\\ali\\Ödev 1.pdf")).isEqualTo("Ödev 1.pdf");
        assertThat(SharedFileService.cleanName("klasor/alt/test.docx")).isEqualTo("test.docx");
        assertThat(SharedFileService.cleanName("  ")).isEqualTo("dosya");
        assertThat(SharedFileService.cleanName(null)).isEqualTo("dosya");
        String longName = "a".repeat(300) + ".pdf";
        String cleaned = SharedFileService.cleanName(longName);
        assertThat(cleaned).hasSize(SharedFileService.MAX_NAME_LENGTH).endsWith(".pdf");
    }
}
