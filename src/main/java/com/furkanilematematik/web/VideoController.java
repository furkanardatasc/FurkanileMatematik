package com.furkanilematematik.web;

import com.furkanilematematik.board.LiveBoardRegistry;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.VideoLesson;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.SharedFileService;
import com.furkanilematematik.service.UserService;
import com.furkanilematematik.service.VideoLessonService;
import com.furkanilematematik.video.JitsiConfig;
import com.furkanilematematik.video.JitsiTokens;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Instant;

/** Görüntülü ders: başlatma (öğretmen), kodla katılma, ders odası ve bitirme. */
@Controller
public class VideoController {

    private final VideoLessonService lessons;
    private final UserService userService;
    private final JitsiConfig jitsi;
    private final JitsiTokens tokens;
    private final LiveBoardRegistry boards;
    private final SharedFileService sharedFiles;

    public VideoController(VideoLessonService lessons, UserService userService, JitsiConfig jitsi, JitsiTokens tokens,
                           LiveBoardRegistry boards, SharedFileService sharedFiles) {
        this.boards = boards;
        this.sharedFiles = sharedFiles;
        this.lessons = lessons;
        this.userService = userService;
        this.jitsi = jitsi;
        this.tokens = tokens;
    }

    /** Açık dersler ve kodla katılma. */
    @GetMapping("/goruntulu")
    public String index(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("activeLessons", lessons.activeFor(me.getId()));
        model.addAttribute("videoEnabled", jitsi.isEnabled());
        return "video/index";
    }

    @PostMapping("/goruntulu/katil")
    public String joinByCode(@AuthenticationPrincipal AppUserDetails me, @RequestParam(name = "code") String code) {
        VideoLesson lesson = lessons.join(me.getId(), code);
        return "redirect:/goruntulu/" + lesson.getCode();
    }

    @PostMapping("/ogretmen/ogrenciler/{id}/goruntulu")
    public String start(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long studentId) {
        VideoLesson lesson = lessons.start(me.getId(), studentId);
        return "redirect:/goruntulu/" + lesson.getCode();
    }

    @GetMapping("/goruntulu/{code}")
    public String room(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code, Model model) {
        VideoLesson lesson = lessons.join(me.getId(), code);
        User user = userService.get(me.getId());
        boolean teacher = lesson.isTeacher(me.getId());
        model.addAttribute("lesson", lesson);
        model.addAttribute("isTeacher", teacher);
        model.addAttribute("other", teacher ? lesson.getStudent() : lesson.getTeacher());
        model.addAttribute("videoEnabled", jitsi.isEnabled());
        model.addAttribute("videoDomain", jitsi.getDomain());
        model.addAttribute("videoScript", jitsi.getScriptUrl());
        model.addAttribute("videoRoom", jitsi.roomName(lesson.getRoom()));
        model.addAttribute("jwt", tokens.create(user.getId(), user.getFullName(), lesson.getRoom(), teacher, Instant.now()));
        model.addAttribute("backUrl", teacher ? "/ogretmen/ogrenciler/" + lesson.getStudent().getId() : "/goruntulu");
        if (teacher) {
            model.addAttribute("boardFiles", sharedFiles.sentBy(me.getId()).stream()
                    .filter(f -> LiveBoardController.boardKind(f.getOriginalName()) != null).toList());
        }
        return "video/room";
    }

    @PostMapping("/goruntulu/{code}/bitir")
    public String end(@AuthenticationPrincipal AppUserDetails me, @PathVariable("code") String code,
                      RedirectAttributes redirect) {
        VideoLesson lesson = lessons.end(me.getId(), code);
        boards.close(lesson.getCode());
        redirect.addFlashAttribute("basari", "Görüntülü ders bitti. İstersen ders notunu yazabilirsin.");
        return "redirect:/ogretmen/ogrenciler/" + lesson.getStudent().getId();
    }
}
