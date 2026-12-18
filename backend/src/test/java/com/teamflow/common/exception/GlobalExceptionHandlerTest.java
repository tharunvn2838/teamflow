package com.teamflow.common.exception;

import com.teamflow.common.dto.ErrorResponse;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.http.HttpMethod;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsSecurityConflictAndUnexpectedExceptionsWithoutExposingInternals() {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/v1/tasks/123");
        MDC.put("correlationId", "corr-test-123");
        try {
            ResponseEntity<ErrorResponse> conflict = handler.handleOptimisticLock(
                    new ObjectOptimisticLockingFailureException("Task", "123"), request);
            assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(conflict.getBody().getError()).isEqualTo("CONFLICT_OPTIMISTIC_LOCK");
            assertThat(conflict.getBody().getCorrelationId()).isEqualTo("corr-test-123");

            ResponseEntity<ErrorResponse> integrity = handler.handleDataIntegrity(
                    new DataIntegrityViolationException("duplicate key value violates unique constraint"), request);
            assertThat(integrity.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(integrity.getBody().getMessage()).doesNotContain("duplicate key");

            ResponseEntity<ErrorResponse> denied = handler.handleAccessDenied(
                    new AccessDeniedException("internal role denial"), request);
            assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

            ResponseEntity<ErrorResponse> notFound = handler.handleNoResource(
                    new NoResourceFoundException(HttpMethod.GET, "/api/v1/nonexistent"), request);
            assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(notFound.getBody().getError()).isEqualTo("NOT_FOUND");

            ResponseEntity<ErrorResponse> internal = handler.handleUnexpected(
                    new RuntimeException("jdbc:postgresql://secret-db/internal error"), request);
            assertThat(internal.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(internal.getBody().getMessage()).doesNotContain("jdbc:postgresql");
        } finally {
            MDC.clear();
        }
    }
}
