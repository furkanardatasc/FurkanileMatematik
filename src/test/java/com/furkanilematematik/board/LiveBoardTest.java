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
}
