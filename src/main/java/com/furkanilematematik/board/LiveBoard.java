package com.furkanilematematik.board;

import org.springframework.web.context.request.async.DeferredResult;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bir canlı dersin ortak tahtası: çizgiler, açık belge, sayfa, öğrencinin çizme izni ve mesajlar.
 * Sadece bellekte tutulur (ders bitince ya da sunucu yeniden başlayınca silinir). Bütün metotlar senkronize.
 * Her değişiklik sıra numaralı bir olay olur; bekleyen istemcilere (long polling) hemen gönderilir.
 */
public class LiveBoard {

    static final int MAX_LOG = 4000;
    static final int MAX_CHAT = 300;
    static final int MAX_POINTS = 400_000;
    static final int MAX_BLANK_PAGES = 50;

    /** Çizgi: noktalar 0..1 aralığında (sayfa genişliği/yüksekliğine göre), böylece her ekranda aynı yere düşer. */
    public static final class Stroke {
        final String id;
        final long authorId;
        final int page;
        final String color;
        final float width;
        final String tool;
        final List<float[]> points = new ArrayList<>();

        Stroke(String id, long authorId, int page, String color, float width, String tool) {
            this.id = id;
            this.authorId = authorId;
            this.page = page;
            this.color = color;
            this.width = width;
            this.tool = tool;
        }

        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", id);
            map.put("by", authorId);
            map.put("page", page);
            map.put("color", color);
            map.put("width", width);
            map.put("tool", tool);
            map.put("pts", points);
            return map;
        }
    }

    /** Tahtaya açılan belge (PDF ya da fotoğraf). uploaded: ders içinde yüklendi, ders bitince silinir. */
    public record Document(String path, String name, String kind, boolean uploaded) {
    }

    public record ChatMessage(long authorId, String author, String text, Instant at) {
    }

    private final String code;
    private final long teacherId;
    private final long studentId;
    private final String teacherName;
    private final String studentName;
    private final Instant createdAt = Instant.now();

    private long seq;
    private final Deque<Map<String, Object>> log = new ArrayDeque<>();
    private final LinkedHashMap<String, Stroke> strokes = new LinkedHashMap<>();
    private int totalPoints;
    private int page = 1;
    private int blankPages = 1;
    private int documentPages = 1;
    private Document document;
    private boolean studentCanDraw;
    private boolean handUp;
    /** Öğrencinin mikrofonu varsayılan olarak hep açık; sadece öğretmen kapatıp açar. */
    private boolean studentMuted;
    private long docVersion;
    private final Deque<ChatMessage> chat = new ArrayDeque<>();
    private final List<Waiter> waiters = new ArrayList<>();
    private boolean closed;

    private record Waiter(long since, DeferredResult<Map<String, Object>> result) {
    }

    public LiveBoard(String code, long teacherId, long studentId, String teacherName, String studentName) {
        this.code = code;
        this.teacherId = teacherId;
        this.studentId = studentId;
        this.teacherName = teacherName;
        this.studentName = studentName;
    }

    public String getCode() {
        return code;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isParticipant(long userId) {
        return userId == teacherId || userId == studentId;
    }

    public boolean isTeacher(long userId) {
        return userId == teacherId;
    }

    public synchronized Document getDocument() {
        return document;
    }

    public synchronized boolean canDraw(long userId) {
        return isTeacher(userId) || (userId == studentId && studentCanDraw);
    }

    // ---------- Durum ve olaylar ----------

    public synchronized Map<String, Object> snapshot(long userId) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("seq", seq);
        map.put("me", userId);
        map.put("teacher", isTeacher(userId));
        map.put("canDraw", canDraw(userId));
        map.put("studentCanDraw", studentCanDraw);
        map.put("handUp", handUp);
        map.put("studentMuted", studentMuted);
        map.put("page", page);
        map.put("pageCount", pageCount());
        map.put("doc", documentMap());
        map.put("strokes", strokes.values().stream().map(Stroke::toMap).toList());
        map.put("chat", chat.stream().map(this::chatMap).toList());
        map.put("closed", closed);
        return map;
    }

    /** since'ten sonraki olaylar; yoksa yenisi gelene kadar bekler. Kayıt çok eskiyse istemci baştan yükler. */
    public synchronized void await(long since, DeferredResult<Map<String, Object>> result) {
        Map<String, Object> ready = eventsSince(since);
        if (ready != null) {
            result.setResult(ready);
            return;
        }
        Waiter waiter = new Waiter(since, result);
        waiters.add(waiter);
        result.onCompletion(() -> removeWaiter(waiter));
        result.onTimeout(() -> result.setResult(Map.of("events", List.of(), "seq", since)));
    }

    private synchronized void removeWaiter(Waiter waiter) {
        waiters.remove(waiter);
    }

    private Map<String, Object> eventsSince(long since) {
        if (closed) {
            return Map.of("closed", true);
        }
        if (since > seq) {
            return Map.of("reset", true);
        }
        if (since == seq) {
            return null;
        }
        Map<String, Object> first = log.peekFirst();
        if (first == null || (long) first.get("seq") > since + 1) {
            return Map.of("reset", true);
        }
        List<Map<String, Object>> events = new ArrayList<>();
        for (Map<String, Object> event : log) {
            if ((long) event.get("seq") > since) {
                events.add(event);
            }
        }
        return Map.of("events", events, "seq", seq);
    }

    private void publish(String type, Map<String, Object> data) {
        Map<String, Object> event = new LinkedHashMap<>(data);
        event.put("seq", ++seq);
        event.put("type", type);
        log.addLast(event);
        while (log.size() > MAX_LOG) {
            log.removeFirst();
        }
        List<Waiter> ready = new ArrayList<>(waiters);
        waiters.clear();
        for (Waiter waiter : ready) {
            Map<String, Object> result = eventsSince(waiter.since());
            if (result != null) {
                waiter.result().setResult(result);
            } else {
                waiters.add(waiter);
            }
        }
    }

    // ---------- Çizim ----------

    /** Çizginin yeni parçası: aynı id ile gelen noktalar çizginin devamıdır. */
    public synchronized void addStroke(long userId, String id, int strokePage, String color, float width, String tool,
                                       List<float[]> points) {
        requireDraw(userId);
        if (strokePage < 1 || strokePage > pageCount()) {
            throw new BoardException("Geçersiz sayfa.");
        }
        Stroke stroke = strokes.get(id);
        if (stroke == null) {
            stroke = new Stroke(id, userId, strokePage, color, width, tool);
            strokes.put(id, stroke);
        } else if (stroke.authorId != userId) {
            throw new BoardException("Bu çizgi başkasının.");
        }
        if (totalPoints + points.size() > MAX_POINTS) {
            throw new BoardException("Tahta çok doldu. Sayfayı temizle ya da yeni sayfaya geç.");
        }
        stroke.points.addAll(points);
        totalPoints += points.size();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", id);
        data.put("by", userId);
        data.put("page", strokePage);
        data.put("color", color);
        data.put("width", width);
        data.put("tool", tool);
        data.put("pts", points);
        publish("stroke", data);
    }

    /** Geri al: kendi son çizgisini (öğretmen herhangi bir çizgiyi) siler. */
    public synchronized void removeStroke(long userId, String id) {
        Stroke stroke = strokes.get(id);
        if (stroke == null) {
            return;
        }
        if (stroke.authorId != userId && !isTeacher(userId)) {
            throw new BoardException("Sadece kendi çizgini geri alabilirsin.");
        }
        strokes.remove(id);
        totalPoints -= stroke.points.size();
        publish("remove", Map.of("id", id));
    }

    public synchronized void clearPage(long userId, int clearedPage) {
        requireTeacher(userId);
        removeStrokes(s -> s.page == clearedPage);
        publish("clear", Map.of("page", clearedPage));
    }

    private void removeStrokes(java.util.function.Predicate<Stroke> filter) {
        Iterator<Stroke> it = strokes.values().iterator();
        while (it.hasNext()) {
            Stroke s = it.next();
            if (filter.test(s)) {
                totalPoints -= s.points.size();
                it.remove();
            }
        }
    }

    // ---------- Sayfa, belge, izin ----------

    public synchronized void goToPage(long userId, int newPage) {
        requireTeacher(userId);
        if (newPage < 1 || newPage > pageCount()) {
            throw new BoardException("Geçersiz sayfa.");
        }
        page = newPage;
        publish("page", Map.of("page", page));
    }

    public synchronized void addBlankPage(long userId) {
        requireTeacher(userId);
        if (document != null) {
            throw new BoardException("Belge açıkken boş sayfa eklenemez. Önce belgeyi kapat.");
        }
        if (blankPages >= MAX_BLANK_PAGES) {
            throw new BoardException("En fazla " + MAX_BLANK_PAGES + " sayfa olabilir.");
        }
        blankPages++;
        page = blankPages;
        publish("pages", Map.of("pageCount", blankPages, "page", page));
    }

    /** Yeni belge açar (önceki belgedeki ve boş sayfalardaki çizimler silinir). Eski yüklenmiş belge döner. */
    public synchronized Document openDocument(long userId, Document newDocument, int pages) {
        requireTeacher(userId);
        Document previous = document;
        document = newDocument;
        docVersion++;
        documentPages = Math.max(1, pages);
        page = 1;
        removeStrokes(s -> true);
        publish("doc", docEvent());
        return previous;
    }

    /** Belge sayfa sayısını öğretmenin tarayıcısı (PDF'i açınca) bildirir. */
    public synchronized void setDocumentPages(long userId, int pages) {
        requireTeacher(userId);
        if (document == null || pages < 1 || pages > 2000 || pages == documentPages) {
            return;
        }
        documentPages = pages;
        if (page > pages) {
            page = pages;
        }
        publish("pages", Map.of("pageCount", documentPages, "page", page));
    }

    public synchronized Document closeDocument(long userId) {
        requireTeacher(userId);
        Document previous = document;
        if (previous == null) {
            return null;
        }
        document = null;
        blankPages = 1;
        page = 1;
        removeStrokes(s -> true);
        publish("doc", docEvent());
        return previous;
    }

    private Map<String, Object> docEvent() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("doc", documentMap());
        data.put("page", page);
        data.put("pageCount", pageCount());
        return data;
    }

    // ---------- Söz (el kaldırma, mikrofon) ----------

    /** Öğrenci el kaldırır ya da indirir; öğretmen sadece indirebilir. */
    public synchronized void setHand(long userId, boolean up) {
        if (!isParticipant(userId)) {
            throw new BoardException("Bu dersin katılımcısı değilsin.");
        }
        if (up && isTeacher(userId)) {
            throw new BoardException("El kaldırmak öğrenci içindir.");
        }
        if (handUp == up) {
            return;
        }
        handUp = up;
        publish("hand", Map.of("up", up));
    }

    /** Öğretmen öğrenciyi sessize alır ya da sesini açar. Ses açılınca kalkan el de iner. */
    public synchronized void setStudentVoice(long userId, boolean on) {
        requireTeacher(userId);
        studentMuted = !on;
        if (on) {
            handUp = false;
        }
        publish("voice", Map.of("on", on));
    }

    public synchronized void setStudentCanDraw(long userId, boolean allowed) {
        requireTeacher(userId);
        studentCanDraw = allowed;
        publish("perm", Map.of("studentCanDraw", allowed));
    }

    // ---------- Mesajlar ----------

    public synchronized void say(long userId, String text) {
        if (!isParticipant(userId)) {
            throw new BoardException("Bu dersin katılımcısı değilsin.");
        }
        String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) {
            return;
        }
        if (clean.length() > 1000) {
            clean = clean.substring(0, 1000);
        }
        ChatMessage message = new ChatMessage(userId, isTeacher(userId) ? teacherName : studentName, clean,
                Instant.now());
        chat.addLast(message);
        while (chat.size() > MAX_CHAT) {
            chat.removeFirst();
        }
        publish("chat", Map.of("msg", chatMap(message)));
    }

    /** Ders bitti: bekleyenlere bildirilir. Yüklenmiş belge döner (silinsin diye). */
    public synchronized Document close() {
        closed = true;
        publish("closed", Map.of());
        Document doc = document;
        return doc != null && doc.uploaded() ? doc : null;
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    // ---------- Yardımcılar ----------

    private int pageCount() {
        return document == null ? blankPages : documentPages;
    }

    private Map<String, Object> documentMap() {
        if (document == null) {
            return null;
        }
        return Map.of("name", document.name(), "kind", document.kind(), "v", docVersion);
    }

    private Map<String, Object> chatMap(ChatMessage message) {
        return Map.of("by", message.authorId(), "author", message.author(), "text", message.text(),
                "at", message.at().toEpochMilli());
    }

    private void requireDraw(long userId) {
        if (!canDraw(userId)) {
            throw new BoardException(isParticipant(userId)
                    ? "Çizmek için öğretmeninin izin vermesi gerekiyor."
                    : "Bu dersin katılımcısı değilsin.");
        }
    }

    private void requireTeacher(long userId) {
        if (!isTeacher(userId)) {
            throw new BoardException("Bunu sadece öğretmen yapabilir.");
        }
    }
}
