package com.oursociety.listing;

import com.oursociety.chef.Chef;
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

public interface ListingRepository extends JpaRepository<Listing, UUID> {
    @EntityGraph(attributePaths = "chef")
    List<Listing> findAllBySocietyIdAndStatus(UUID societyId, Listing.Status status);

    /** Keeps AI candidate selection bounded before applying additional preference filters. */
    @EntityGraph(attributePaths = "chef")
    List<Listing> findTop100BySocietyIdAndStatusOrderByCreatedAtDesc(UUID societyId, Listing.Status status);

    @EntityGraph(attributePaths = "chef")
    List<Listing> findAllByChef(Chef chef);

    @EntityGraph(attributePaths = "chef")
    @Query("select l from Listing l where (:pattern is null or lower(l.title) like :pattern or lower(l.description) like :pattern or lower(l.chef.displayName) like :pattern) and (:status is null or l.status = :status)")
    Page<Listing> searchForAdmin(@Param("pattern") String pattern, @Param("status") Listing.Status status,
                                 Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "chef")
    @Query("select listing from Listing listing where listing.id = :id")
    Optional<Listing> findByIdForUpdate(@Param("id") UUID id);
}
