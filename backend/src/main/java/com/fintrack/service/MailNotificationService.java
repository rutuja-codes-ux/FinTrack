package com.fintrack.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Dispatches optional transactional and alert emails without logging sensitive credentials.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MailNotificationService {

    private final JavaMailSender mailSender;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:noreply@fintrack.local}")
    private String mailFrom;

    public void sendEmail(String to, String subject, String body) {
        if (!mailEnabled || to == null || to.isBlank()) {
            log.debug("Mail skipped (enabled={}, recipientPresent={}) for subject={}", mailEnabled, to != null, subject);
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mailFrom);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
        } catch (Exception ex) {
            log.warn("Failed to send email subject={}: {}", subject, ex.getMessage());
        }
    }
}
