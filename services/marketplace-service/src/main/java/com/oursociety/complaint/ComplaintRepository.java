package com.oursociety.complaint;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
public interface ComplaintRepository extends JpaRepository<Complaint, UUID> {
    @EntityGraph(attributePaths = "order") List<Complaint> findAllByCreatedByUserIdOrderByCreatedAtDesc(UUID userId);
    @EntityGraph(attributePaths = "order")
    @Query("select c from Complaint c where (:pattern is null or lower(c.reference) like :pattern or lower(c.description) like :pattern) and (:status is null or c.status = :status)")
    Page<Complaint> findAllForAdmin(@Param("pattern") String pattern, @Param("status") Complaint.Status status,
                                   Pageable pageable);
    @EntityGraph(attributePaths = "order")
    @Query("select complaint from Complaint complaint where complaint.id = :id")
    Optional<Complaint> findDetailedById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "order")
    @Query("select complaint from Complaint complaint where complaint.id = :id")
    Optional<Complaint> findByIdForUpdate(@Param("id") UUID id);
}
