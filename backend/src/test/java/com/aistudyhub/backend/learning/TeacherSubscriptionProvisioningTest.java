package com.aistudyhub.backend.learning;

import com.aistudyhub.backend.entity.SubscriptionPlan;
import com.aistudyhub.backend.entity.User;
import com.aistudyhub.backend.entity.UserSubscription;
import com.aistudyhub.backend.enums.SubscriptionStatus;
import com.aistudyhub.backend.enums.UserRole;
import com.aistudyhub.backend.repository.SubscriptionPlanRepository;
import com.aistudyhub.backend.repository.UserRepository;
import com.aistudyhub.backend.repository.UserSubscriptionRepository;
import com.aistudyhub.backend.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TeacherSubscriptionProvisioningTest {

    @Mock UserSubscriptionRepository userSubscriptionRepository;
    @Mock SubscriptionPlanRepository subscriptionPlanRepository;
    @Mock SmtpEmailService smtpEmailService;
    @Mock NotificationService notificationService;
    @Mock UserRepository userRepository;
    @Mock CurrentUserService currentUserService;

    private SubscriptionService subscriptionService;
    private User teacher;
    private SubscriptionPlan freePlan;

    @BeforeEach
    void setUp() {
        subscriptionService = new SubscriptionService(
                userSubscriptionRepository,
                subscriptionPlanRepository,
                smtpEmailService,
                notificationService,
                userRepository,
                currentUserService,
                new RolePolicyService()
        );
        teacher = User.builder()
                .id(17L)
                .email("teacher@test.com")
                .role(UserRole.TEACHER)
                .build();
        freePlan = SubscriptionPlan.builder()
                .id(1L)
                .code("FREE")
                .name("Free")
                .isActive(true)
                .build();
    }

    @Test
    void newTeacherReceivesFreeSubscription() {
        when(subscriptionPlanRepository.findByCode("FREE"))
                .thenReturn(Optional.of(freePlan));
        when(userSubscriptionRepository.findByUserId(17L))
                .thenReturn(Optional.empty());
        when(userSubscriptionRepository.save(any(UserSubscription.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UserSubscription subscription = subscriptionService.assignFreePlan(teacher);

        assertThat(subscription).isNotNull();
        assertThat(subscription.getUser()).isEqualTo(teacher);
        assertThat(subscription.getPlan()).isEqualTo(freePlan);
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void existingTeacherWithoutSubscriptionIsBackfilledOnQuotaCheck() {
        when(userSubscriptionRepository.findByUserId(17L))
                .thenReturn(Optional.empty());
        when(userRepository.findById(17L)).thenReturn(Optional.of(teacher));
        when(subscriptionPlanRepository.findByCode("FREE"))
                .thenReturn(Optional.of(freePlan));
        when(userSubscriptionRepository.save(any(UserSubscription.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UserSubscription subscription =
                subscriptionService.getCurrentSubscription(17L);

        assertThat(subscription.getUser().getId()).isEqualTo(17L);
        assertThat(subscription.getPlan().getCode()).isEqualTo("FREE");
    }
}
