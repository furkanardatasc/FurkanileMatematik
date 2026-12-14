package com.furkanilematematik.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.UnsupportedEncodingException;

/**
 * Düz metin e-posta gönderir (Gmail SMTP). MAIL_USERNAME boşsa e-posta kapalıdır: hiçbir şey gönderilmez,
 * sadece günlüğe "gönderilmedi" yazılır; doğrulama ve şifre sıfırlama bu duruma göre davranır.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> sender;
    private final String from;
    private final String fromName;

    public MailService(ObjectProvider<JavaMailSender> sender,
                       @Value("${spring.mail.username:}") String from,
                       @Value("${app.mail.from-name:Furkan ile Matematik}") String fromName) {
        this.sender = sender;
        this.from = from == null ? "" : from.strip();
        this.fromName = fromName;
    }

    /** E-posta ayarlı mı (MAIL_USERNAME dolu ve gönderici hazır). */
    public boolean isEnabled() {
        return StringUtils.hasText(from) && sender.getIfAvailable() != null;
    }

    /**
     * Gönderir; başarısız olursa hatayı günlüğe yazar ve false döner (çağıranı düşürmez).
     * Yavaş olabilir (SMTP): istek içinden değil, arka planda çağır.
     */
    public boolean send(String to, String subject, String text) {
        if (!isEnabled()) {
            log.info("E-posta kapalı (MAIL_USERNAME boş): {} adresine gönderilmedi", to);
            return false;
        }
        try {
            JavaMailSender mail = sender.getObject();
            MimeMessage message = mail.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from, fromName);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, false);
            mail.send(message);
            log.info("E-posta gönderildi: {}", to);
            return true;
        } catch (MailException | MessagingException | UnsupportedEncodingException e) {
            log.warn("E-posta gönderilemedi: {} ({})", to, e.getMessage());
            return false;
        }
    }
}
