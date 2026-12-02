package com.oursociety.user;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByProviderAndProviderSubject(String provider, String providerSubject);

    @Query("select u from User u where (:pattern is null or lower(u.email) like :pattern or lower(coalesce(u.displayName, '')) like :pattern) and (:role is null or u.role = :role)")
    Page<User> searchForAdmin(@Param("pattern") String pattern, @Param("role") User.Role role, Pageable pageable);
}
