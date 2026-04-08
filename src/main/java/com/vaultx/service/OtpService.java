package com.vaultx.service;

import com.vaultx.entity.User;
import com.vaultx.enums.OtpPurpose;

public interface OtpService {

    void generateAndSendOtp(User user, OtpPurpose purpose);

    boolean validateOtp(User user, String otp, OtpPurpose purpose);
}
