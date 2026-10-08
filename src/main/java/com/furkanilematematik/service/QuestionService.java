package com.furkanilematematik.service;

import com.furkanilematematik.domain.NotificationType;
import com.furkanilematematik.domain.Question;
import com.furkanilematematik.domain.QuestionReply;
import com.furkanilematematik.domain.QuestionStatus;
import com.furkanilematematik.domain.Topic;
import com.furkanilematematik.repository.QuestionReplyRepository;
import com.furkanilematematik.repository.QuestionRepository;
import com.furkanilematematik.repository.TopicRepository;
import com.furkanilematematik.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class QuestionService {

    private static final int MAX_NOTE_LENGTH = 2000;
    private static final int MAX_REPLY_LENGTH = 5000;

    private final QuestionRepository questions;
    private final QuestionReplyRepository replies;
    private final UserRepository users;
    private final TopicRepository topics;
    private final FileStorageService storage;
    private final ApplicationEventPublisher events;
    private final ReviewService reviews;
    private final NotificationService notifications;

    public QuestionService(QuestionRepository questions, QuestionReplyRepository replies, UserRepository users,
                           TopicRepository topics, FileStorageService storage, ApplicationEventPublisher events,
                           ReviewService reviews, NotificationService notifications) {
        this.questions = questions;
        this.replies = replies;
        this.users = users;
        this.topics = topics;
        this.storage = storage;
        this.events = events;
        this.reviews = reviews;
        this.notifications = notifications;
    }

    /** Öğretmen cevap anahtarını düzeltir: şık sayısı (şıksızsa 0), doğru şık ve kısa cevap. */
    @Transactional
    public void updateAnswerKey(Long questionId, Long teacherId, Integer choiceCount, String answerChoice,
                                String answerText) {
        Question question = getForViewer(questionId, teacherId);
        if (!question.isOwnedByTeacher(teacherId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        question.setAnswerKey(choiceCount, answerChoice, clean(answerText, 500));
        if (question.isMultipleChoice() && question.getAnswerChoice() == null) {
            throw new BusinessException("Çoktan seçmeli soruda doğru şıkkı seç.");
        }
    }

    @Transactional
    public Question create(Long studentId, Long teacherId, Long topicId, String note, MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new BusinessException("Lütfen sorunun fotoğrafını ekle.");
        }
        if (teacherId == null || !users.isLinked(teacherId, studentId)) {
            throw new BusinessException("Bu öğretmene soru gönderemezsin.");
        }
        Question question = new Question();
        question.setStudent(users.getReferenceById(studentId));
        question.setTeacher(users.getReferenceById(teacherId));
        question.setTopic(findTopic(topicId));
        question.setNote(clean(note, MAX_NOTE_LENGTH));
        question.setStatus(QuestionStatus.WAITING);
        question.setImagePath(storage.store(image));
        Question saved = questions.save(question);
        // Öğrencinin takıldığı soru otomatik olarak tekrar listesine girer
        reviews.addQuestion(saved.getStudent(), saved);
        events.publishEvent(new QuestionCreatedEvent(saved.getId()));
        notifications.notify(teacherId, NotificationType.NEW_QUESTION,
                "Yeni soru: " + saved.getStudent().getFullName(),
                saved.getNote() != null ? saved.getNote() : "📷 Fotoğraflı soru gönderdi",
                "/sorular/" + saved.getId());
        return saved;
    }

    /** Soruyu sadece sahibi olan öğrenci ve öğretmeni görebilir; diğerlerine 404 döner. */
    public Question getForViewer(Long questionId, Long userId) {
        Question question = questions.findById(questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!question.isOwnedByStudent(userId) && !question.isOwnedByTeacher(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return question;
    }

    public QuestionReply getReplyForViewer(Long replyId, Long userId) {
        QuestionReply reply = replies.findById(replyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        getForViewer(reply.getQuestion().getId(), userId);
        return reply;
    }

    @Transactional
    public void reply(Long questionId, Long userId, String body, MultipartFile image) {
        Question question = getForViewer(questionId, userId);
        String text = clean(body, MAX_REPLY_LENGTH);
        boolean hasImage = image != null && !image.isEmpty();
        if (text == null && !hasImage) {
            throw new BusinessException("Bir açıklama yaz ya da fotoğraf ekle.");
        }

        String imagePath = hasImage ? storage.store(image) : null;
        replies.save(new QuestionReply(question, users.getReferenceById(userId), text, imagePath));

        String preview = text != null ? text : "📷 Fotoğraf gönderdi";
        String link = "/sorular/" + questionId + "#son";
        if (question.isOwnedByTeacher(userId)) {
            if (question.getStatus() == QuestionStatus.WAITING) {
                question.setStatus(QuestionStatus.ANSWERED);
            }
            notifications.notify(question.getStudent().getId(), NotificationType.QUESTION_REPLY,
                    "Sorunun cevabı geldi", question.getTeacher().getFullName() + ": " + preview, link);
        } else {
            if (question.getStatus() == QuestionStatus.ANSWERED) {
                // Öğrenci çözümün altına tekrar yazdıysa ("anlamadım") soru öğretmenin kuyruğuna geri düşer
                question.setStatus(QuestionStatus.WAITING);
            }
            notifications.notify(question.getTeacher().getId(), NotificationType.QUESTION_REPLY,
                    question.getStudent().getFullName() + " sorusunun altına yazdı", preview, link);
        }
        question.touch();
    }

    @Transactional
    public void markSolved(Long questionId, Long userId) {
        Question question = getForViewer(questionId, userId);
        if (question.getStatus() != QuestionStatus.SOLVED) {
            question.markSolved(users.getReferenceById(userId));
            question.touch();
        }
    }

    @Transactional
    public void reopen(Long questionId, Long userId) {
        Question question = getForViewer(questionId, userId);
        if (question.getStatus() == QuestionStatus.SOLVED) {
            boolean teacherReplied = replies.existsByQuestionIdAndAuthorId(questionId, question.getTeacher().getId());
            question.reopen(teacherReplied);
            question.touch();
        }
    }

    @Transactional
    public void changeTopic(Long questionId, Long teacherId, Long topicId) {
        Question question = getForViewer(questionId, teacherId);
        if (!question.isOwnedByTeacher(teacherId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        question.setTopic(findTopic(topicId));
    }

    public List<Question> teacherQuestions(Long teacherId, QuestionStatus status) {
        if (status == null) {
            return questions.findByTeacherIdOrderByUpdatedAtDesc(teacherId);
        }
        if (status == QuestionStatus.WAITING) {
            return questions.findByTeacherIdAndStatusOrderByCreatedAtAsc(teacherId, status);
        }
        return questions.findByTeacherIdAndStatusOrderByUpdatedAtDesc(teacherId, status);
    }

    public List<Question> studentQuestions(Long studentId, QuestionStatus status) {
        return status == null
                ? questions.findByStudentIdOrderByUpdatedAtDesc(studentId)
                : questions.findByStudentIdAndStatusOrderByUpdatedAtDesc(studentId, status);
    }

    /** Sekmelerdeki sayılar: "WAITING" → 3 ... */
    public Map<String, Long> teacherCounts(Long teacherId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (QuestionStatus status : QuestionStatus.values()) {
            counts.put(status.name(), questions.countByTeacherIdAndStatus(teacherId, status));
        }
        return counts;
    }

    public Map<String, Long> studentCounts(Long studentId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (QuestionStatus status : QuestionStatus.values()) {
            counts.put(status.name(), questions.countByStudentIdAndStatus(studentId, status));
        }
        return counts;
    }

    public long countFor(Long teacherId, Long studentId) {
        return questions.countByTeacherIdAndStudentId(teacherId, studentId);
    }

    public long countFor(Long teacherId, Long studentId, QuestionStatus status) {
        return questions.countByTeacherIdAndStudentIdAndStatus(teacherId, studentId, status);
    }

    private Topic findTopic(Long topicId) {
        if (topicId == null) {
            return null;
        }
        return topics.findById(topicId).orElseThrow(() -> new BusinessException("Seçilen konu bulunamadı."));
    }

    private static String clean(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        if (stripped.length() > maxLength) {
            throw new BusinessException("Metin çok uzun (en fazla " + maxLength + " karakter).");
        }
        return stripped;
    }
}
