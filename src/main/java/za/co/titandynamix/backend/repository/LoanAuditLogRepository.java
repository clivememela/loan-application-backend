package za.co.titandynamix.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import za.co.titandynamix.backend.entity.LoanAuditLog;
import java.util.List;

@Repository
public interface LoanAuditLogRepository extends JpaRepository<LoanAuditLog, Long> {
    List<LoanAuditLog> findByLoanApplicationIdOrderByCreatedAtDesc(Long loanApplicationId);
}
