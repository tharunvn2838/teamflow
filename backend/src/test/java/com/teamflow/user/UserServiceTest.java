package com.teamflow.user;

import com.teamflow.auth.RefreshTokenService;
import com.teamflow.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private UserMapper userMapper;
    @Mock
    private RefreshTokenService refreshTokenService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, userMapper, passwordEncoder, refreshTokenService);
    }

    @Test
    void updateProfileTrimsFieldsAndSaves() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .email("alice@teamflow.dev")
                .passwordHash("hash")
                .fullName("Alice")
                .active(true)
                .build();
        user.setId(userId);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userMapper.toResponse(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            return UserResponse.builder().id(u.getId()).fullName(u.getFullName()).avatarUrl(u.getAvatarUrl()).build();
        });

        UpdateProfileRequest req = new UpdateProfileRequest();
        req.setFullName("  Alice Updated  ");
        req.setAvatarUrl("  https://cdn.teamflow.dev/a.png  ");

        UserResponse res = userService.updateProfile(userId, req);
        assertThat(res.getFullName()).isEqualTo("Alice Updated");
        assertThat(res.getAvatarUrl()).isEqualTo("https://cdn.teamflow.dev/a.png");
    }

    @Test
    void changePasswordRejectsWrongCurrentPasswordAndRevokesSessionsOnSuccess() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .email("alice@teamflow.dev")
                .passwordHash(passwordEncoder.encode("OldPass123"))
                .fullName("Alice")
                .active(true)
                .build();
        user.setId(userId);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        ChangePasswordRequest wrong = new ChangePasswordRequest();
        wrong.setCurrentPassword("WrongPass1");
        wrong.setNewPassword("NewPass123");

        assertThatThrownBy(() -> userService.changePassword(userId, wrong))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.BAD_REQUEST);

        ChangePasswordRequest valid = new ChangePasswordRequest();
        valid.setCurrentPassword("OldPass123");
        valid.setNewPassword("NewPass123");

        userService.changePassword(userId, valid);

        assertThat(passwordEncoder.matches("NewPass123", user.getPasswordHash())).isTrue();
        verify(refreshTokenService).revokeAllForUser(userId);
    }
}
