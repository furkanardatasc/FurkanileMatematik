package com.furkanilematematik.web;

import com.furkanilematematik.domain.GeneratedQuestion;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.GeneratedQuestionService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Öğretmen: yapay zekanın ürettiği benzer soruları düzeltip onaylar ya da siler. */
@Controller
@RequestMapping("/ogretmen/benzer-sorular")
public class GeneratedQuestionController {

    private final GeneratedQuestionService service;

    public GeneratedQuestionController(GeneratedQuestionService service) {
        this.service = service;
    }

    @GetMapping
    public String pending(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("items", service.pendingForTeacher(me.getId()));
        return "teacher/generated";
    }

    @PostMapping("/{id}/onayla")
    public String approve(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                          @RequestParam(name = "body") String body, @RequestParam(name = "answer") String answer,
                          @RequestParam(name = "solution", required = false) String solution,
                          @RequestParam(name = "choiceCount", required = false) Integer choiceCount,
                          @RequestParam(name = "answerChoice", required = false) String answerChoice,
                          @RequestParam(name = "geri", required = false) String back, RedirectAttributes redirect) {
        GeneratedQuestion question = service.approve(id, me.getId(), body, answer, solution, choiceCount, answerChoice);
        redirect.addFlashAttribute("basari", "Soru onaylandı, öğrenci artık görebilir.");
        return redirectAfter(back, question);
    }

    @PostMapping("/{id}/sil")
    public String reject(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                         @RequestParam(name = "geri", required = false) String back) {
        GeneratedQuestion question = service.reject(id, me.getId());
        return redirectAfter(back, question);
    }

    /** Onay sayfasından gelindiyse oraya, soru sayfasından gelindiyse soruya dön. */
    private static String redirectAfter(String back, GeneratedQuestion question) {
        return "soru".equals(back)
                ? "redirect:/sorular/" + question.getSourceQuestion().getId() + "#yapay-zeka"
                : "redirect:/ogretmen/benzer-sorular";
    }
}
