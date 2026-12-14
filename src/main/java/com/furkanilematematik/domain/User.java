package com.furkanilematematik.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    /** Giriş adı: kayıt olanlarda e-posta, yöneticinin açtığı hesaplarda kullanıcı adı (@ içermez). */
    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status;

    @Column(name = "is_admin", nullable = false)
    private boolean admin;

    /** Sadece öğrenciler için (1-12). */
    @Column(name = "grade_level")
    private Integer gradeLevel;

    /** Sadece öğretmenler için: öğrencinin öğretmene bağlanmak için girdiği kod. */
    @Column(name = "invite_code", unique = true, length = 12)
    private String inviteCode;

    /** Öğretmen özel ders veriyorsa öğrencilerine takvim görünür. */
    @Column(name = "gives_lessons", nullable = false)
    private boolean givesLessons;

    @Column(name = "lesson_minutes", nullable = false)
    private int lessonMinutes = 60;

    /** Öğrencinin bağlı olduğu öğretmenler. */
    @ManyToMany
    @JoinTable(name = "teacher_students",
            joinColumns = @JoinColumn(name = "student_id"),
            inverseJoinColumns = @JoinColumn(name = "teacher_id"))
    private Set<User> teachers = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Günlük tekrar hatırlatmasının en son gönderildiği gün. */
    @Column(name = "review_reminded_on")
    private LocalDate reviewRemindedOn;

    /** Aydınlatma metninin onaylandığı an (KVKK). */
    @Column(name = "privacy_accepted_at")
    private Instant privacyAcceptedAt;

    /** Öğrenci 18 yaşında ya da büyük: kendi onayı yeterli. */
    @Column(name = "is_adult", nullable = false)
    private boolean adult;

    /** Bir velinin onay verdiği an. Reşit olmayan öğrencide yapay zeka ancak bundan sonra açılır. */
    @Column(name = "parent_consent_at")
    private Instant parentConsentAt;

    /** Öğrencinin velisini davet ettiği kod. */
    @Column(name = "parent_invite_code", unique = true, length = 12)
    private String parentInviteCode;

    /** Öğretmen: velilerin göreceği IBAN ve alıcı adı. */
    @Column(length = 34)
    private String iban;

    @Column(name = "iban_holder", length = 100)
    private String ibanHolder;

    /** Öğretmen: ay sonunda borcu olan velilere hatırlatma gitsin mi. */
    @Column(name = "payment_reminders", nullable = false)
    private boolean paymentReminders = true;

    /** Yöneticinin verdiği geçici şifreyle açılan hesap: ilk girişte şifre değiştirilir. */
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    /** E-postanın koda doğrulandığı an. Kullanıcı adıyla giren hesaplarda boş kalır (e-postaları yok). */
    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isTeacher() {
        return role == Role.TEACHER;
    }

    public boolean isStudent() {
        return role == Role.STUDENT;
    }

    public boolean isParent() {
        return role == Role.PARENT;
    }

    public boolean isPending() {
        return status == UserStatus.PENDING;
    }

    public boolean isDisabled() {
        return status == UserStatus.DISABLED;
    }

    /** Giriş adı e-posta değil, yöneticinin verdiği kullanıcı adı mı. */
    public boolean isUsernameLogin() {
        return email != null && !email.contains("@");
    }

    /** Giriş adı e-posta ve henüz koda doğrulanmadı (kullanıcı adıyla girenler hiç doğrulama görmez). */
    public boolean isEmailVerificationPending() {
        return emailVerifiedAt == null && email != null && email.contains("@");
    }

    /**
     * Öğrencinin soruları yapay zekaya (yurt dışına) gönderilebilir mi? 18 yaşında ya da büyükse kendi onayı,
     * değilse velisinin onayı gerekir.
     */
    public boolean isAiAllowed() {
        return !isStudent() || adult || parentConsentAt != null;
    }

    /** Öğretmen ekranında "veli onayı bekleniyor" etiketi için. */
    public boolean isAwaitingParentConsent() {
        return isStudent() && !isAiAllowed();
    }

    public String getGradeLabel() {
        return gradeLevel == null ? "" : GradeLevels.label(gradeLevel);
    }

    public String getCreatedAtLabel() {
        return TimeLabels.full(createdAt);
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public void setStatus(UserStatus status) {
        this.status = status;
    }

    public boolean isAdmin() {
        return admin;
    }

    public void setAdmin(boolean admin) {
        this.admin = admin;
    }

    public Integer getGradeLevel() {
        return gradeLevel;
    }

    public void setGradeLevel(Integer gradeLevel) {
        this.gradeLevel = gradeLevel;
    }

    public String getInviteCode() {
        return inviteCode;
    }

    public void setInviteCode(String inviteCode) {
        this.inviteCode = inviteCode;
    }

    public boolean isGivesLessons() {
        return givesLessons;
    }

    public void setGivesLessons(boolean givesLessons) {
        this.givesLessons = givesLessons;
    }

    public int getLessonMinutes() {
        return lessonMinutes;
    }

    public void setLessonMinutes(int lessonMinutes) {
        this.lessonMinutes = lessonMinutes;
    }

    public LocalDate getReviewRemindedOn() {
        return reviewRemindedOn;
    }

    public void setReviewRemindedOn(LocalDate reviewRemindedOn) {
        this.reviewRemindedOn = reviewRemindedOn;
    }

    public Instant getPrivacyAcceptedAt() {
        return privacyAcceptedAt;
    }

    public void setPrivacyAcceptedAt(Instant privacyAcceptedAt) {
        this.privacyAcceptedAt = privacyAcceptedAt;
    }

    public boolean isAdult() {
        return adult;
    }

    public void setAdult(boolean adult) {
        this.adult = adult;
    }

    public Instant getParentConsentAt() {
        return parentConsentAt;
    }

    public void setParentConsentAt(Instant parentConsentAt) {
        this.parentConsentAt = parentConsentAt;
    }

    public String getParentInviteCode() {
        return parentInviteCode;
    }

    public void setParentInviteCode(String parentInviteCode) {
        this.parentInviteCode = parentInviteCode;
    }

    public String getIban() {
        return iban;
    }

    /** "TR12 0006 1005 ..." biçiminde, okunması kolay IBAN. */
    public String getIbanLabel() {
        return iban == null ? null : iban.replaceAll("(.{4})(?!$)", "$1 ");
    }

    public void setIban(String iban) {
        this.iban = iban;
    }

    public String getIbanHolder() {
        return ibanHolder;
    }

    public void setIbanHolder(String ibanHolder) {
        this.ibanHolder = ibanHolder;
    }

    public boolean isPaymentReminders() {
        return paymentReminders;
    }

    public void setPaymentReminders(boolean paymentReminders) {
        this.paymentReminders = paymentReminders;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public void setEmailVerifiedAt(Instant emailVerifiedAt) {
        this.emailVerifiedAt = emailVerifiedAt;
    }

    public Set<User> getTeachers() {
        return teachers;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
