package com.furkanilematematik.web;

import com.furkanilematematik.domain.PracticeTest;
import com.furkanilematematik.domain.PracticeTestItem;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.ReviewService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Öğrencinin "Tekrar" bölümü ve testleri. */
@Controller
@RequestMapping("/ogrenci")
public class ReviewController {

    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/tekrar")
    public String overview(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("overview", reviews.overview(me.getId()));
        model.addAttribute("advice", reviews.advice(me.getId()).orElse(null));
        model.addAttribute("aiEnabled", reviews.isAiEnabled());
        return "student/review";
    }

    @PostMapping("/tekrar/test")
    public String startReview(@AuthenticationPrincipal AppUserDetails me) {
        return redirectTo(reviews.startReviewTest(me.getId()));
    }

    @PostMapping("/tekrar/konu/{key}/test")
    public String startTopic(@AuthenticationPrincipal AppUserDetails me, @PathVariable("key") long topicKey) {
        return redirectTo(reviews.startTopicTest(me.getId(), topicKey));
    }

    @PostMapping("/sorular/{id}/test")
    public String startQuestion(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long questionId) {
        return redirectTo(reviews.startQuestionTest(me.getId(), questionId));
    }

    @PostMapping("/tekrar/oneri")
    public String advice(@AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        reviews.generateAdvice(me.getId());
        return "redirect:/ogrenci/tekrar#oneri";
    }

    // ---------- Test ----------

    @GetMapping("/testler/{id}")
    public String resume(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long testId) {
        PracticeTest test = reviews.getTest(testId, me.getId());
        if (!test.isInProgress()) {
            return "redirect:/ogrenci/testler/" + testId + "/sonuc";
        }
        PracticeTestItem next = test.firstUnanswered();
        return next == null
                ? "redirect:/ogrenci/testler/" + testId + "/bitir"
                : "redirect:/ogrenci/testler/" + testId + "/" + next.getPosition();
    }

    @GetMapping("/testler/{id}/{position}")
    public String question(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long testId,
                           @PathVariable("position") int position, Model model) {
        PracticeTest test = reviews.getTest(testId, me.getId());
        if (!test.isInProgress()) {
            return "redirect:/ogrenci/testler/" + testId + "/sonuc";
        }
        PracticeTestItem item = test.itemAt(position);
        if (item == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("test", test);
        model.addAttribute("item", item);
        model.addAttribute("q", item.getReviewItem());
        return "student/test-question";
    }

    @PostMapping("/testler/{id}/{position}")
    public String answer(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long testId,
                         @PathVariable("position") int position,
                         @RequestParam(name = "secim", required = false) String choice,
                         @RequestParam(name = "cevap", required = false) String text,
                         @RequestParam(name = "bos", required = false) String skip,
                         @RequestParam(name = "git", required = false) Integer goTo) {
        reviews.answer(testId, me.getId(), position, choice, text, skip != null);
        PracticeTest test = reviews.getTest(testId, me.getId());
        int next = goTo != null ? goTo : position + 1;
        return next >= 1 && next <= test.getTotalCount()
                ? "redirect:/ogrenci/testler/" + testId + "/" + next
                : "redirect:/ogrenci/testler/" + testId + "/bitir";
    }

    @GetMapping("/testler/{id}/bitir")
    public String finishPage(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long testId, Model model) {
        PracticeTest test = reviews.getTest(testId, me.getId());
        if (!test.isInProgress()) {
            return "redirect:/ogrenci/testler/" + testId + "/sonuc";
        }
        model.addAttribute("test", test);
        return "student/test-finish";
    }

    @PostMapping("/testler/{id}/bitir")
    public String finish(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long testId) {
        if (reviews.finish(testId, me.getId())) {
            reviews.gradeInBackground(testId);
        }
        return "redirect:/ogrenci/testler/" + testId + "/sonuc";
    }

    @GetMapping("/testler/{id}/sonuc")
    public String result(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long testId, Model model) {
        PracticeTest test = reviews.getTest(testId, me.getId());
        if (test.isInProgress()) {
            return "redirect:/ogrenci/testler/" + testId;
        }
        model.addAttribute("test", test);
        return "student/test-result";
    }

    @PostMapping("/testler/{id}/maddeler/{itemId}/isaretle")
    public String selfMark(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long testId,
                           @PathVariable("itemId") Long itemId, @RequestParam(name = "dogru") boolean correct) {
        reviews.selfMark(testId, me.getId(), itemId, correct);
        return "redirect:/ogrenci/testler/" + testId + "/sonuc#madde-" + itemId;
    }

    private static String redirectTo(PracticeTest test) {
        return "redirect:/ogrenci/testler/" + test.getId() + "/1";
    }
}
