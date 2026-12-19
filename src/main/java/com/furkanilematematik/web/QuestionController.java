package com.furkanilematematik.web;

import com.furkanilematematik.domain.Question;
import com.furkanilematematik.repository.TopicRepository;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.QuestionAnalysisService;
import com.furkanilematematik.service.QuestionService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** Soru detayı: öğrenci ve öğretmen aynı sayfayı görür. */
@Controller
@RequestMapping("/sorular/{id}")
public class QuestionController {

    private final QuestionService questionService;
    private final QuestionAnalysisService analysisService;
    private final TopicRepository topics;

    public QuestionController(QuestionService questionService, QuestionAnalysisService analysisService,
                              TopicRepository topics) {
        this.questionService = questionService;
        this.analysisService = analysisService;
        this.topics = topics;
    }

    @GetMapping
    public String detail(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        Question question = questionService.getForViewer(id, me.getId());
        boolean isTeacher = question.isOwnedByTeacher(me.getId());
        Integer grade = question.getStudent().getGradeLevel();
        model.addAttribute("q", question);
        model.addAttribute("isTeacher", isTeacher);
        model.addAttribute("topics", isTeacher && grade != null
                ? topics.findByGradeLevelOrderBySortOrderAscNameAsc(grade)
                : List.of());
        model.addAttribute("aiEnabled", analysisService.isEnabled());
        model.addAttribute("aiAllowed", question.getStudent().isAiAllowed());
        model.addAttribute("canDelete", questionService.canDelete(question, me.getId()));
        return "question/detail";
    }

    /** Soruyu fotoğraflarıyla birlikte kalıcı olarak siler (öğretmen, yönetici ya da cevap gelmeden öğrenci). */
    @PostMapping("/sil")
    public String delete(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        boolean byStudent = questionService.delete(id, me.getId());
        redirect.addFlashAttribute("basari", "Soru silindi.");
        return byStudent ? "redirect:/ogrenci" : "redirect:/ogretmen";
    }

    /** Öğretmen: tekrar testinde kullanılan cevap anahtarını düzeltir. */
    @PostMapping("/cevap-anahtari")
    public String answerKey(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me,
                            @RequestParam(name = "choiceCount", required = false) Integer choiceCount,
                            @RequestParam(name = "answerChoice", required = false) String answerChoice,
                            @RequestParam(name = "answerText", required = false) String answerText,
                            RedirectAttributes redirect) {
        questionService.updateAnswerKey(id, me.getId(), choiceCount, answerChoice, answerText);
        redirect.addFlashAttribute("basari", "Cevap anahtarı kaydedildi.");
        return "redirect:/sorular/" + id + "#cevap-anahtari";
    }

    /** Öğretmen: yapay zekaya soruyu (yeniden) incelet ve benzer soru üret. */
    @PostMapping("/yapay-zeka")
    public String analyze(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me) {
        analysisService.markPending(id, me.getId());
        analysisService.analyzeInBackground(id);
        return "redirect:/sorular/" + id + "#yapay-zeka";
    }

    @PostMapping("/cevap")
    public String reply(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me,
                        @RequestParam(name = "body", required = false) String body,
                        @RequestParam(name = "image", required = false) MultipartFile image) {
        questionService.reply(id, me.getId(), body, image);
        return "redirect:/sorular/" + id + "#son";
    }

    @PostMapping("/cozuldu")
    public String markSolved(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me,
                             RedirectAttributes redirect) {
        questionService.markSolved(id, me.getId());
        redirect.addFlashAttribute("basari", "Soru çözüldü olarak işaretlendi.");
        return "redirect:/sorular/" + id;
    }

    @PostMapping("/tekrar-ac")
    public String reopen(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me) {
        questionService.reopen(id, me.getId());
        return "redirect:/sorular/" + id;
    }

    @PostMapping("/konu")
    public String changeTopic(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me,
                              @RequestParam(name = "topicId", required = false) Long topicId) {
        questionService.changeTopic(id, me.getId(), topicId);
        return "redirect:/sorular/" + id;
    }
}
