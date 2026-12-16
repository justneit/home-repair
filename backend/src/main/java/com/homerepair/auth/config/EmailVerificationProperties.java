package com.homerepair.auth.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Email verification codes ({@code app.auth.email-verification.*}).
 *
 * @param codeTtl how long a code is valid
 * @param maxAttempts wrong guesses allowed per code before a new code is needed
 * @param resendInterval minimum time between two codes for the same email
 * @param maxCodesPerHour codes per email per hour
 * @param tokenTtl how long a verified email may be used to finish registration
 */
@ConfigurationProperties("app.auth.email-verification")
public record EmailVerificationProperties(
    Duration codeTtl,
    int maxAttempts,
    Duration resendInterval,
    int maxCodesPerHour,
    Duration tokenTtl) {}
