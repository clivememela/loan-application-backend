package za.co.titandynamix.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import za.co.titandynamix.backend.config.SecurityConfig;
import za.co.titandynamix.backend.entity.LoanApplication;
import za.co.titandynamix.backend.entity.Notification;
import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.entity.User;
import za.co.titandynamix.backend.exception.GlobalExceptionHandler;
import za.co.titandynamix.backend.repository.NotificationRepository;
import za.co.titandynamix.backend.security.CustomUserDetailsService;
import za.co.titandynamix.backend.security.JwtService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationRepository notificationRepo;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void getUnread_returnsMappedNotificationDtos() throws Exception {
        User customer = User.builder().email("customer@test.com").role(Role.CUSTOMER).build();
        LoanApplication app = LoanApplication.builder().id(10L).applicationNumber("LN-1010").build();
        Notification notification = Notification.builder()
                .id(5L)
                .recipient(customer)
                .loanApplication(app)
                .message("Status updated")
                .isRead(false)
                .createdAt(LocalDateTime.of(2026, 1, 1, 10, 0))
                .build();
        when(notificationRepo.findByRecipientEmailAndIsReadFalseOrderByCreatedAtDesc("customer@test.com"))
                .thenReturn(List.of(notification));

        mockMvc.perform(get("/api/notifications/unread"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].loanApplicationId").value(10))
                .andExpect(jsonPath("$[0].applicationNumber").value("LN-1010"))
                .andExpect(jsonPath("$[0].message").value("Status updated"))
                .andExpect(jsonPath("$[0].isRead").value(false))
                .andExpect(jsonPath("$[0].createdAt").exists());
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void confirmAsRead_whenNotificationMissing_returns404() throws Exception {
        when(notificationRepo.findById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(patch("/api/notifications/99/confirm-read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void confirmAsRead_forAnotherRecipient_returns403() throws Exception {
        Notification notification = Notification.builder()
                .id(5L)
                .recipient(User.builder().email("other@test.com").role(Role.CUSTOMER).build())
                .build();
        when(notificationRepo.findById(5L)).thenReturn(Optional.of(notification));

        mockMvc.perform(patch("/api/notifications/5/confirm-read"))
                .andExpect(status().isForbidden());

        verify(notificationRepo, never()).save(any());
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void confirmAsRead_forCustomer_marksAsReadAndSaves() throws Exception {
        Notification notification = Notification.builder()
                .id(5L)
                .recipient(User.builder().email("customer@test.com").role(Role.CUSTOMER).build())
                .isRead(false)
                .build();
        when(notificationRepo.findById(5L)).thenReturn(Optional.of(notification));

        mockMvc.perform(patch("/api/notifications/5/confirm-read"))
                .andExpect(status().isNoContent());

        verify(notificationRepo).save(notification);
        org.junit.jupiter.api.Assertions.assertTrue(notification.isRead());
    }

    @Test
    @WithMockUser(username = "banker@test.com", roles = "BANKER")
    void confirmAsRead_forBanker_doesNotMarkAsRead() throws Exception {
        Notification notification = Notification.builder()
                .id(5L)
                .recipient(User.builder().email("banker@test.com").role(Role.BANKER).build())
                .isRead(false)
                .build();
        when(notificationRepo.findById(5L)).thenReturn(Optional.of(notification));

        mockMvc.perform(patch("/api/notifications/5/confirm-read"))
                .andExpect(status().isNoContent());

        verify(notificationRepo, never()).save(any());
        org.junit.jupiter.api.Assertions.assertFalse(notification.isRead());
    }
}
