package com.oursociety.adminaccount;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdminAccountRepository extends JpaRepository<AdminAccount, UUID> {
    Optional<AdminAccount> findByUsername(String username);
    List<AdminAccount> findAllByOrderByCreatedAtDesc();
    long countByRoleAndActiveTrue(AdminAccount.AdminRole role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from AdminAccount account where account.role = :role and account.active = true")
    List<AdminAccount> lockActiveByRole(@Param("role") AdminAccount.AdminRole role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from AdminAccount account where account.username = :username")
    Optional<AdminAccount> findByUsernameForUpdate(@Param("username") String username);

    List<AdminAccount> findTop5ByUsernameContainingIgnoreCaseOrderByUsernameAsc(String username);
}
