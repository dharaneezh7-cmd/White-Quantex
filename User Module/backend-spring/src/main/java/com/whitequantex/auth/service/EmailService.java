package com.whitequantex.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:whitequantex@gmail.com}")
    private String fromEmail;

    public void sendOtpEmail(String toEmail, String otp, String purpose) {
        if (toEmail == null || toEmail.isBlank()) return;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(toEmail.trim());
        message.setSubject("White Quantex — " + purpose + " OTP");
        message.setText(
                "Hello,\n\n" +
                "Your White Quantex " + purpose.toLowerCase() + " OTP is: " + otp + "\n\n" +
                "This code is valid for 1 minute. If you did not request this, please ignore this email.\n\n" +
                "— White Quantex Security"
        );
        mailSender.send(message);
        log.info("Sent {} OTP email from {} to {}", purpose, fromEmail, toEmail.trim());
    }
}
