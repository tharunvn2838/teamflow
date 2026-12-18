package com.teamflow.auth;

import com.teamflow.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimitServiceTest {

    @Test
    void blocksRequestsExceedingConfiguredWindowLimit() {
        AuthProperties props = new AuthProperties();
        props.getRateLimit().setLoginMaxRequests(2);
        props.getRateLimit().setWindowSeconds(60);

        RateLimitService rateLimitService = new RateLimitService(props);

        assertThatCode(() -> rateLimitService.checkLoginLimit("192.168.1.10")).doesNotThrowAnyException();
        assertThatCode(() -> rateLimitService.checkLoginLimit("192.168.1.10")).doesNotThrowAnyException();

        assertThatThrownBy(() -> rateLimitService.checkLoginLimit("192.168.1.10"))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        // Separate client IP remains unaffected
        assertThatCode(() -> rateLimitService.checkLoginLimit("192.168.1.11")).doesNotThrowAnyException();
    }
}
