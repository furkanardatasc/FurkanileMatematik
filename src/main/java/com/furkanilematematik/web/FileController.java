package com.furkanilematematik.web;

import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.FileStorageService;
import com.furkanilematematik.service.PaymentService;
import com.furkanilematematik.service.QuestionService;
import com.furkanilematematik.service.TeacherSubscriptionService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/** Fotoğraflar herkese açık klasörden değil, yetki kontrolüyle buradan verilir. */
@Controller
public class FileController {

    private final QuestionService questionService;
    private final FileStorageService storage;
    private final PaymentService payments;
    private final TeacherSubscriptionService subscriptions;

    public FileController(QuestionService questionService, FileStorageService storage, PaymentService payments,
                          TeacherSubscriptionService subscriptions) {
        this.questionService = questionService;
        this.storage = storage;
        this.payments = payments;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/dosya/soru/{id}")
    public ResponseEntity<Resource> questionImage(@PathVariable("id") Long id,
                                                  @AuthenticationPrincipal AppUserDetails me) {
        return serve(questionService.getForViewer(id, me.getId()).getImagePath());
    }

    @GetMapping("/dosya/cevap/{id}")
    public ResponseEntity<Resource> replyImage(@PathVariable("id") Long id,
                                               @AuthenticationPrincipal AppUserDetails me) {
        String path = questionService.getReplyForViewer(id, me.getId()).getImagePath();
        if (path == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return serve(path);
    }

    /** Ödeme dekontu: sadece ödemenin öğretmeni ve öğrencinin velileri. */
    @GetMapping("/dosya/dekont/{id}")
    public ResponseEntity<Resource> receipt(@PathVariable("id") Long id, @AuthenticationPrincipal AppUserDetails me) {
        return serve(payments.receiptFor(id, me.getId()));
    }

    /** Öğretmen üyelik ödemesinin dekontu: sadece yönetici ve ödemeyi bildiren öğretmen. */
    @GetMapping("/dosya/uyelik-dekont/{id}")
    public ResponseEntity<Resource> subscriptionReceipt(@PathVariable("id") Long id,
                                                        @AuthenticationPrincipal AppUserDetails me) {
        return serve(subscriptions.receiptFor(id, me.getId()));
    }

    private ResponseEntity<Resource> serve(String relativePath) {
        Path file = storage.resolve(relativePath);
        if (!Files.isRegularFile(file)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok()
                .contentType(FileStorageService.mediaTypeOf(relativePath))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(new FileSystemResource(file));
    }
}
