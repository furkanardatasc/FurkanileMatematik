package com.furkanilematematik.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Öğretmenin bir ya da birkaç öğrencisine gönderdiği dosya (çalışma kâğıdı, PDF, Word...). */
@Entity
@Table(name = "shared_files")
public class SharedFile {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.forLanguageTag("tr"))
            .withZone(ZoneId.of("Europe/Istanbul"));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id")
    private User teacher;

    @Column(name = "original_name", nullable = false, length = 200)
    private String originalName;

    @Column(nullable = false, length = 200)
    private String path;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(length = 500)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "shared_file_recipients",
            joinColumns = @JoinColumn(name = "file_id"),
            inverseJoinColumns = @JoinColumn(name = "student_id"))
    private Set<User> recipients = new LinkedHashSet<>();

    protected SharedFile() {
    }

    public SharedFile(User teacher, String originalName, String path, long sizeBytes, String note,
                      Set<User> recipients) {
        this.teacher = teacher;
        this.originalName = originalName;
        this.path = path;
        this.sizeBytes = sizeBytes;
        this.note = note;
        this.recipients = new LinkedHashSet<>(recipients);
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isTeacher(Long userId) {
        return teacher.getId().equals(userId);
    }

    public boolean isRecipient(Long userId) {
        return recipients.stream().anyMatch(r -> r.getId().equals(userId));
    }

    public boolean canView(Long userId) {
        return isTeacher(userId) || isRecipient(userId);
    }

    /** Dosya türünü gösteren küçük simge. */
    public String getIcon() {
        String ext = extension();
        return switch (ext) {
            case "pdf" -> "📕";
            case "doc", "docx", "odt", "rtf", "txt" -> "📄";
            case "xls", "xlsx", "ods", "csv" -> "📊";
            case "ppt", "pptx", "odp" -> "📽️";
            case "jpg", "jpeg", "png", "webp", "gif", "heic", "heif" -> "🖼️";
            default -> "📎";
        };
    }

    public String getSizeLabel() {
        if (sizeBytes < 1024) {
            return sizeBytes + " B";
        }
        if (sizeBytes < 1024 * 1024) {
            return Math.round(sizeBytes / 1024.0) + " KB";
        }
        return String.format(Locale.forLanguageTag("tr"), "%.1f MB", sizeBytes / (1024.0 * 1024.0));
    }

    public String getCreatedAtLabel() {
        return DATE.format(createdAt);
    }

    public String getRecipientNames() {
        List<String> names = recipients.stream().map(User::getFullName)
                .sorted(Comparator.naturalOrder()).toList();
        return String.join(", ", names);
    }

    private String extension() {
        int dot = originalName.lastIndexOf('.');
        return dot < 0 ? "" : originalName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public Long getId() { return id; }
    public User getTeacher() { return teacher; }
    public String getOriginalName() { return originalName; }
    public String getPath() { return path; }
    public long getSizeBytes() { return sizeBytes; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
    public Set<User> getRecipients() { return recipients; }
}
