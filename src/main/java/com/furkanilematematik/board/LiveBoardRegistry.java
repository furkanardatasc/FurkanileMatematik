package com.furkanilematematik.board;

import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.VideoLesson;
import com.furkanilematematik.service.FileStorageService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Açık derslerin tahtaları (ders koduna göre). Bellekte; ders bitince ya da 6 saat sonra silinir. */
@Component
public class LiveBoardRegistry {

    private final Map<String, LiveBoard> boards = new ConcurrentHashMap<>();
    private final FileStorageService storage;

    public LiveBoardRegistry(FileStorageService storage) {
        this.storage = storage;
    }

    /** Var olan tahta (süresi dolmamışsa) ya da null. */
    public LiveBoard find(String code) {
        LiveBoard board = boards.get(code);
        if (board != null && expired(board)) {
            close(code);
            return null;
        }
        return board;
    }

    /** Dersin tahtası; yoksa açılır. Derse sonradan eklenen öğrenciler tahtaya da eklenir. */
    public LiveBoard getOrCreate(VideoLesson lesson) {
        LiveBoard board = boards.computeIfAbsent(lesson.getCode(), code -> new LiveBoard(code,
                lesson.getTeacher().getId(), lesson.getTeacher().getFullName()));
        for (User student : lesson.getStudents()) {
            board.addStudent(student.getId(), student.getFullName());
        }
        return board;
    }

    public void close(String code) {
        LiveBoard board = boards.remove(code);
        if (board != null) {
            LiveBoard.Document uploaded = board.close();
            if (uploaded != null) {
                storage.deleteQuietly(uploaded.path());
            }
        }
    }

    /** Bitirilmeden bırakılan dersler: 6 saat sonra temizlenir. */
    @Scheduled(fixedDelay = 15 * 60 * 1000)
    public void cleanUp() {
        boards.values().stream().filter(LiveBoardRegistry::expired).map(LiveBoard::getCode).toList()
                .forEach(this::close);
    }

    private static boolean expired(LiveBoard board) {
        return board.getCreatedAt().plus(VideoLesson.MAX_LENGTH).isBefore(Instant.now());
    }
}
