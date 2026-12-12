package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.SharedFile;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.repository.SharedFileRepository;
import com.furkanilematematik.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Dosya paylaşımı: sadece öğretmen gönderir, sadece seçtiği (kendi) öğrencileri görür ve indirir. */
@Service
public class SharedFileService {

    static final int MAX_NAME_LENGTH = 200;

    private final SharedFileRepository files;
    private final UserRepository users;
    private final FileStorageService storage;
    private final NotificationService notifications;

    public SharedFileService(SharedFileRepository files, UserRepository users, FileStorageService storage,
                             NotificationService notifications) {
        this.files = files;
        this.users = users;
        this.storage = storage;
        this.notifications = notifications;
    }

    @Transactional
    public SharedFile send(Long teacherId, Collection<Long> studentIds, MultipartFile file, String note) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Göndermek için bir dosya seç.");
        }
        if (studentIds == null || studentIds.isEmpty()) {
            throw new BusinessException("En az bir öğrenci seç.");
        }
        User teacher = users.findById(teacherId).orElseThrow();
        Set<User> recipients = new LinkedHashSet<>();
        for (Long studentId : new LinkedHashSet<>(studentIds)) {
            if (!users.isLinked(teacherId, studentId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
            recipients.add(users.findById(studentId).orElseThrow());
        }
        String name = cleanName(file.getOriginalFilename());
        String cleanNote = note == null || note.isBlank() ? null : note.strip();
        if (cleanNote != null && cleanNote.length() > 500) {
            throw new BusinessException("Not en fazla 500 karakter olabilir.");
        }
        String path = storage.storeDocument(file);
        SharedFile saved = files.save(new SharedFile(teacher, name, path, file.getSize(), cleanNote, recipients));
        for (User student : recipients) {
            notifications.notify(student.getId(), NotificationType.FILE_SHARED,
                    teacher.getFullName() + " sana dosya gönderdi", name, "/dosyalar");
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<SharedFile> sentBy(Long teacherId) {
        return files.findByTeacherIdOrderByCreatedAtDesc(teacherId);
    }

    @Transactional(readOnly = true)
    public List<SharedFile> receivedBy(Long studentId) {
        return files.findForStudent(studentId);
    }

    /** İndirme: sadece gönderen öğretmen ve alıcı öğrenciler. */
    @Transactional(readOnly = true)
    public SharedFile getForViewer(Long fileId, Long userId) {
        SharedFile file = files.findById(fileId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!file.canView(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return file;
    }

    @Transactional
    public void delete(Long teacherId, Long fileId) {
        SharedFile file = files.findById(fileId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!file.isTeacher(teacherId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        files.delete(file);
        storage.deleteQuietly(file.getPath());
    }

    /** Görünen dosya adı: klasör kısmı ve kontrol karakterleri atılır, çok uzunsa kısaltılır (uzantı korunur). */
    public static String cleanName(String original) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").strip();
        if (name.isEmpty()) {
            name = "dosya";
        }
        if (name.length() > MAX_NAME_LENGTH) {
            int dot = name.lastIndexOf('.');
            String extension = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
            name = name.substring(0, MAX_NAME_LENGTH - extension.length()) + extension;
        }
        return name;
    }
}
