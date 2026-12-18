package com.teamflow.user;

import com.teamflow.auth.RefreshTokenService;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.UUID;

/**
 * User profile retrieval, profile updates, and authenticated password changes.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        User user = findActiveUser(userId);
        return userMapper.toResponse(user);
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = findActiveUser(userId);
        user.setFullName(request.getFullName().trim());
        String avatar = request.getAvatarUrl();
        user.setAvatarUrl((avatar == null || avatar.isBlank()) ? null : avatar.trim());
        if (request.getTimezone() != null && !request.getTimezone().isBlank()) {
            String tz = request.getTimezone().trim();
            try {
                ZoneId.of(tz);
                user.setTimezone(tz);
            } catch (DateTimeException ex) {
                throw new BusinessException("Invalid timezone identifier: " + tz, HttpStatus.BAD_REQUEST, "INVALID_TIMEZONE");
            }
        }
        User saved = userRepository.save(user);
        return userMapper.toResponse(saved);
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = findActiveUser(userId);
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BusinessException(
                    "Current password is incorrect",
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CURRENT_PASSWORD");
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BusinessException(
                    "New password must differ from current password",
                    HttpStatus.BAD_REQUEST,
                    "PASSWORD_UNCHANGED");
        }
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshTokenService.revokeAllForUser(userId);
    }

    private User findActiveUser(UUID userId) {
        return userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));
    }
}
