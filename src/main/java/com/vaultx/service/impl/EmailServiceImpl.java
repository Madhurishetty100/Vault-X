package com.vaultx.service.impl;

import com.vaultx.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private final JavaMailSender mailSender;

    @Override
    public void sendOtpEmail(String email, String fullName, String otp, String purpose) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("VaultX " + purpose + " OTP");
        message.setText("Hello " + fullName + ",\n\nYour VaultX OTP is: " + otp + "\nUse it before it expires.\n\nIf this was not you, please reset your password.");
        mailSender.send(message);
    }
}
