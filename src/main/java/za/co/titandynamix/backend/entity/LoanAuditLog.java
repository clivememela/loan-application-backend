package za.co.titandynamix.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import za.co.titandynamix.backend.enums.ApplicationStatus;

import java.time.LocalDateTime;

@Entity
@Table(name = "loan_audit_log")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class LoanAuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_application_id", nullable = false)
    private LoanApplication loanApplication;

    @Column(nullable = false)
    private String actorName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role actorRole;

    @Column(nullable = false)
    private String actionSummary;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationStatus resultingStatus;

    // Tracks handoff of responsibility: CUSTOMER, BANKER, or COMPLETED
    @Column(nullable = false)
    private String nextResponsibleRole;

    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}

