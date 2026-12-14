package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Yönetim paneli ve hesap işlemleri: yönetici kullanıcı adı + geçici şifreyle hesap açar, öğretmen atar, şifre
 * sıfırlar, hesabı dondurur. Geçici şifreyle açılan hesap ilk girişte şifresini değiştirir.
 */
@Service
public class AccountService {

    /** Karışabilecek karakterler (0/o, 1/l/i) yok. */
    private static final String PASSWORD_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    public static final int MIN_PASSWORD = 8;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notifications;

    public AccountService(UserRepository users, PasswordEncoder passwordEncoder, NotificationService notifications) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.notifications = notifications;
    }

    /** Yeni hesabın giriş bilgileri: geçici şifre sadece bir kez gösterilir, veritabanında özeti tutulur. */
    public record Credentials(User user, String login, String temporaryPassword) {
    }

    // ---------- Yönetici: hesap açma ----------

    /**
     * @param username boşsa addan üretilir (ör. "Ayşe Yılmaz" → "ayse.yilmaz")
     * @param teacherIds öğrenciyse bağlanacağı öğretmenler
     */
    @Transactional
    public Credentials create(Long adminId, Role role, String fullName, String username, Integer gradeLevel,
                              boolean adult, Collection<Long> teacherIds) {
        if (role != Role.STUDENT && role != Role.TEACHER) {
            throw new BusinessException("Panelden öğrenci ya da öğretmen hesabı açılabilir. Veliler davet linkiyle katılır.");
        }
        String name = fullName == null ? "" : fullName.strip().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 100) {
            throw new BusinessException("Ad soyad yaz (en fazla 100 karakter).");
        }
        String login = StringUtils.hasText(username) ? normalizeUsername(username) : uniqueUsername(name);
        if (users.existsByEmail(login)) {
            throw new BusinessException("“" + login + "” kullanıcı adı alınmış. Başka bir ad dene.");
        }

        User user = new User();
        user.setFullName(name);
        user.setEmail(login);
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        String password = temporaryPassword();
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setMustChangePassword(true);
        if (role == Role.STUDENT) {
            if (gradeLevel == null || gradeLevel < 1 || gradeLevel > 12) {
                throw new BusinessException("Öğrencinin sınıfını seç.");
            }
            user.setGradeLevel(gradeLevel);
            user.setAdult(adult);
            user.getTeachers().addAll(activeTeachers(teacherIds));
        } else {
            user.setInviteCode(InviteCodes.generate(users::existsByInviteCode));
        }
        User saved = users.save(user);
        notifyAssigned(saved, saved.getTeachers(), adminId);
        return new Credentials(saved, login, password);
    }

    /** Öğrencinin öğretmenlerini verilen listeyle değiştirir; yeni atanan öğretmenlere bildirim gider. */
    @Transactional
    public User assignTeachers(Long adminId, Long studentId, Collection<Long> teacherIds) {
        User student = get(studentId);
        if (!student.isStudent()) {
            throw new BusinessException("Sadece öğrencilere öğretmen atanır.");
        }
        Set<User> wanted = new HashSet<>(activeTeachers(teacherIds));
        Set<User> added = new HashSet<>(wanted);
        added.removeAll(student.getTeachers());
        student.getTeachers().retainAll(wanted);
        student.getTeachers().addAll(wanted);
        notifyAssigned(student, added, adminId);
        return student;
    }

    @Transactional
    public Credentials resetPassword(Long adminId, Long userId) {
        User user = get(userId);
        if (user.getId().equals(adminId)) {
            throw new BusinessException("Kendi şifreni “Hesabım” sayfasından değiştir.");
        }
        String password = temporaryPassword();
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setMustChangePassword(true);
        return new Credentials(user, user.getEmail(), password);
    }

    /** Dondurulan hesap giriş yapamaz; açık oturumu da bir sonraki istekte kapanır. */
    @Transactional
    public User setDisabled(Long adminId, Long userId, boolean disabled) {
        User user = get(userId);
        if (user.isAdmin() || user.getId().equals(adminId)) {
            throw new BusinessException("Yönetici hesabı dondurulamaz.");
        }
        if (disabled) {
            user.setStatus(UserStatus.DISABLED);
        } else if (user.isDisabled()) {
            user.setStatus(UserStatus.ACTIVE);
        }
        return user;
    }

    public List<User> students() {
        return users.findByRoleOrderByFullNameAsc(Role.STUDENT);
    }

    public List<User> parents() {
        return users.findByRoleOrderByFullNameAsc(Role.PARENT);
    }

    public List<User> activeTeachers() {
        return users.findByRoleAndStatusOrderByCreatedAtAsc(Role.TEACHER, UserStatus.ACTIVE);
    }

    public User get(Long id) {
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    // ---------- Kullanıcı: şifre ----------

    /**
     * İlk giriş: geçici şifre yerine kendi şifresini belirler, aydınlatma metnini onaylar.
     *
     * @param adult öğrenci 18 yaşında ya da büyükse (veli onayı gerekmez)
     */
    @Transactional
    public void completeSetup(Long userId, String newPassword, String repeat, boolean privacyAccepted, boolean adult) {
        User user = get(userId);
        if (user.getPrivacyAcceptedAt() == null) {
            if (!privacyAccepted) {
                throw new BusinessException("Devam etmek için aydınlatma metnini onaylamalısın.");
            }
            user.setPrivacyAcceptedAt(Instant.now());
            if (user.isStudent() && adult) {
                user.setAdult(true);
            }
        }
        setPassword(user, newPassword, repeat);
        user.setMustChangePassword(false);
    }

    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword, String repeat) {
        User user = get(userId);
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BusinessException("Şu anki şifren hatalı.");
        }
        setPassword(user, newPassword, repeat);
    }

    /** Yeni şifre kuralları: 8-72 karakter, iki kez aynı yazılmış. */
    public static void checkNewPassword(String newPassword, String repeat) {
        if (newPassword == null || newPassword.length() < MIN_PASSWORD || newPassword.length() > 72) {
            throw new BusinessException("Şifre en az " + MIN_PASSWORD + " karakter olmalı.");
        }
        if (!newPassword.equals(repeat)) {
            throw new BusinessException("İki şifre birbirini tutmuyor.");
        }
    }

    private void setPassword(User user, String newPassword, String repeat) {
        checkNewPassword(newPassword, repeat);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new BusinessException("Yeni şifre eskisinden farklı olmalı.");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
    }

    // ---------- Yardımcılar ----------

    private List<User> activeTeachers(Collection<Long> teacherIds) {
        if (teacherIds == null || teacherIds.isEmpty()) {
            return List.of();
        }
        List<User> found = users.findAllById(teacherIds);
        if (found.size() != new HashSet<>(teacherIds).size()
                || found.stream().anyMatch(t -> !t.isTeacher() || t.getStatus() != UserStatus.ACTIVE)) {
            throw new BusinessException("Seçilen öğretmenlerden biri geçersiz.");
        }
        return found;
    }

    private void notifyAssigned(User student, Collection<User> teachers, Long adminId) {
        if (!student.isStudent()) {
            return;
        }
        for (User teacher : teachers) {
            if (!teacher.getId().equals(adminId)) {
                notifications.notify(teacher.getId(), NotificationType.STUDENT_ASSIGNED, "Yeni öğrenci",
                        student.getFullName() + " sana öğrenci olarak atandı.", "/ogretmen/ogrenciler/" + student.getId());
            }
        }
    }

    /** Küçük harf, Türkçe karakterler sadeleşir; harf, rakam, nokta, tire, alt çizgi; 3-30 karakter. */
    static String normalizeUsername(String raw) {
        String value = asciiFold(raw.strip()).toLowerCase(Locale.ROOT);
        if (!value.matches("[a-z0-9._-]{3,30}")) {
            throw new BusinessException("Kullanıcı adı 3-30 karakter olmalı; harf, rakam, nokta, tire kullanılabilir.");
        }
        return value;
    }

    /** "Ayşe Nur Yılmaz" → "ayse.yilmaz", alınmışsa "ayse.yilmaz2", "ayse.yilmaz3"... */
    String uniqueUsername(String fullName) {
        String[] parts = asciiFold(fullName).toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "").trim().split(" +");
        String base = parts.length == 1 ? parts[0] : parts[0] + "." + parts[parts.length - 1];
        if (base.length() < 3) {
            base = "kullanici";
        }
        base = base.length() > 26 ? base.substring(0, 26) : base;
        String candidate = base;
        for (int i = 2; users.existsByEmail(candidate); i++) {
            candidate = base + i;
        }
        return candidate;
    }

    private static String asciiFold(String text) {
        String mapped = text.replace('ı', 'i').replace('İ', 'I');
        return Normalizer.normalize(mapped, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Okuması ve yazması kolay geçici şifre, ör. "k7mq-x4pa". */
    static String temporaryPassword() {
        StringBuilder sb = new StringBuilder(9);
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(PASSWORD_ALPHABET.charAt(RANDOM.nextInt(PASSWORD_ALPHABET.length())));
        }
        return sb.toString();
    }
}
