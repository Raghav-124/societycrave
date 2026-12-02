package com.oursociety.membership;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.UUID;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
public interface MembershipRepository extends JpaRepository<SocietyMembership,UUID> {
    boolean existsByUserIdAndSocietyId(UUID userId, UUID societyId);
    @EntityGraph(attributePaths = {"society"})
    List<SocietyMembership> findAllByUserId(UUID userId);
    Optional<SocietyMembership> findByUserIdAndSocietyIdAndStatus(UUID userId, UUID societyId, SocietyMembership.Status status);
    Optional<SocietyMembership> findByUserIdAndSocietyId(UUID userId, UUID societyId);
    @EntityGraph(attributePaths = {"society"})
    List<SocietyMembership> findAllByUserIdAndStatus(UUID userId, SocietyMembership.Status status);

    @EntityGraph(attributePaths = {"user", "society"})
    @Query("select m from SocietyMembership m where (:pattern is null or lower(m.user.email) like :pattern or lower(coalesce(m.user.displayName, '')) like :pattern or lower(m.society.name) like :pattern or lower(m.society.locality) like :pattern or lower(m.society.city) like :pattern or lower(m.unitNumber) like :pattern) and (:status is null or m.status = :status)")
    Page<SocietyMembership> searchForAdmin(@Param("pattern") String pattern,
        @Param("status") SocietyMembership.Status status, Pageable pageable);
}
