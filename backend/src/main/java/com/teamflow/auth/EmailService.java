package com.teamflow.auth;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Transactional email delivery service supporting SMTP via JavaMailSender
 * with a clearly bounded local-development fallback when SMTP is unconfigured.
 */
@Slf4j
@Service
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final AuthProperties authProperties;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${app.mail.from:no-reply@teamflow.local}")
    private String fromAddress;

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider, AuthProperties authProperties) {
        this.mailSenderProvider = mailSenderProvider;
        this.authProperties = authProperties;
    }

    public void sendVerificationEmail(String toEmail, String fullName, String rawToken) {
        String verifyUrl = authProperties.getFrontendBaseUrl() + "/verify-email?token=" + rawToken;
        String subject = "Verify your TeamFlow email address";
        String body = "Hello " + fullName + ",\n\n"
                + "Welcome to TeamFlow! Please verify your email address by visiting:\n"
                + verifyUrl + "\n\n"
                + "This verification link expires in "
                + authProperties.getVerificationTokenExpirationHours() + " hours.";

        dispatch(toEmail, subject, body, verifyUrl, "email verification");
    }

    public void sendPasswordResetEmail(String toEmail, String fullName, String rawToken) {
        String resetUrl = authProperties.getFrontendBaseUrl() + "/reset-password?token=" + rawToken;
        String subject = "Reset your TeamFlow password";
        String body = "Hello " + fullName + ",\n\n"
                + "We received a request to reset your TeamFlow password. Use the link below:\n"
                + resetUrl + "\n\n"
                + "This link expires in "
                + authProperties.getResetTokenExpirationMinutes() + " minutes. "
                + "If you did not request this, you can safely ignore this message.";

        dispatch(toEmail, subject, body, resetUrl, "password reset");
    }

    public void sendWorkspaceInvitationEmail(
            String toEmail,
            String workspaceName,
            String inviterName,
            String roleName,
            String rawToken,
            long expirationDays) {
        String acceptUrl = authProperties.getFrontendBaseUrl() + "/invitations/accept?token=" + rawToken;
        String subject = "You're invited to join " + workspaceName + " on TeamFlow";
        String body = "Hello,\n\n"
                + inviterName + " has invited you to join the workspace \"" + workspaceName
                + "\" as " + roleName + ".\n\n"
                + "Accept or decline the invitation here:\n"
                + acceptUrl + "\n\n"
                + "This invitation expires in " + expirationDays + " days.";

        dispatch(toEmail, subject, body, acceptUrl, "workspace invitation");
    }

    public void sendNotificationEmail(
            String toEmail,
            String subject,
            String messageBody,
            String relativeActionUrl) {
        String fullUrl = (relativeActionUrl != null && !relativeActionUrl.isBlank())
                ? authProperties.getFrontendBaseUrl() + relativeActionUrl
                : authProperties.getFrontendBaseUrl();
        String body = messageBody + "\n\nOpen in TeamFlow:\n" + fullUrl;
        dispatch(toEmail, subject, body, fullUrl, "notification");
    }

    private void dispatch(String toEmail, String subject, String body, String actionUrl, String flowName) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender != null && mailHost != null && !mailHost.isBlank()) {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);
            log.info("Dispatched {} email via SMTP to={}", flowName, maskEmail(toEmail));
            return;
        }

        if (authProperties.isDevLogLinks()) {
            log.info("[DEV EMAIL FALLBACK] flow={} to={} link={}", flowName, maskEmail(toEmail), actionUrl);
        } else {
            log.warn("SMTP host is not configured; {} email to={} was skipped (set MAIL_HOST or APP_AUTH_DEV_LOG_LINKS=true in dev).",
                    flowName, maskEmail(toEmail));
        }
    }

    private String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) return "***";
        return email.charAt(0) + "***" + email.substring(at);
    }
}
