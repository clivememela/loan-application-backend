package za.co.titandynamix.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import za.co.titandynamix.backend.config.SecurityConfig;
import za.co.titandynamix.backend.dto.loan.LoanRequestDTO;
import za.co.titandynamix.backend.dto.loan.LoanResponseDTO;
import za.co.titandynamix.backend.dto.loan.StatusUpdateDTO;
import za.co.titandynamix.backend.enums.ApplicationStatus;
import za.co.titandynamix.backend.exception.GlobalExceptionHandler;
import za.co.titandynamix.backend.security.CustomUserDetailsService;
import za.co.titandynamix.backend.security.JwtService;
import za.co.titandynamix.backend.service.LoanApplicationService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LoanApplicationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class LoanApplicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LoanApplicationService loanService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void submitLoan_withValidNestedExistingLoans_returns201Created() throws Exception {
        LoanResponseDTO mockResponse = new LoanResponseDTO(
                1L, "LN-1001", "Thabo Mokoena", "customer@test.com", "Banker One",
                "9001015000081", "0821234567", "PERMANENT", "Acme Corp",
                new BigDecimal("35000.00"), "HOME_LOAN", new BigDecimal("850000.00"),
                240, ApplicationStatus.SUBMITTED, null,
                "BANKER", "Submitted loan application → Passed to Banker for review",
                new BigDecimal("4500.00"), List.of(), List.of(), LocalDateTime.now()
        );

        when(loanService.submitApplication(eq("customer@test.com"), any(LoanRequestDTO.class)))
                .thenReturn(mockResponse);

        String validJson = """
            {
              "idNumber": "9001015000081",
              "phoneNumber": "0821234567",
              "employmentStatus": "PERMANENT",
              "employerName": "Acme Corp",
              "monthlyIncome": 35000.00,
              "loanType": "HOME_LOAN",
              "requestedAmount": 850000.00,
              "tenureMonths": 240,
              "existingLoans": [
                {
                  "lenderName": "FNB",
                  "loanType": "Vehicle Finance",
                  "outstandingBalance": 120000.00,
                  "monthlyInstallment": 4500.00
                }
              ]
            }
            """;

        mockMvc.perform(post("/api/loans")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationNumber").value("LN-1001"))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.currentResponsibleRole").value("BANKER"));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void submitLoan_withInvalidAmount_returns400ValidationProblemDetail() throws Exception {
        String invalidJson = """
            {
              "idNumber": "9001015000081",
              "phoneNumber": "0821234567",
              "employmentStatus": "PERMANENT",
              "employerName": "Acme Corp",
              "monthlyIncome": 500.00,
              "loanType": "PERSONAL_LOAN",
              "requestedAmount": 100.00,
              "tenureMonths": 2
            }
            """;

        mockMvc.perform(post("/api/loans")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.errors.requestedAmount").exists())
                .andExpect(jsonPath("$.errors.monthlyIncome").exists());
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void updateStatus_asCustomer_returns403Forbidden() throws Exception {
        String statusJson = """
            {
              "status": "APPROVED",
              "remarks": "Self-approving my own loan"
            }
            """;

        mockMvc.perform(patch("/api/loans/1/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(statusJson))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "banker@test.com", roles = "BANKER")
    void updateStatus_asBanker_returns200Ok() throws Exception {
        LoanResponseDTO approvedResponse = new LoanResponseDTO(
                1L, "LN-1001", "Thabo Mokoena", "customer@test.com", "Banker One",
                "9001015000081", "0821234567", "PERMANENT", "Acme Corp",
                new BigDecimal("35000.00"), "HOME_LOAN", new BigDecimal("850000.00"),
                240, ApplicationStatus.APPROVED, "Affordability verified",
                "COMPLETED", "Approved loan application → Workflow Completed",
                BigDecimal.ZERO, List.of(), List.of(), LocalDateTime.now()
        );

        when(loanService.updateWorkflowStatus(eq(1L), eq("banker@test.com"), any(StatusUpdateDTO.class)))
                .thenReturn(approvedResponse);

        String statusJson = """
            {
              "status": "APPROVED",
              "remarks": "Affordability verified"
            }
            """;

        mockMvc.perform(patch("/api/loans/1/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(statusJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.bankerRemarks").value("Affordability verified"))
                .andExpect(jsonPath("$.currentResponsibleRole").value("COMPLETED"));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void addRemark_asCustomer_returns200Ok() throws Exception {
        LoanResponseDTO response = new LoanResponseDTO(
                1L, "LN-1001", "Thabo Mokoena", "customer@test.com", "Banker One",
                "9001015000081", "0821234567", "PERMANENT", "Acme Corp",
                new BigDecimal("35000.00"), "HOME_LOAN", new BigDecimal("850000.00"),
                240, ApplicationStatus.SUBMITTED, null,
                "BANKER", "Added a remark", BigDecimal.ZERO, List.of(), List.of(), LocalDateTime.now()
        );

        when(loanService.addCustomerRemark(eq(1L), eq("customer@test.com"), any())).thenReturn(response);

        mockMvc.perform(post("/api/loans/1/remarks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                        {"remarks":"Please prioritize this application."}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastActionSummary").value("Added a remark"));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void addRemark_withBlankRemark_returns400() throws Exception {
        mockMvc.perform(post("/api/loans/1/remarks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                        {"remarks":"   "}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "banker@test.com", roles = "BANKER")
    void addRemark_asBanker_returns403Forbidden() throws Exception {
        mockMvc.perform(post("/api/loans/1/remarks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                        {"remarks":"Wrong role"}
                        """))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void myApplications_returnsCustomerApplications() throws Exception {
        when(loanService.getCustomerApplications("customer@test.com")).thenReturn(List.of());

        mockMvc.perform(get("/api/loans/my-applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @WithMockUser(username = "banker@test.com", roles = "BANKER")
    void assignedApplications_returnsBankerApplications() throws Exception {
        when(loanService.getBankerAssignedApplications("banker@test.com")).thenReturn(List.of());

        mockMvc.perform(get("/api/loans/assigned"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
