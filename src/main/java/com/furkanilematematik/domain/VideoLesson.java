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
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Görüntülü ders: öğretmen bir ya da birkaç öğrencisiyle başlatır, öğrenciler 6 haneli kodla ya da bildirime
 * dokunarak katılır. Oda adı tahmin edilemez; kod sadece bizim uygulamada ve sadece dersin öğrencileri için geçerlidir.
 */
@Entity
@Table(name = "video_lessons")
public class VideoLesson {

    /** Bu kadar süre sonra bitirilmemiş ders de kapanmış sayılır. */
    public static final Duration MAX_LENGTH = Duration.ofHours(6);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id")
    private User teacher;

    /** Dersin ilk öğrencisi (tek öğrencili eski dersler bu sütunu kullanıyordu). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    /** Derse katılabilen bütün öğrenciler (ilk öğrenci dahil). Az sayıda olduğu için hemen yüklenir. */
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "video_lesson_students",
            joinColumns = @JoinColumn(name = "lesson_id"),
            inverseJoinColumns = @JoinColumn(name = "student_id"))
    @OrderBy("fullName ASC")
    private Set<User> students = new LinkedHashSet<>();

    @Column(nullable = false, length = 6)
    private String code;

    @Column(nullable = false, unique = true, length = 40)
    private String room;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    protected VideoLesson() {
    }

    public VideoLesson(User teacher, User student, String code, String room) {
        this(teacher, List.of(student), code, room);
    }

    public VideoLesson(User teacher, List<User> students, String code, String room) {
        if (students.isEmpty()) {
            throw new IllegalArgumentException("Derste en az bir öğrenci olmalı.");
        }
        this.teacher = teacher;
        this.student = students.get(0);
        this.students.addAll(students);
        this.code = code;
        this.room = room;
    }

    @PrePersist
    void onCreate() {
        startedAt = Instant.now();
    }

    public void end() {
        if (endedAt == null) {
            endedAt = Instant.now();
        }
    }

    public boolean isActive() {
        return endedAt == null && startedAt.isAfter(Instant.now().minus(MAX_LENGTH));
    }

    /** Sadece dersin öğretmeni ve seçilen öğrencileri katılabilir. */
    public boolean isParticipant(Long userId) {
        return isTeacher(userId) || hasStudent(userId);
    }

    public boolean isTeacher(Long userId) {
        return teacher.getId().equals(userId);
    }

    public boolean hasStudent(Long userId) {
        return students.stream().anyMatch(s -> s.getId().equals(userId));
    }

    /** Ders sürerken öğrenci ekler. Zaten derste ise false döner. */
    public boolean addStudent(User newStudent) {
        if (hasStudent(newStudent.getId())) {
            return false;
        }
        return students.add(newStudent);
    }

    /** Birden fazla öğrenci varsa grup dersi. */
    public boolean isGroup() {
        return students.size() > 1;
    }

    /** "Ali Yılmaz, Ayşe Demir" */
    public String getStudentNames() {
        return students.stream().map(User::getFullName).collect(Collectors.joining(", "));
    }

    /** "482 913" gibi okunması kolay kod. */
    public String getCodeLabel() {
        return code.substring(0, 3) + " " + code.substring(3);
    }

    public String getStartedAtLabel() {
        return TimeLabels.relative(startedAt);
    }

    public Long getId() {
        return id;
    }

    public User getTeacher() {
        return teacher;
    }

    /** Dersin ilk öğrencisi. Bütün öğrenciler için {@link #getStudents()}. */
    public User getStudent() {
        return student;
    }

    public List<User> getStudents() {
        return new ArrayList<>(students);
    }

    public String getCode() {
        return code;
    }

    public String getRoom() {
        return room;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }
}
