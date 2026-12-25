package com.subos.lottery.customer.service;

import java.security.SecureRandom;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.subos.lottery.common.exception.InvalidReferralException;
import com.subos.lottery.referral.entity.Referral;

@Component
public class ReferralCodeGenerator {

    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int CODE_LENGTH = 10;

    private final SecureRandom secureRandom = new SecureRandom();

    public String generateCode() {
        StringBuilder builder = new StringBuilder(CODE_LENGTH);
        for (int index = 0; index < CODE_LENGTH; index++) {
            builder.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)]);
        }
        return builder.toString();
    }

    public String normalize(String referralCode) {
        if (referralCode == null) {
            throw new InvalidReferralException("A valid referral code is required.");
        }
        String normalized = referralCode.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > 32) {
            throw new InvalidReferralException("A valid referral code is required.");
        }
        for (int index = 0; index < normalized.length(); index++) {
            char character = normalized.charAt(index);
            boolean allowed = (character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9');
            if (!allowed) {
                throw new InvalidReferralException("Referral codes may only contain letters and numbers.");
            }
        }
        return normalized;
    }
}
