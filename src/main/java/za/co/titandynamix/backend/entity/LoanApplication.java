package za.co.titandynamix.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import za.co.titandynamix.backend.enums.ApplicationStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "loan_applications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoanApplication {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    @Builder.Default
    private String applicationNumber = generateApplicationNumber();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_banker_id")
    private User assignedBanker;

    private String idNumber;
    private String phoneNumber;
    private String employmentStatus;
    private String employerName;
    private BigDecimal monthlyIncome;

    private String loanType;
    private BigDecimal requestedAmount;
    private Integer tenureMonths;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ApplicationStatus status = ApplicationStatus.SUBMITTED;
    // SUBMITTED, UNDER_REVIEW, DOCS_REQUIRED, APPROVED, REJECTED

    private String bankerRemarks;

    @OneToMany(mappedBy = "loanApplication", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ExistingLoan> existingLoans = new ArrayList<>();

    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
        if (this.applicationNumber == null || this.applicationNumber.isBlank()) {
            this.applicationNumber = generateApplicationNumber();
        }
    }

    private static String generateApplicationNumber() {
        return "LN-" + UUID.randomUUID();
    }

    public void addExistingLoan(ExistingLoan loan) {
        existingLoans.add(loan);
        loan.setLoanApplication(this);
    }
}

