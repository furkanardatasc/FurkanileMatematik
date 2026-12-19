package com.furkanilematematik.web;

import com.furkanilematematik.board.BoardException;
import com.furkanilematematik.board.LiveBoard;
import com.furkanilematematik.board.LiveBoardRegistry;
import com.furkanilematematik.domain.SharedFile;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.BusinessException;
import com.furkanilematematik.service.FileStorageService;
import com.furkanilematematik.service.SharedFileService;
import com.furkanilematematik.service.VideoLessonService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Canlı dersin ortak tahtası ve mesajları (JSON). Değişiklikler "long polling" ile anında dağıtılır:
 * istemci /olaylar'ı çağırır, yeni olay gelene kadar (en fazla 25 sn) cevap bekletilir.
 */
@RestController
@RequestMapping("/goruntulu/{code}/tahta")
public class LiveBoardController {

    private static final long WAIT_MILLIS = 25_000;
    private static final Pattern STROKE_ID = Pattern.compile("[A-Za-z0-9_-]{1,40}");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Set<String> TOOLS = Set.of("pen", "marker", "eraser");
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "gif");

    private final LiveBoardRegistry boards;
    private final VideoLessonService lessons;
    private final SharedFileService sharedFiles;
    private final FileStorageService storage;

    public LiveBoardController(LiveBoardRegistry boards, VideoLessonService lessons, SharedFileService sharedFiles,
                               FileStorageService storage) {
        this.boards = boards;
        this.lessons = lessons;
        this.sharedFiles = sharedFiles;
        this.storage = storage;
    }

    public record StrokeChunk(String id, int page, String color, float width, String tool, List<float[]> pts) {
    }

    public record IdRequest(String id) {
    }

    public record PageRequest(int page) {
    }

    /** student: tek öğrenci için; yoksa bütün öğrenciler. */
    public record AllowRequest(boolean allowed, Long student) {
    }

    public record TextRequest(String text) {
    }

    public record FileRequest(Long fileId) {
    }

    @GetMapping("/durum")
    public Map<String, Object> state(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code) {
        return board(me, code).snapshot(me.getId());
    }

    @GetMapping("/olaylar")
    public DeferredResult<Map<String, Object>> events(@AuthenticationPrincipal AppUserDetails me,
                                                      @PathVariable("code") String code,
                                                      @RequestParam(name = "since") long since) {
        LiveBoard board = board(me, code);
        DeferredResult<Map<String, Object>> result = new DeferredResult<>(WAIT_MILLIS);
        board.await(since, result);
        return result;
    }

    @PostMapping("/cizgi")
    public Map<String, Object> stroke(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                      @RequestBody StrokeChunk chunk) {
        if (chunk.id() == null || !STROKE_ID.matcher(chunk.id()).matches()
                || chunk.color() == null || !COLOR.matcher(chunk.color()).matches()
                || chunk.tool() == null || !TOOLS.contains(chunk.tool())
                || !(chunk.width() > 0 && chunk.width() <= 0.1f)
                || chunk.pts() == null || chunk.pts().isEmpty() || chunk.pts().size() > 1000
                || !chunk.pts().stream().allMatch(LiveBoardController::validPoint)) {
            throw new BoardException("Geçersiz çizim.");
        }
        board(me, code).addStroke(me.getId(), chunk.id(), chunk.page(), chunk.color().toLowerCase(Locale.ROOT),
                chunk.width(), chunk.tool(), chunk.pts());
        return ok();
    }

    private static boolean validPoint(float[] p) {
        return p != null && p.length == 2 && p[0] >= -0.1f && p[0] <= 1.1f && p[1] >= -0.1f && p[1] <= 1.1f;
    }

    @PostMapping("/geri-al")
    public Map<String, Object> undo(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                    @RequestBody IdRequest request) {
        board(me, code).removeStroke(me.getId(), request.id());
        return ok();
    }

    @PostMapping("/temizle")
    public Map<String, Object> clear(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                     @RequestBody PageRequest request) {
        board(me, code).clearPage(me.getId(), request.page());
        return ok();
    }

    @PostMapping("/sayfa")
    public Map<String, Object> page(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                    @RequestBody PageRequest request) {
        board(me, code).goToPage(me.getId(), request.page());
        return ok();
    }

    @PostMapping("/bos-sayfa")
    public Map<String, Object> blankPage(@AuthenticationPrincipal AppUserDetails me,
                                         @PathVariable("code") String code) {
        board(me, code).addBlankPage(me.getId());
        return ok();
    }

    @PostMapping("/sayfa-sayisi")
    public Map<String, Object> pageCount(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                         @RequestBody PageRequest request) {
        board(me, code).setDocumentPages(me.getId(), request.page());
        return ok();
    }

    @PostMapping("/izin")
    public Map<String, Object> permission(@AuthenticationPrincipal AppUserDetails me,
                                          @PathVariable("code") String code, @RequestBody AllowRequest request) {
        board(me, code).setStudentCanDraw(me.getId(), request.student(), request.allowed());
        return ok();
    }

    private static final Logger log = LoggerFactory.getLogger(LiveBoardController.class);

    public record DiagnosticRequest(String event, String detail) {
    }

    /** Görüntülü dersteki mikrofon/kamera sorunlarını sunucu günlüğüne yazar (kişisel bilgi yok, sadece rol). */
    @PostMapping("/tani")
    public Map<String, Object> diagnostic(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                          @RequestBody DiagnosticRequest request) {
        LiveBoard board = board(me, code);
        log.info("Görüntü tanı [{}] {}: {} {}", code, board.isTeacher(me.getId()) ? "öğretmen" : "öğrenci",
                clip(request.event(), 40), clip(request.detail(), 300));
        return ok();
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return "";
        }
        String clean = value.replaceAll("[\\r\\n\\t]", " ");
        return clean.length() > max ? clean.substring(0, max) : clean;
    }

    /** student: öğretmen belli bir öğrencinin elini indirir; yoksa kendi eli (öğrenci) ya da herkesinki (öğretmen). */
    public record HandRequest(boolean up, Long student) {
    }

    /** student: tek öğrenci için; yoksa bütün öğrenciler. */
    public record VoiceRequest(boolean on, Long student) {
    }

    @PostMapping("/el")
    public Map<String, Object> hand(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                    @RequestBody HandRequest request) {
        board(me, code).setHand(me.getId(), request.student(), request.up());
        return ok();
    }

    @PostMapping("/soz")
    public Map<String, Object> voice(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                     @RequestBody VoiceRequest request) {
        board(me, code).setStudentVoice(me.getId(), request.student(), request.on());
        return ok();
    }

    public record StudentRequest(Long studentId) {
    }

    /** Öğretmen ders sürerken bir öğrencisini daha derse ekler (öğrenciye bildirim gider). */
    @PostMapping("/ogrenci-ekle")
    public Map<String, Object> addStudent(@AuthenticationPrincipal AppUserDetails me,
                                          @PathVariable("code") String code, @RequestBody StudentRequest request) {
        LiveBoard board = board(me, code);
        if (!board.isTeacher(me.getId())) {
            throw new BoardException("Bunu sadece öğretmen yapabilir.");
        }
        User student = lessons.addStudent(me.getId(), board.getCode(), request.studentId());
        board.addStudent(student.getId(), student.getFullName());
        return Map.of("ok", true, "name", student.getFullName());
    }

    @PostMapping("/mesaj")
    public Map<String, Object> message(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                       @RequestBody TextRequest request) {
        board(me, code).say(me.getId(), request.text());
        return ok();
    }

    /** Öğretmen bilgisayarından/telefonundan PDF ya da fotoğraf yükleyip tahtada açar. */
    @PostMapping("/belge")
    public Map<String, Object> upload(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                      @RequestParam(name = "file") MultipartFile file) {
        LiveBoard board = board(me, code);
        if (!board.isTeacher(me.getId())) {
            throw new BoardException("Bunu sadece öğretmen yapabilir.");
        }
        String kind = boardKind(file.getOriginalFilename());
        if (kind == null) {
            throw new BoardException("Tahtada sadece PDF ya da fotoğraf açılabilir.");
        }
        String path = storage.storeDocument(file);
        open(board, me, new LiveBoard.Document(path, SharedFileService.cleanName(file.getOriginalFilename()), kind, true));
        return ok();
    }

    /** Daha önce gönderdiği dosyalardan birini tahtada açar. */
    @PostMapping("/belge-sec")
    public Map<String, Object> choose(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                                      @RequestBody FileRequest request) {
        LiveBoard board = board(me, code);
        SharedFile file = sharedFiles.getForViewer(request.fileId(), me.getId());
        if (!file.isTeacher(me.getId())) {
            throw new BoardException("Bunu sadece öğretmen yapabilir.");
        }
        String kind = boardKind(file.getOriginalName());
        if (kind == null) {
            throw new BoardException("Tahtada sadece PDF ya da fotoğraf açılabilir.");
        }
        open(board, me, new LiveBoard.Document(file.getPath(), file.getOriginalName(), kind, false));
        return ok();
    }

    @PostMapping("/belge-kapat")
    public Map<String, Object> closeDocument(@AuthenticationPrincipal AppUserDetails me,
                                             @PathVariable("code") String code) {
        LiveBoard.Document previous = board(me, code).closeDocument(me.getId());
        deleteIfUploaded(previous);
        return ok();
    }

    @GetMapping("/belge")
    public ResponseEntity<Resource> document(@AuthenticationPrincipal AppUserDetails me,
                                             @PathVariable("code") String code) {
        LiveBoard.Document doc = board(me, code).getDocument();
        if (doc == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        Path path = storage.resolve(doc.path());
        if (!Files.isRegularFile(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok()
                .contentType(FileStorageService.mediaTypeOf(doc.path()))
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(new FileSystemResource(path));
    }

    private void open(LiveBoard board, AppUserDetails me, LiveBoard.Document doc) {
        LiveBoard.Document previous = board.openDocument(me.getId(), doc, 1);
        deleteIfUploaded(previous);
    }

    private void deleteIfUploaded(LiveBoard.Document doc) {
        if (doc != null && doc.uploaded()) {
            storage.deleteQuietly(doc.path());
        }
    }

    static String boardKind(String fileName) {
        if (fileName == null || fileName.lastIndexOf('.') < 0) {
            return null;
        }
        String extension = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (extension.equals("pdf")) {
            return "pdf";
        }
        return IMAGE_EXTENSIONS.contains(extension) ? "image" : null;
    }

    /**
     * Tahta bellekte varsa ondan, yoksa veritabanındaki açık dersten (katılımcı mı diye bakarak).
     * Tahtada olmayan kişi için de veritabanına bakılır: derse sonradan eklenen öğrenci böylece girebilir.
     */
    private LiveBoard board(AppUserDetails me, String code) {
        String normalized = code == null ? "" : code.replaceAll("\\D", "");
        LiveBoard board = boards.find(normalized);
        if (board == null) {
            board = boards.getOrCreate(lessons.join(me.getId(), normalized));
        } else if (!board.isParticipant(me.getId())) {
            try {
                board = boards.getOrCreate(lessons.join(me.getId(), normalized));
            } catch (BusinessException e) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
        }
        if (!board.isParticipant(me.getId()) || board.isClosed()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return board;
    }

    private static Map<String, Object> ok() {
        return Map.of("ok", true);
    }

    @ExceptionHandler({BoardException.class, BusinessException.class})
    public ResponseEntity<Map<String, Object>> rejected(RuntimeException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
