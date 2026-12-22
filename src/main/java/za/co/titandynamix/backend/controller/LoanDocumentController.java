package za.co.titandynamix.backend.controller;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import za.co.titandynamix.backend.dto.loan.CustomerRemarkDTO;
import za.co.titandynamix.backend.dto.loan.LoanDocumentDTO;
import za.co.titandynamix.backend.entity.*;
import za.co.titandynamix.backend.enums.ApplicationStatus;
import za.co.titandynamix.backend.repository.LoanApplicationRepository;
import za.co.titandynamix.backend.repository.LoanAuditLogRepository;
import za.co.titandynamix.backend.repository.LoanDocumentRepository;
import za.co.titandynamix.backend.repository.NotificationRepository;
import za.co.titandynamix.backend.repository.UserRepository;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/loans")
@RequiredArgsConstructor
public class LoanDocumentController {

    private final LoanApplicationRepository loanRepo;
    private final LoanDocumentRepository docRepo;
    private final NotificationRepository notificationRepo;
    private final LoanAuditLogRepository auditLogRepo;
    private final UserRepository userRepo;

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "application/pdf",
            "image/png",
            "image/jpeg",
            "image/tiff"
    );

    @PostMapping(value = "/{loanId}/resubmit-documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CUSTOMER')")
    @Transactional(rollbackFor = IOException.class)
    public ResponseEntity<List<LoanDocumentDTO>> uploadAndResubmit(
            @PathVariable Long loanId,
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "remarks", required = false) String remarks,
            Authentication auth) throws IOException {

        LoanApplication app = loanRepo.findById(loanId)
                                      .orElseThrow(() -> new EntityNotFoundException("Loan application not found"));

        if (!app.getCustomer().getEmail().equals(auth.getName())) {
            throw new AccessDeniedException("You can only upload documents to your own application");
        }

        if (app.getStatus() != ApplicationStatus.DOCS_REQUIRED) {
            throw new IllegalStateException("Documents can only be resubmitted when status is DOCS_REQUIRED");
        }

        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException("At least one document (PDF, PNG, JPEG, TIFF) is required");
        }

        String customerRemarks = remarks == null ? "" : remarks.trim();
        if (customerRemarks.length() > CustomerRemarkDTO.MAX_REMARKS_LENGTH) {
            throw new IllegalArgumentException("Remarks must be 1000 characters or fewer");
        }

        List<ValidatedUpload> validatedUploads = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                throw new IllegalArgumentException("Uploaded documents must not be empty");
            }

            String contentType = file.getContentType();
            if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(
                        "Unsupported file format '" + file.getOriginalFilename() + "'. Only PDF, PNG, JPEG, or TIFF allowed.");
            }

            byte[] fileData = file.getBytes();
            if (fileData.length == 0) {
                throw new IllegalArgumentException("Uploaded documents must not be empty");
            }
            String fileName = file.getOriginalFilename();
            validatedUploads.add(new ValidatedUpload(
                    fileName == null || fileName.isBlank() ? "document" : fileName,
                    contentType.toLowerCase(Locale.ROOT),
                    fileData));
        }

        List<LoanDocument> savedDocs = new ArrayList<>();
        for (ValidatedUpload file : validatedUploads) {
            LoanDocument doc = LoanDocument.builder()
                                       .loanApplication(app)
                                       .fileName(file.fileName())
                                       .contentType(file.contentType())
                                       .fileSize((long) file.fileData().length)
                                       .fileData(file.fileData())
                                       .verified(false)
                                       .build();
            savedDocs.add(docRepo.save(doc));
        }

        app.setStatus(ApplicationStatus.UNDER_REVIEW);
        loanRepo.save(app);

        String uploadedFileNames = savedDocs.stream()
                                           .map(LoanDocument::getFileName)
                                           .collect(Collectors.joining(", "));

        auditLogRepo.save(LoanAuditLog.builder()
                                  .loanApplication(app)
                                  .actorName(app.getCustomer().getFullName())
                                  .actorRole(Role.CUSTOMER)
                                  .actionSummary("Uploaded " + savedDocs.size() + " document(s) & resubmitted → Passed back to Banker")
                                  .remarks(customerRemarks.isEmpty()
                                                    ? "Files: " + uploadedFileNames
                                                    : customerRemarks)
                                  .resultingStatus(ApplicationStatus.UNDER_REVIEW)
                                  .nextResponsibleRole("BANKER")
                                  .build());

        if (app.getAssignedBanker() != null) {
            notificationRepo.save(Notification.builder()
                                          .recipient(app.getAssignedBanker())
                                          .loanApplication(app)
                                          .message("Customer " + app.getCustomer().getFullName() +
                                                           " uploaded " + savedDocs.size() + " document(s) and resubmitted " +
                                                           app.getApplicationNumber() + " for review.")
                                          .build());
        }

        return ResponseEntity.ok(savedDocs.stream().map(LoanDocumentDTO::fromEntity).toList());
    }

    @GetMapping("/{loanId}/documents")
    @Transactional(readOnly = true)
    public ResponseEntity<List<LoanDocumentDTO>> listDocuments(
            @PathVariable Long loanId, Authentication auth) {

        LoanApplication app = loanRepo.findById(loanId)
                                      .orElseThrow(() -> new EntityNotFoundException("Loan application not found"));

        if (!canAccessDocuments(app, auth)) {
            throw new AccessDeniedException("Access denied to application documents");
        }

        List<LoanDocumentDTO> docs = docRepo.findByLoanApplicationIdOrderByUploadedAtDesc(loanId)
                                             .stream()
                                             .map(LoanDocumentDTO::fromEntity)
                                             .toList();
        return ResponseEntity.ok(docs);
    }

    @GetMapping("/documents/{docId}/download")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> viewDocument(@PathVariable Long docId, Authentication auth) {
        LoanDocument doc = docRepo.findById(docId)
                                   .orElseThrow(() -> new EntityNotFoundException("Document not found"));

        LoanApplication app = doc.getLoanApplication();
        if (!canAccessDocuments(app, auth)) {
            throw new AccessDeniedException("Access denied to document");
        }

        return ResponseEntity.ok()
                       .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + doc.getFileName() + "\"")
                       .contentType(MediaType.parseMediaType(doc.getContentType()))
                       .body(doc.getFileData());
    }

    @PatchMapping("/documents/{docId}/verify")
    @PreAuthorize("hasRole('BANKER')")
    @Transactional
    public ResponseEntity<LoanDocumentDTO> verifyDocument(
            @PathVariable Long docId,
            @RequestParam(defaultValue = "true") boolean verified,
            Authentication auth) {

        LoanDocument doc = docRepo.findById(docId)
                                   .orElseThrow(() -> new EntityNotFoundException("Document not found"));

        User banker = userRepo.findByEmail(auth.getName())
                              .orElseThrow(() -> new EntityNotFoundException("Banker not found"));

        LoanApplication app = doc.getLoanApplication();
        if (!hasBankerAccess(app, auth)) {
            throw new AccessDeniedException("You are not assigned to this application");
        }

        doc.setVerified(verified);
        LoanDocument savedDoc = docRepo.save(doc);

        String actionText = verified
                                    ? "Verified supporting document '" + savedDoc.getFileName() + "' as correct → Retained by Banker"
                                    : "Unverified supporting document '" + savedDoc.getFileName() + "' → Retained by Banker";

        auditLogRepo.save(LoanAuditLog.builder()
                                  .loanApplication(app)
                                  .actorName(banker.getFullName())
                                  .actorRole(Role.BANKER)
                                  .actionSummary(actionText)
                                  .remarks("Document ID #" + savedDoc.getId())
                                  .resultingStatus(app.getStatus())
                                  .nextResponsibleRole("BANKER")
                                  .build());

        return ResponseEntity.ok(LoanDocumentDTO.fromEntity(savedDoc));
    }

    private boolean canAccessDocuments(LoanApplication app, Authentication auth) {
        return app.getCustomer().getEmail().equals(auth.getName()) || hasBankerAccess(app, auth);
    }

    private boolean hasBankerAccess(LoanApplication app, Authentication auth) {
        boolean isBanker = auth.getAuthorities().stream()
                                  .anyMatch(authority -> authority.getAuthority().equals("ROLE_BANKER"));
        return isBanker && (app.getAssignedBanker() == null
                                    || app.getAssignedBanker().getEmail().equals(auth.getName()));
    }

    private record ValidatedUpload(String fileName, String contentType, byte[] fileData) {
    }
}
