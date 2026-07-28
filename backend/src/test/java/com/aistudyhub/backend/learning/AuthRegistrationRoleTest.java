package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.dto.request.RegisterRequest;
import com.aistudyhub.backend.dto.response.EmailVerificationResponse;
import com.aistudyhub.backend.entity.User;
import com.aistudyhub.backend.enums.RegistrationAccountType;
import com.aistudyhub.backend.enums.UserRole;
import com.aistudyhub.backend.repository.RefreshTokenRepository;
import com.aistudyhub.backend.repository.UserRepository;
import com.aistudyhub.backend.security.JwtService;
import com.aistudyhub.backend.service.AuthService;
import com.aistudyhub.backend.service.EmailVerificationService;
import com.aistudyhub.backend.service.SubscriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthRegistrationRoleTest {

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock SubscriptionService subscriptionService;
    @Mock EmailVerificationService emailVerificationService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtService,
                subscriptionService,
                emailVerificationService
        );
        when(userRepository.existsByEmail(any())).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("encoded-password");
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(emailVerificationService.createAndSendInitialVerification(
                any(User.class),
                isNull(),
                isNull()
        )).thenReturn(EmailVerificationResponse.builder()
                .message("Verification sent")
                .email("person@example.com")
                .emailVerified(false)
                .nextAction("VERIFY_EMAIL")
                .build());
    }

    @Test
    void missingAccountTypeRemainsBackwardCompatibleAsUser() {
        authService.register(request(null));

        assertThat(capturedUser().getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void studentAccountTypeMapsToUser() {
        authService.register(request(RegistrationAccountType.STUDENT));

        assertThat(capturedUser().getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void teacherAccountTypeMapsToTeacher() {
        authService.register(request(RegistrationAccountType.TEACHER));

        assertThat(capturedUser().getRole()).isEqualTo(UserRole.TEACHER);
    }

    private RegisterRequest request(RegistrationAccountType accountType) {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("Person@Example.com");
        request.setPassword("password");
        request.setFullName("Person");
        request.setAccountType(accountType);
        return request;
    }

    private User capturedUser() {
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
