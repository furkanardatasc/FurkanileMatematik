package com.furkanilematematik.board;

import org.junit.jupiter.api.Test;
import org.springframework.web.context.request.async.DeferredResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiveBoardTest {

    private static final long TEACHER = 1;
    private static final long STUDENT = 2;
    private static final long STRANGER = 3;

    private final LiveBoard board = new LiveBoard("123456", TEACHER, STUDENT, "Öğretmen", "Öğrenci");

    private static List<float[]> pts(float... xy) {
        List<float[]> list = new java.util.ArrayList<>();
        for (int i = 0; i < xy.length; i += 2) {
            list.add(new float[]{xy[i], xy[i + 1]});
        }
        return list;
    }

    @Test
    void studentDrawsOnlyWithPermission() {
        board.addStroke(TEACHER, "t1", 1, "#000000", 0.005f, "pen", pts(0.1f, 0.1f, 0.2f, 0.2f));
        assertThatThrownBy(() -> board.addStroke(STUDENT, "s1", 1, "#000000", 0.005f, "pen", pts(0.5f, 0.5f)))
                .isInstanceOf(BoardException.class);

        board.setStudentCanDraw(TEACHER, true);
        board.addStroke(STUDENT, "s1", 1, "#000000", 0.005f, "pen", pts(0.5f, 0.5f));
        board.setStudentCanDraw(TEACHER, false);
        assertThatThrownBy(() -> board.addStroke(STUDENT, "s1", 1, "#000000", 0.005f, "pen", pts(0.6f, 0.6f)))
                .isInstanceOf(BoardException.class);

        assertThatThrownBy(() -> board.setStudentCanDraw(STUDENT, true)).isInstanceOf(BoardException.class);
        assertThatThrownBy(() -> board.say(STRANGER, "merhaba")).isInstanceOf(BoardException.class);
        assertThat((List<?>) board.snapshot(TEACHER).get("strokes")).hasSize(2);
    }

    @Test
    void strokeChunksAppendAndOnlyOwnerOrTeacherCanUndo() {
        board.setStudentCanDraw(TEACHER, true);
        board.addStroke(STUDENT, "s1", 1, "#000000", 0.005f, "pen", pts(0.1f, 0.1f));
        board.addStroke(STUDENT, "s1", 1, "#000000", 0.005f, "pen", pts(0.2f, 0.2f, 0.3f, 0.3f));
        assertThatThrownBy(() -> board.addStroke(TEACHER, "s1", 1, "#000000", 0.005f, "pen", pts(0.4f, 0.4f)))
                .isInstanceOf(BoardException.class);

        @SuppressWarnings("unchecked")
        Map<String, Object> stroke = ((List<Map<String, Object>>) board.snapshot(STUDENT).get("strokes")).get(0);
        assertThat((List<?>) stroke.get("pts")).hasSize(3);

        board.addStroke(TEACHER, "t1", 1, "#000000", 0.005f, "pen", pts(0.5f, 0.5f));
        assertThatThrownBy(() -> board.removeStroke(STUDENT, "t1")).isInstanceOf(BoardException.class);
        board.removeStroke(TEACHER, "s1");
        assertThat((List<?>) board.snapshot(STUDENT).get("strokes")).hasSize(1);
    }

    @Test
    void waitingClientGetsNewEventsImmediately() {
        long since = (long) board.snapshot(STUDENT).get("seq");
        DeferredResult<Map<String, Object>> result = new DeferredResult<>(25_000L);
        board.await(since, result);
        assertThat(result.hasResult()).isFalse();

        board.say(TEACHER, "Merhaba, 3. soruya bakalım");
        assertThat(result.hasResult()).isTrue();
        @SuppressWarnings("unchecked")
        Map<String, Object> events = (Map<String, Object>) result.getResult();
        assertThat((List<?>) events.get("events")).hasSize(1);
    }

    @Test
    void staleClientIsToldToReload() {
        DeferredResult<Map<String, Object>> result = new DeferredResult<>(25_000L);
        board.await(999, result);
        assertThat(result.getResult()).isEqualTo(Map.of("reset", true));
    }

    @Test
    void pagesAndDocumentAreTeacherOnly() {
        assertThatThrownBy(() -> board.addBlankPage(STUDENT)).isInstanceOf(BoardException.class);
        board.addBlankPage(TEACHER);
        assertThat(board.snapshot(TEACHER).get("pageCount")).isEqualTo(2);
        assertThat(board.snapshot(TEACHER).get("page")).isEqualTo(2);
        assertThatThrownBy(() -> board.goToPage(TEACHER, 3)).isInstanceOf(BoardException.class);

        board.openDocument(TEACHER, new LiveBoard.Document("2026/12/x.pdf", "deneme.pdf", "pdf", true), 1);
        board.setDocumentPages(TEACHER, 5);
        assertThat(board.snapshot(STUDENT).get("pageCount")).isEqualTo(5);
        assertThat(board.close()).isNotNull();
        assertThat(board.isClosed()).isTrue();
    }

    @Test
    void studentRaisesHandAndTeacherGivesFloor() {
        board.setHand(STUDENT, true);
        assertThat(board.snapshot(TEACHER).get("handUp")).isEqualTo(true);
        assertThatThrownBy(() -> board.setHand(TEACHER, true)).isInstanceOf(BoardException.class);
        assertThatThrownBy(() -> board.setHand(STRANGER, true)).isInstanceOf(BoardException.class);
        assertThatThrownBy(() -> board.setStudentVoice(STUDENT, true)).isInstanceOf(BoardException.class);

        assertThat(board.snapshot(STUDENT).get("studentMuted")).isEqualTo(false);
        board.setStudentVoice(TEACHER, false);
        assertThat(board.snapshot(STUDENT).get("studentMuted")).isEqualTo(true);
        board.setStudentVoice(TEACHER, true);
        assertThat(board.snapshot(STUDENT).get("handUp")).isEqualTo(false);
        assertThat(board.snapshot(STUDENT).get("studentMuted")).isEqualTo(false);
    }

    @Test
    void singleStudentSnapshotKeepsTheOldFields() {
        Map<String, Object> teacher = board.snapshot(TEACHER);
        assertThat(teacher.get("studentCanDraw")).isEqualTo(false);
        assertThat(teacher.get("handUp")).isEqualTo(false);
        assertThat(teacher.get("studentMuted")).isEqualTo(false);
        assertThat(students(teacher)).singleElement()
                .satisfies(s -> assertThat(s).containsEntry("id", STUDENT).containsEntry("name", "Öğrenci"));

        board.say(STUDENT, "Anlamadım");
        assertThat(chat(board.snapshot(TEACHER))).singleElement()
                .satisfies(m -> assertThat(m).containsEntry("author", "Öğrenci"));
    }

    // ---------- Grup dersi ----------

    private static final long ALI = 2;
    private static final long AYSE = 4;

    private static LiveBoard groupBoard() {
        LiveBoard group = new LiveBoard("654321", TEACHER, "Öğretmen");
        group.addStudent(ALI, "Ali");
        group.addStudent(AYSE, "Ayşe");
        return group;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> students(Map<String, Object> snapshot) {
        return (List<Map<String, Object>>) snapshot.get("students");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> chat(Map<String, Object> snapshot) {
        return (List<Map<String, Object>>) snapshot.get("chat");
    }

    private static Map<String, Object> student(LiveBoard board, long id) {
        return students(board.snapshot(TEACHER)).stream().filter(s -> s.get("id").equals(id)).findFirst()
                .orElseThrow();
    }

    @Test
    void handsArePerStudent() {
        LiveBoard group = groupBoard();
        group.setHand(AYSE, true);
        group.setHand(ALI, true);

        assertThat(group.snapshot(ALI).get("handUp")).isEqualTo(true);
        assertThat(group.snapshot(TEACHER).get("handUp")).isEqualTo(true);
        // Önce Ayşe kaldırdı: öğretmen listesinde önce o
        assertThat((long) student(group, AYSE).get("handOrder")).isLessThan((long) student(group, ALI).get("handOrder"));

        // Öğrenci başkasının elini indiremez
        assertThatThrownBy(() -> group.setHand(AYSE, ALI, false)).isInstanceOf(BoardException.class);
        assertThatThrownBy(() -> group.setHand(TEACHER, ALI, true)).isInstanceOf(BoardException.class);

        group.setHand(TEACHER, ALI, false);
        assertThat(group.snapshot(ALI).get("handUp")).isEqualTo(false);
        assertThat(group.snapshot(AYSE).get("handUp")).isEqualTo(true);

        // Öğretmen öğrenci belirtmeden indirirse herkesin eli iner
        group.setHand(TEACHER, false);
        assertThat(group.snapshot(AYSE).get("handUp")).isEqualTo(false);
        assertThatThrownBy(() -> group.setHand(TEACHER, 99L, false)).isInstanceOf(BoardException.class);
    }

    @Test
    void muteIsPerStudentAndGivingTheFloorLowersOnlyThatHand() {
        LiveBoard group = groupBoard();
        group.setHand(ALI, true);
        group.setHand(AYSE, true);

        group.setStudentVoice(TEACHER, AYSE, false);
        assertThat(group.snapshot(AYSE).get("studentMuted")).isEqualTo(true);
        assertThat(group.snapshot(ALI).get("studentMuted")).isEqualTo(false);
        assertThat(group.snapshot(TEACHER).get("studentMuted")).isEqualTo(false); // herkes sessizde değil

        // Herkesi sessize al
        group.setStudentVoice(TEACHER, false);
        assertThat(group.snapshot(ALI).get("studentMuted")).isEqualTo(true);
        assertThat(group.snapshot(TEACHER).get("studentMuted")).isEqualTo(true);

        // Ali'ye söz ver: sadece Ali'nin sesi açılır ve eli iner
        group.setStudentVoice(TEACHER, ALI, true);
        assertThat(group.snapshot(ALI).get("studentMuted")).isEqualTo(false);
        assertThat(group.snapshot(ALI).get("handUp")).isEqualTo(false);
        assertThat(group.snapshot(AYSE).get("studentMuted")).isEqualTo(true);
        assertThat(group.snapshot(AYSE).get("handUp")).isEqualTo(true);

        assertThatThrownBy(() -> group.setStudentVoice(ALI, AYSE, true)).isInstanceOf(BoardException.class);

        // Herkesin sesini aç
        group.setStudentVoice(TEACHER, true);
        assertThat(students(group.snapshot(TEACHER))).allSatisfy(s -> assertThat(s.get("muted")).isEqualTo(false));
    }

    @Test
    void voiceEventSaysWhichStudentItIsFor() {
        LiveBoard group = groupBoard();
        long since = (long) group.snapshot(AYSE).get("seq");
        DeferredResult<Map<String, Object>> result = new DeferredResult<>(25_000L);
        group.await(since, result);

        group.setStudentVoice(TEACHER, AYSE, false);

        @SuppressWarnings("unchecked")
        Map<String, Object> event = ((List<Map<String, Object>>) ((Map<String, Object>) result.getResult())
                .get("events")).get(0);
        assertThat(event).containsEntry("type", "voice").containsEntry("student", AYSE).containsEntry("on", false);
        assertThat((List<?>) event.get("students")).hasSize(2);
    }

    @Test
    void drawingPermissionIsPerStudent() {
        LiveBoard group = groupBoard();
        group.setStudentCanDraw(TEACHER, ALI, true);
        group.addStroke(ALI, "a1", 1, "#000000", 0.005f, "pen", pts(0.1f, 0.1f));
        assertThatThrownBy(() -> group.addStroke(AYSE, "y1", 1, "#000000", 0.005f, "pen", pts(0.2f, 0.2f)))
                .isInstanceOf(BoardException.class);
        assertThat(group.snapshot(ALI).get("canDraw")).isEqualTo(true);
        assertThat(group.snapshot(AYSE).get("canDraw")).isEqualTo(false);
        assertThat(group.snapshot(TEACHER).get("studentCanDraw")).isEqualTo(false);

        group.setStudentCanDraw(TEACHER, true); // herkese izin
        group.addStroke(AYSE, "y1", 1, "#000000", 0.005f, "pen", pts(0.2f, 0.2f));
        assertThat(group.snapshot(TEACHER).get("studentCanDraw")).isEqualTo(true);
        // Öğrenci başkasının çizgisini geri alamaz
        assertThatThrownBy(() -> group.removeStroke(AYSE, "a1")).isInstanceOf(BoardException.class);
    }

    @Test
    void chatShowsEachAuthorsName() {
        LiveBoard group = groupBoard();
        group.say(ALI, "Merhaba");
        group.say(AYSE, "Selam");
        group.say(TEACHER, "Başlayalım");
        assertThat(chat(group.snapshot(ALI))).extracting(m -> m.get("author"))
                .containsExactly("Ali", "Ayşe", "Öğretmen");
    }

    @Test
    void studentAddedMidLessonCanJoinAndOthersAreTold() {
        LiveBoard group = groupBoard();
        assertThat(group.isParticipant(STRANGER)).isFalse();
        assertThatThrownBy(() -> group.say(STRANGER, "Ben de")).isInstanceOf(BoardException.class);

        long since = (long) group.snapshot(TEACHER).get("seq");
        DeferredResult<Map<String, Object>> result = new DeferredResult<>(25_000L);
        group.await(since, result);

        assertThat(group.addStudent(STRANGER, "Can")).isTrue();
        assertThat(group.addStudent(STRANGER, "Can")).isFalse();
        assertThat(group.addStudent(TEACHER, "Öğretmen")).isFalse();
        assertThat(group.isParticipant(STRANGER)).isTrue();
        group.say(STRANGER, "Geldim");

        @SuppressWarnings("unchecked")
        Map<String, Object> event = ((List<Map<String, Object>>) ((Map<String, Object>) result.getResult())
                .get("events")).get(0);
        assertThat(event.get("type")).isEqualTo("students");
        assertThat((List<?>) event.get("students")).hasSize(3);
    }

    @Test
    void reconnectingStudentGetsOwnState() {
        LiveBoard group = groupBoard();
        group.setHand(ALI, true);
        group.setStudentVoice(TEACHER, AYSE, false);
        group.setStudentCanDraw(TEACHER, AYSE, true);

        Map<String, Object> ali = group.snapshot(ALI);
        assertThat(ali).containsEntry("handUp", true).containsEntry("studentMuted", false)
                .containsEntry("canDraw", false).containsEntry("teacher", false);
        Map<String, Object> ayse = group.snapshot(AYSE);
        assertThat(ayse).containsEntry("handUp", false).containsEntry("studentMuted", true)
                .containsEntry("canDraw", true);
    }
}
