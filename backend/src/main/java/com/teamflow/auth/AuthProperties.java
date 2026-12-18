package com.teamflow.auth;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Externalized authentication and security configuration properties.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.auth")
public class AuthProperties {

    private String jwtSecret;
    private long accessTokenExpirationMs = 900_000L; // 15 minutes
    private long refreshTokenExpirationDays = 7L;
    private long verificationTokenExpirationHours = 24L;
    private long resetTokenExpirationMinutes = 30L;
    private boolean cookieSecure = false;
    private String cookieSameSite = "Lax";
    private String frontendBaseUrl = "http://localhost:5173";
    private boolean devLogLinks = false;
    private RateLimit rateLimit = new RateLimit();

    @Getter
    @Setter
    public static class RateLimit {
        private int loginMaxRequests = 10;
        private int authMaxRequests = 5;
        private int windowSeconds = 60;
    }
}
