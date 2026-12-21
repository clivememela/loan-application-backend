package za.co.titandynamix.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.entity.User;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    // Used during loan submission to auto-assign an available banker
    Optional<User> findFirstByRoleOrderByIdAsc(Role role);
}
