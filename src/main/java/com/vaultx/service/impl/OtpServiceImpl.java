package com.vaultx.service.impl;

import com.vaultx.entity.OtpVerification;
import com.vaultx.entity.User;
import com.vaultx.enums.OtpPurpose;
import com.vaultx.repository.OtpVerificationRepository;
import com.vaultx.service.EmailService;
import com.vaultx.service.OtpService;
import java.time.LocalDateTime;
import java.util.Random;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OtpServiceImpl implements OtpService {

    private final OtpVerificationRepository otpVerificationRepository;
    private final EmailService emailService;

    @Value("${vaultx.security.otp-expiry-minutes:5}")
    private long otpExpiryMinutes;

    @Override
    @Transactional
    public void generateAndSendOtp(User user, OtpPurpose purpose) {
        otpVerificationRepository.deleteExpiredOtps(LocalDateTime.now());
        otpVerificationRepository.invalidateActiveOtps(user, purpose);
        String code = String.format("%06d", new Random().nextInt(1_000_000));
        OtpVerification otp = new OtpVerification();
        otp.setUser(user);
        otp.setOtpCode(code);
        otp.setPurpose(purpose);
        otp.setExpiresAt(LocalDateTime.now().plusMinutes(otpExpiryMinutes));
        otpVerificationRepository.save(otp);
        emailService.sendOtpEmail(user.getEmail(), user.getFullName(), code, purpose.name());
    }

    @Override
    @Transactional
    public boolean validateOtp(User user, String otp, OtpPurpose purpose) {
        return otpVerificationRepository.findTopByUserAndPurposeAndUsedFalseOrderByCreatedAtDesc(user, purpose)
                .filter(entry -> entry.getExpiresAt().isAfter(LocalDateTime.now()))
                .filter(entry -> entry.getOtpCode().equals(otp))
                .map(entry -> {
                    entry.setUsed(true);
                    otpVerificationRepository.save(entry);
                    return true;
                })
                .orElse(false);
    }
}
