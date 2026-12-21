package za.co.titandynamix.backend.dto.loan;

import za.co.titandynamix.backend.entity.LoanDocument;
import java.time.LocalDateTime;

public record LoanDocumentDTO(
        Long id,
        String fileName,
        String contentType,
        long fileSize,
        boolean verified,
        LocalDateTime uploadedAt
) {
    public static LoanDocumentDTO fromEntity(LoanDocument doc) {
        return new LoanDocumentDTO(
                doc.getId(),
                doc.getFileName(),
                doc.getContentType(),
                doc.getFileSize(),
                doc.isVerified(),
                doc.getUploadedAt()
        );
    }
}
