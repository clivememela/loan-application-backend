package za.co.titandynamix.backend.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import za.co.titandynamix.backend.config.SecurityConfig;
import za.co.titandynamix.backend.entity.*;
import za.co.titandynamix.backend.enums.ApplicationStatus;
import za.co.titandynamix.backend.exception.GlobalExceptionHandler;
import za.co.titandynamix.backend.repository.*;
import za.co.titandynamix.backend.security.CustomUserDetailsService;
import za.co.titandynamix.backend.security.JwtService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LoanDocumentController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class LoanDocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoanDocumentController loanDocumentController;

    @MockitoBean
    private LoanApplicationRepository loanRepo;

    @MockitoBean
    private LoanDocumentRepository docRepo;

    @MockitoBean
    private NotificationRepository notificationRepo;

    @MockitoBean
    private UserRepository userRepo;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private LoanAuditLogRepository auditLogRepo;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void uploadAndResubmit_withValidPdf_transitionsToUnderReviewAndNotifiesBanker() throws Exception {
        User customer = User.builder().id(1L).fullName("Thabo Mokoena").email("customer@test.com").role(Role.CUSTOMER).build();
        User banker = User.builder().id(2L).fullName("Sarah Khumalo").email("banker@test.com").role(Role.BANKER).build();

        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .applicationNumber("LN-1010")
                                      .customer(customer)
                                      .assignedBanker(banker)
                                      .status(ApplicationStatus.DOCS_REQUIRED)
                                      .build();

        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(docRepo.save(any(LoanDocument.class))).thenAnswer(inv -> {
            LoanDocument saved = inv.getArgument(0);
            saved.setId(99L);
            saved.setUploadedAt(LocalDateTime.now());
            return saved;
        });

        MockMultipartFile pdfFile = new MockMultipartFile(
                "files",
                "payslip.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                "%PDF-1.4 sample content".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/loans/10/resubmit-documents").file(pdfFile))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(99))
                .andExpect(jsonPath("$[0].fileName").value("payslip.pdf"))
                .andExpect(jsonPath("$[0].verified").value(false));

        verify(loanRepo).save(argThat(updated -> updated.getStatus() == ApplicationStatus.UNDER_REVIEW));
        verify(notificationRepo).save(any(Notification.class));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void uploadAndResubmit_withCustomerRemarks_savesTrimmedRemarksInAuditTrail() throws Exception {
        User customer = User.builder().id(1L).fullName("Thabo Mokoena").email("customer@test.com").role(Role.CUSTOMER).build();
        LoanApplication app = LoanApplication.builder()
                                       .id(10L)
                                       .applicationNumber("LN-1010")
                                       .customer(customer)
                                       .status(ApplicationStatus.DOCS_REQUIRED)
                                       .build();

        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(docRepo.save(any(LoanDocument.class))).thenAnswer(inv -> {
            LoanDocument saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        MockMultipartFile pdfFile = new MockMultipartFile(
                "files",
                "payslip.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                "%PDF-1.4 sample content".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/loans/10/resubmit-documents")
                        .file(pdfFile)
                        .param("remarks", "  Please check my payslip.  "))
                .andExpect(status().isOk());

        verify(auditLogRepo).save(argThat(log -> "Please check my payslip.".equals(log.getRemarks())));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void uploadAndResubmit_withRemarksOverLimit_returns400AndSavesNothing() throws Exception {
        User customer = User.builder().id(1L).fullName("Thabo Mokoena").email("customer@test.com").role(Role.CUSTOMER).build();
        LoanApplication app = LoanApplication.builder()
                                       .id(10L)
                                       .applicationNumber("LN-1010")
                                       .customer(customer)
                                       .status(ApplicationStatus.DOCS_REQUIRED)
                                       .build();

        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));

        MockMultipartFile pdfFile = new MockMultipartFile(
                "files",
                "payslip.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                "%PDF-1.4 sample content".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/loans/10/resubmit-documents")
                        .file(pdfFile)
                        .param("remarks", "a".repeat(1001)))
                .andExpect(status().isBadRequest());

        verify(docRepo, never()).save(any());
        verify(auditLogRepo, never()).save(any());
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void uploadAndResubmit_withEditableDocxFile_returns400BadRequest() throws Exception {
        User customer = User.builder().id(1L).fullName("Thabo Mokoena").email("customer@test.com").role(Role.CUSTOMER).build();
        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .customer(customer)
                                      .status(ApplicationStatus.DOCS_REQUIRED)
                                      .build();

        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));

        MockMultipartFile editableWordDoc = new MockMultipartFile(
                "files",
                "bank_statement.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "editable content".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/loans/10/resubmit-documents").file(editableWordDoc))
                .andExpect(status().isBadRequest());

        verify(docRepo, never()).save(any());
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void uploadAndResubmit_withInvalidFileAfterValidFile_savesNothing() throws Exception {
        User customer = User.builder().id(1L).fullName("Thabo Mokoena").email("customer@test.com").role(Role.CUSTOMER).build();
        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .customer(customer)
                                      .status(ApplicationStatus.DOCS_REQUIRED)
                                      .build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));

        MockMultipartFile pdfFile = new MockMultipartFile(
                "files", "payslip.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF sample".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile invalidFile = new MockMultipartFile(
                "files", "editable.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "editable content".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/loans/10/resubmit-documents").file(pdfFile).file(invalidFile))
                .andExpect(status().isBadRequest());

        verify(docRepo, never()).save(any(LoanDocument.class));
        verify(loanRepo, never()).save(any(LoanApplication.class));
    }

    @Test
    @WithMockUser(username = "banker@test.com", roles = "BANKER")
    void listDocuments_asBanker_allowsUnassignedApplication() throws Exception {
        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .customer(User.builder().email("customer@test.com").role(Role.CUSTOMER).build())
                                      .build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(docRepo.findByLoanApplicationIdOrderByUploadedAtDesc(10L)).thenReturn(List.of());

        mockMvc.perform(get("/api/loans/10/documents"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "other.banker@test.com", roles = "BANKER")
    void listDocuments_asUnassignedBanker_returns403ForAnotherBankersApplication() throws Exception {
        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .customer(User.builder().email("customer@test.com").role(Role.CUSTOMER).build())
                                      .assignedBanker(User.builder().email("assigned.banker@test.com").role(Role.BANKER).build())
                                      .build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));

        mockMvc.perform(get("/api/loans/10/documents"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "other.banker@test.com", roles = "BANKER")
    void viewDocument_asUnassignedBanker_returns403ForAnotherBankersApplication() throws Exception {
        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .customer(User.builder().email("customer@test.com").role(Role.CUSTOMER).build())
                                      .assignedBanker(User.builder().email("assigned.banker@test.com").role(Role.BANKER).build())
                                      .build();
        LoanDocument document = LoanDocument.builder()
                                     .id(99L)
                                     .fileName("payslip.pdf")
                                     .contentType(MediaType.APPLICATION_PDF_VALUE)
                                     .fileData("%PDF sample".getBytes(StandardCharsets.UTF_8))
                                     .loanApplication(app)
                                     .build();
        when(docRepo.findById(99L)).thenReturn(Optional.of(document));

        mockMvc.perform(get("/api/loans/documents/99/download"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "other.banker@test.com", roles = "BANKER")
    void verifyDocument_asUnassignedBanker_returns403ForAnotherBankersApplication() throws Exception {
        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .customer(User.builder().email("customer@test.com").role(Role.CUSTOMER).build())
                                      .assignedBanker(User.builder().email("assigned.banker@test.com").role(Role.BANKER).build())
                                      .status(ApplicationStatus.UNDER_REVIEW)
                                      .build();
        LoanDocument document = LoanDocument.builder()
                                     .id(99L)
                                     .fileName("payslip.pdf")
                                     .contentType(MediaType.APPLICATION_PDF_VALUE)
                                     .loanApplication(app)
                                     .build();
        User otherBanker = User.builder()
                                   .id(3L)
                                   .fullName("Other Banker")
                                   .email("other.banker@test.com")
                                   .role(Role.BANKER)
                                   .build();
        when(docRepo.findById(99L)).thenReturn(Optional.of(document));
        when(userRepo.findByEmail("other.banker@test.com")).thenReturn(Optional.of(otherBanker));

        mockMvc.perform(patch("/api/loans/documents/99/verify").param("verified", "true"))
                .andExpect(status().isForbidden());

        verify(docRepo, never()).save(any(LoanDocument.class));
    }

    @Test
    void uploadAndResubmit_whenReadingFileFails_doesNotPersistPartialChanges() throws Exception {
        User customer = User.builder().id(1L).fullName("Thabo Mokoena").email("customer@test.com").role(Role.CUSTOMER).build();
        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .customer(customer)
                                      .status(ApplicationStatus.DOCS_REQUIRED)
                                      .build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        org.springframework.web.multipart.MultipartFile file = mock(org.springframework.web.multipart.MultipartFile.class);
        when(file.getContentType()).thenReturn(MediaType.APPLICATION_PDF_VALUE);
        when(file.getOriginalFilename()).thenReturn("payslip.pdf");
        when(file.getSize()).thenReturn(10L);
        when(file.isEmpty()).thenReturn(false);
        when(file.getBytes()).thenThrow(new IOException("Storage read failed"));
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "customer@test.com", "", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        try {
            assertThrows(IOException.class,
                    () -> loanDocumentController.uploadAndResubmit(10L, List.of(file), null, authentication));
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertEquals(ApplicationStatus.DOCS_REQUIRED, app.getStatus());
        verify(docRepo, never()).save(any(LoanDocument.class));
        verify(loanRepo, never()).save(any(LoanApplication.class));
        verify(auditLogRepo, never()).save(any());
    }


    @Test
    @WithMockUser(username = "banker@test.com", roles = "BANKER")
    void verifyDocument_asBanker_marksDocumentVerified() throws Exception {
        LoanDocument doc = LoanDocument.builder()
                                   .id(99L)
                                   .fileName("id_copy.pdf")
                                   .contentType(MediaType.APPLICATION_PDF_VALUE)
                                   .fileSize(2048L)
                                   .verified(false)
                                   .uploadedAt(LocalDateTime.now())
                                   .build();

        User banker = User.builder().id(2L).fullName("Sarah Khumalo").email("banker@test.com").role(Role.BANKER).build();
        LoanApplication app = LoanApplication.builder().id(10L).status(ApplicationStatus.UNDER_REVIEW).build();
        doc.setLoanApplication(app);
        when(userRepo.findByEmail("banker@test.com")).thenReturn(Optional.of(banker));

        when(docRepo.findById(99L)).thenReturn(Optional.of(doc));
        when(docRepo.save(any(LoanDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(patch("/api/loans/documents/99/verify").param("verified", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(99))
                .andExpect(jsonPath("$.verified").value(true));

        verify(auditLogRepo).save(any(LoanAuditLog.class));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void verifyDocument_asCustomer_returns403Forbidden() throws Exception {
        mockMvc.perform(patch("/api/loans/documents/99/verify").param("verified", "true"))
                .andExpect(status().isForbidden());
    }

    private LoanApplication docsRequiredApplication() {
        return LoanApplication.builder()
                .id(10L)
                .applicationNumber("LN-1010")
                .customer(User.builder().id(1L).fullName("Thabo Mokoena").email("customer@test.com").role(Role.CUSTOMER).build())
                .status(ApplicationStatus.DOCS_REQUIRED)
                .build();
    }

    private Authentication customerAuth() {
        return new UsernamePasswordAuthenticationToken(
                "customer@test.com", "", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
    }

    @Test
    void uploadAndResubmit_whenApplicationMissingOrOwnedByAnotherCustomerOrWrongStatus_throws() {
        Authentication auth = customerAuth();
        SecurityContextHolder.getContext().setAuthentication(auth);
        when(loanRepo.findById(10L)).thenReturn(Optional.of(docsRequiredApplication()));
        when(loanRepo.findById(11L)).thenReturn(Optional.empty());

        LoanApplication anotherCustomerApp = docsRequiredApplication();
        anotherCustomerApp.setCustomer(User.builder().email("other@test.com").role(Role.CUSTOMER).build());
        when(loanRepo.findById(12L)).thenReturn(Optional.of(anotherCustomerApp));

        LoanApplication submittedApp = docsRequiredApplication();
        submittedApp.setStatus(ApplicationStatus.SUBMITTED);
        when(loanRepo.findById(13L)).thenReturn(Optional.of(submittedApp));

        assertThrows(jakarta.persistence.EntityNotFoundException.class,
                () -> loanDocumentController.uploadAndResubmit(11L, List.of(), null, auth));
        assertThrows(AccessDeniedException.class,
                () -> loanDocumentController.uploadAndResubmit(12L, List.of(), null, auth));
        assertThrows(IllegalStateException.class,
                () -> loanDocumentController.uploadAndResubmit(13L, List.of(), null, auth));
    }

    @Test
    void uploadAndResubmit_withMissingOrEmptyFilesOrNullContentType_throwsBadRequest() {
        Authentication auth = customerAuth();
        SecurityContextHolder.getContext().setAuthentication(auth);
        when(loanRepo.findById(10L)).thenReturn(Optional.of(docsRequiredApplication()));

        assertThrows(IllegalArgumentException.class,
                () -> loanDocumentController.uploadAndResubmit(10L, null, null, auth));
        assertThrows(IllegalArgumentException.class,
                () -> loanDocumentController.uploadAndResubmit(10L, List.of(), null, auth));
        assertThrows(IllegalArgumentException.class,
                () -> loanDocumentController.uploadAndResubmit(10L, java.util.Arrays.asList((org.springframework.web.multipart.MultipartFile) null), null, auth));

        MockMultipartFile emptyFile = new MockMultipartFile("files", "empty.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[0]);
        assertThrows(IllegalArgumentException.class,
                () -> loanDocumentController.uploadAndResubmit(10L, List.of(emptyFile), null, auth));

        org.springframework.web.multipart.MultipartFile noContentType =
                mock(org.springframework.web.multipart.MultipartFile.class);
        when(noContentType.isEmpty()).thenReturn(false);
        when(noContentType.getContentType()).thenReturn(null);
        assertThrows(IllegalArgumentException.class,
                () -> loanDocumentController.uploadAndResubmit(10L, List.of(noContentType), null, auth));

        verify(docRepo, never()).save(any(LoanDocument.class));
    }

    @Test
    void uploadAndResubmit_withBlankFilenameOrNoBytes_handlesFallbackAndEmptyData() throws Exception {
        Authentication auth = customerAuth();
        SecurityContextHolder.getContext().setAuthentication(auth);
        LoanApplication app = docsRequiredApplication();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(docRepo.save(any(LoanDocument.class))).thenAnswer(inv -> {
            LoanDocument saved = inv.getArgument(0);
            saved.setId(101L);
            saved.setUploadedAt(LocalDateTime.now());
            return saved;
        });

        org.springframework.web.multipart.MultipartFile blankNameFile = mock(org.springframework.web.multipart.MultipartFile.class);
        when(blankNameFile.isEmpty()).thenReturn(false);
        when(blankNameFile.getContentType()).thenReturn("IMAGE/PNG");
        when(blankNameFile.getBytes()).thenReturn("png-bytes".getBytes(StandardCharsets.UTF_8));
        when(blankNameFile.getOriginalFilename()).thenReturn("  ");

        var response = loanDocumentController.uploadAndResubmit(10L, List.of(blankNameFile), null, auth);
        assertEquals(1, response.getBody().size());
        assertEquals("document", response.getBody().getFirst().fileName());
        assertEquals("image/png", response.getBody().getFirst().contentType());

        LoanApplication secondApp = docsRequiredApplication();
        secondApp.setId(11L);
        when(loanRepo.findById(11L)).thenReturn(Optional.of(secondApp));
        org.springframework.web.multipart.MultipartFile zeroBytesFile = mock(org.springframework.web.multipart.MultipartFile.class);
        when(zeroBytesFile.isEmpty()).thenReturn(false);
        when(zeroBytesFile.getContentType()).thenReturn(MediaType.APPLICATION_PDF_VALUE);
        when(zeroBytesFile.getBytes()).thenReturn(new byte[0]);
        assertThrows(IllegalArgumentException.class,
                () -> loanDocumentController.uploadAndResubmit(11L, List.of(zeroBytesFile), null, auth));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void listDocuments_asCustomer_returnsDocuments() throws Exception {
        LoanDocument doc = LoanDocument.builder()
                .id(99L)
                .fileName("payslip.pdf")
                .contentType(MediaType.APPLICATION_PDF_VALUE)
                .fileSize(12L)
                .verified(true)
                .uploadedAt(LocalDateTime.now())
                .loanApplication(docsRequiredApplication())
                .build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(docsRequiredApplication()));
        when(docRepo.findByLoanApplicationIdOrderByUploadedAtDesc(10L)).thenReturn(List.of(doc));

        mockMvc.perform(get("/api/loans/10/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fileName").value("payslip.pdf"))
                .andExpect(jsonPath("$[0].verified").value(true));
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void listDocuments_whenApplicationMissing_returns404() throws Exception {
        when(loanRepo.findById(404L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/loans/404/documents"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "customer@test.com", roles = "CUSTOMER")
    void viewDocument_success_returnsInlineFileAndMissingDocumentReturns404() throws Exception {
        LoanDocument doc = LoanDocument.builder()
                .id(99L)
                .fileName("payslip.pdf")
                .contentType(MediaType.APPLICATION_PDF_VALUE)
                .fileData("%PDF sample".getBytes(StandardCharsets.UTF_8))
                .loanApplication(docsRequiredApplication())
                .build();
        when(docRepo.findById(99L)).thenReturn(Optional.of(doc));
        when(docRepo.findById(404L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/loans/documents/99/download"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "inline; filename=\"payslip.pdf\""))
                .andExpect(content().bytes("%PDF sample".getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/api/loans/documents/404/download"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "banker@test.com", roles = "BANKER")
    void verifyDocument_withUnverifiedFlagAndMissingEntities_returnsExpectedStatuses() throws Exception {
        User banker = User.builder().id(2L).fullName("Sarah Khumalo").email("banker@test.com").role(Role.BANKER).build();
        LoanDocument doc = LoanDocument.builder()
                .id(99L)
                .fileName("payslip.pdf")
                .contentType(MediaType.APPLICATION_PDF_VALUE)
                .verified(true)
                .loanApplication(LoanApplication.builder().id(10L).status(ApplicationStatus.UNDER_REVIEW).build())
                .build();
        when(docRepo.findById(99L)).thenReturn(Optional.of(doc));
        when(docRepo.findById(404L)).thenReturn(Optional.empty());
        when(userRepo.findByEmail("banker@test.com")).thenReturn(Optional.of(banker));
        when(userRepo.findByEmail("missing@test.com")).thenReturn(Optional.empty());
        when(docRepo.save(any(LoanDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(patch("/api/loans/documents/99/verify").param("verified", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(false));
        verify(auditLogRepo).save(argThat(log ->
                log.getActionSummary().contains("Unverified supporting document 'payslip.pdf'")));

        mockMvc.perform(patch("/api/loans/documents/404/verify"))
                .andExpect(status().isNotFound());
    }

    @Test
    void verifyDocument_whenBankerMissing_throwsEntityNotFound() {
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "missing@test.com", "", List.of(new SimpleGrantedAuthority("ROLE_BANKER")));
        SecurityContextHolder.getContext().setAuthentication(auth);
        LoanDocument doc = LoanDocument.builder().id(99L).build();
        when(docRepo.findById(99L)).thenReturn(Optional.of(doc));
        when(userRepo.findByEmail("missing@test.com")).thenReturn(Optional.empty());

        assertThrows(jakarta.persistence.EntityNotFoundException.class,
                () -> loanDocumentController.verifyDocument(99L, true, auth));
    }
}
