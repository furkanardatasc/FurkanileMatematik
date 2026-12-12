package com.furkanilematematik.web;

import com.furkanilematematik.domain.SharedFile;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.security.AppUserDetails;
import com.furkanilematematik.service.FileStorageService;
import com.furkanilematematik.service.SharedFileService;
import com.furkanilematematik.service.UserService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Dosyalar: öğretmen gönderir (/ogretmen/** sadece öğretmene açık), öğrenci görür ve indirir. */
@Controller
public class SharedFileController {

    private final SharedFileService sharedFiles;
    private final UserService userService;
    private final FileStorageService storage;

    public SharedFileController(SharedFileService sharedFiles, UserService userService, FileStorageService storage) {
        this.sharedFiles = sharedFiles;
        this.userService = userService;
        this.storage = storage;
    }

    @GetMapping("/dosyalar")
    public String index(@AuthenticationPrincipal AppUserDetails me,
                        @RequestParam(name = "ogrenci", required = false) Long preselected, Model model) {
        User user = userService.get(me.getId());
        if (user.isTeacher() && !user.isPending()) {
            model.addAttribute("students", userService.studentsOf(me.getId()));
            model.addAttribute("preselected", preselected);
            model.addAttribute("files", sharedFiles.sentBy(me.getId()));
        } else if (user.isStudent()) {
            model.addAttribute("files", sharedFiles.receivedBy(me.getId()));
        } else {
            model.addAttribute("files", List.of());
        }
        return "files/index";
    }

    @PostMapping("/ogretmen/dosyalar")
    public String send(@AuthenticationPrincipal AppUserDetails me,
                       @RequestParam(name = "students", required = false) List<Long> studentIds,
                       @RequestParam(name = "file", required = false) MultipartFile file,
                       @RequestParam(name = "note", required = false) String note, RedirectAttributes redirect) {
        SharedFile sent = sharedFiles.send(me.getId(), studentIds, file, note);
        redirect.addFlashAttribute("basari", "\"" + sent.getOriginalName() + "\" gönderildi: " + sent.getRecipientNames());
        return "redirect:/dosyalar";
    }

    @PostMapping("/ogretmen/dosyalar/{id}/sil")
    public String delete(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id,
                         RedirectAttributes redirect) {
        sharedFiles.delete(me.getId(), id);
        redirect.addFlashAttribute("basari", "Dosya silindi; öğrenciler artık göremez.");
        return "redirect:/dosyalar";
    }

    @GetMapping("/dosya/paylasim/{id}")
    public ResponseEntity<Resource> download(@AuthenticationPrincipal AppUserDetails me, @PathVariable("id") Long id) {
        SharedFile file = sharedFiles.getForViewer(id, me.getId());
        Path path = storage.resolve(file.getPath());
        if (!Files.isRegularFile(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok()
                .contentType(FileStorageService.mediaTypeOf(file.getPath()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.getOriginalName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(new FileSystemResource(path));
    }
}
