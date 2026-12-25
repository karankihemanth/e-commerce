package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String mailUsername;

    public EmailService(
            JavaMailSender mailSender,
            @Value("${app.mail.from:}") String fromAddress,
            @Value("${spring.mail.username:}") String mailUsername
    ) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.mailUsername = mailUsername;
    }

    public void sendOtpEmail(String toEmail, String purposeLabel, String otp, int expiryMinutes) {
        String sender = (fromAddress != null && !fromAddress.isBlank()) ? fromAddress : mailUsername;
        if (sender == null || sender.isBlank()) {
            log.error("SMTP sender address is not configured; cannot deliver OTP email for purpose={}", purposeLabel);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email delivery is currently unavailable.");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(toEmail);
        message.setSubject("Bangle Store — Your Verification Code");
        message.setText(
                "Hello,\n\n"
                        + "Your verification code for " + purposeLabel + " is: " + otp + "\n\n"
                        + "This code expires in " + expiryMinutes + " minutes.\n"
                        + "If you did not request this code, please ignore this message.\n\n"
                        + "— Bangle Store"
        );

        try {
            mailSender.send(message);
            // Intentionally never log the OTP value or full email address.
            log.info("Dispatched OTP email for purpose={}", purposeLabel);
        } catch (org.springframework.mail.MailAuthenticationException ex) {
            log.error("SMTP authentication failed for purpose={}. Verify MAIL_USERNAME, MAIL_FROM, and a 16-character Gmail App Password.", purposeLabel);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Unable to send verification email right now. Please try again.");
        } catch (MailException ex) {
            log.error("SMTP delivery failed for purpose={}: {} ({})", purposeLabel, ex.getClass().getSimpleName(),
                    ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getClass().getSimpleName() : "unknown");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Unable to send verification email right now. Please try again.");
        }
    }
}
