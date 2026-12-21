package za.co.titandynamix.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "existing_loans")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExistingLoan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_application_id", nullable = false)
    @JsonIgnore
    private LoanApplication loanApplication;

    private String lenderName;
    private String loanType;
    private BigDecimal outstandingBalance;
    private BigDecimal monthlyInstallment;
}

