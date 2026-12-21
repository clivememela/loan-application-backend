package za.co.titandynamix.backend.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import za.co.titandynamix.backend.entity.LoanApplication;
import za.co.titandynamix.backend.enums.ApplicationStatus;

import java.util.List;
import java.util.Optional;

@Repository
public interface LoanApplicationRepository extends JpaRepository<LoanApplication, Long> {

    @EntityGraph(attributePaths = {"customer", "assignedBanker", "existingLoans"})
    List<LoanApplication> findByAssignedBankerEmailOrderByCreatedAtDesc(String email);

    Optional<LoanApplication> findByApplicationNumber(String applicationNumber);

    long countByAssignedBankerEmailAndStatus(String email, ApplicationStatus status);

    @EntityGraph(attributePaths = {"customer", "assignedBanker", "existingLoans"})
    List<LoanApplication> findByCustomerEmailOrderByCreatedAtDesc(String email);

    @EntityGraph(attributePaths = {"customer", "assignedBanker", "existingLoans"})
    List<LoanApplication> findByAssignedBankerEmailOrAssignedBankerIsNullOrderByCreatedAtDesc(String email);

    @EntityGraph(attributePaths = {"customer", "assignedBanker", "existingLoans"})
    Optional<LoanApplication> findWithDetailsById(Long id);
}
