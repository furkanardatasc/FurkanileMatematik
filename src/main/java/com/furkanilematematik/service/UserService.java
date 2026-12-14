package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import com.furkanilematematik.repository.UserRepository;
import com.furkanilematematik.web.RegisterForm;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notifications;
    private final ParentService parents;
    private final EmailCodeService emailCodes;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder, NotificationService notifications,
                       ParentService parents, EmailCodeService emailCodes) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.notifications = notifications;
        this.parents = parents;
        this.emailCodes = emailCodes;
    }

    public User get(Long id) {
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional
    public User register(RegisterForm form) {
        String email = form.getEmail().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw new BusinessException("Bu e-posta ile zaten bir hesap var. Giriş yapmayı dene.");
        }

        User user = new User();
        user.setFullName(form.getFullName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setRole(form.getRole());
        user.setPrivacyAcceptedAt(Instant.now());

        switch (form.getRole()) {
            case TEACHER -> {
                // İlk kayıt olan öğretmen yönetici olur; sonrakiler onun onayını bekler
                boolean firstTeacher = !users.existsByAdminTrue();
                user.setAdmin(firstTeacher);
                user.setStatus(firstTeacher ? UserStatus.ACTIVE : UserStatus.PENDING);
                user.setInviteCode(InviteCodes.generate(users::existsByInviteCode));
            }
            case STUDENT -> {
                if (form.getGradeLevel() == null) {
                    throw new BusinessException("Lütfen sınıfını seç.");
                }
                user.setGradeLevel(form.getGradeLevel());
                user.setAdult(form.isAdult());
                user.setStatus(UserStatus.ACTIVE);
                if (StringUtils.hasText(form.getInviteCode())) {
                    user.getTeachers().add(findActiveTeacherByCode(form.getInviteCode()));
                }
            }
            case PARENT -> {
                if (!StringUtils.hasText(form.getParentCode())) {
                    throw new BusinessException("Çocuğunun veli davet kodunu yaz.");
                }
                if (!form.isParentConsent()) {
                    throw new BusinessException("Devam etmek için çocuğunun verilerinin işlenmesine onay vermelisin.");
                }
                user.setStatus(UserStatus.ACTIVE);
            }
        }
        User saved = users.save(user);
        if (saved.isParent()) {
            // Kayıt ile çocuğa bağlanma aynı işlemde: kod geçersizse hesap da açılmaz
            parents.link(saved.getId(), form.getParentCode());
        }
        // E-posta açıksa doğrulama kodu gider; kapalıysa hesap hemen doğrulanmış sayılır
        emailCodes.startVerification(saved);
        return saved;
    }

    /** Öğrenciyi davet koduyla bir öğretmene bağlar ve öğretmeni döner. */
    @Transactional
    public User joinTeacher(Long studentId, String code) {
        User student = get(studentId);
        User teacher = findActiveTeacherByCode(code);
        boolean alreadyLinked = student.getTeachers().stream().anyMatch(t -> t.getId().equals(teacher.getId()));
        if (alreadyLinked) {
            throw new BusinessException(teacher.getFullName() + " zaten öğretmenin.");
        }
        student.getTeachers().add(teacher);
        return teacher;
    }

    public List<User> teachersOf(Long studentId) {
        return users.findTeachersOf(studentId);
    }

    public List<User> studentsOf(Long teacherId) {
        return users.findStudentsOf(teacherId);
    }

    public List<User> teachersWithStatus(UserStatus status) {
        return users.findByRoleAndStatusOrderByCreatedAtAsc(Role.TEACHER, status);
    }

    @Transactional
    public User approveTeacher(Long teacherId) {
        User teacher = pendingTeacher(teacherId);
        teacher.setStatus(UserStatus.ACTIVE);
        notifications.notify(teacher.getId(), NotificationType.ACCOUNT_APPROVED, "Hesabın onaylandı",
                "Artık öğrencilerini davet edip soru almaya başlayabilirsin.", "/");
        return teacher;
    }

    @Transactional
    public User rejectTeacher(Long teacherId) {
        User teacher = pendingTeacher(teacherId);
        users.delete(teacher);
        return teacher;
    }

    @Transactional
    public String regenerateInviteCode(Long teacherId) {
        User teacher = get(teacherId);
        teacher.setInviteCode(InviteCodes.generate(users::existsByInviteCode));
        return teacher.getInviteCode();
    }

    private User pendingTeacher(Long teacherId) {
        User teacher = get(teacherId);
        if (!teacher.isTeacher() || !teacher.isPending()) {
            throw new BusinessException("Bu hesap onay bekleyen bir öğretmen değil.");
        }
        return teacher;
    }

    private User findActiveTeacherByCode(String code) {
        return users.findByInviteCodeAndRoleAndStatus(InviteCodes.normalize(code), Role.TEACHER, UserStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException("Bu davet kodu geçersiz. Öğretmeninden kodu tekrar iste."));
    }
}
