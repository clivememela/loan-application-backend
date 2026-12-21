package za.co.titandynamix.backend.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import za.co.titandynamix.backend.entity.Notification;
import za.co.titandynamix.backend.entity.Role;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @EntityGraph(attributePaths = {"loanApplication"})
    List<Notification> findByRecipientEmailAndIsReadFalseOrderByCreatedAtDesc(String email);

    // Used to clear the banker's active alert once they action the loan
    List<Notification> findByLoanApplicationIdAndRecipientRoleAndIsReadFalse(
            Long loanApplicationId, Role role);
}
