package com.oursociety.order;

import com.oursociety.chef.Chef;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FoodOrderRepository extends JpaRepository<FoodOrder, UUID> {
    @EntityGraph(attributePaths = {"chef", "listing", "payment"})
    List<FoodOrder> findAllByResidentUserIdOrderByCreatedAtDesc(UUID residentUserId);

    @EntityGraph(attributePaths = {"chef", "listing", "payment"})
    List<FoodOrder> findAllByChefOrderByCreatedAtDesc(Chef chef);

    @EntityGraph(attributePaths = {"chef", "listing", "payment"})
    @Query("select foodOrder from FoodOrder foodOrder where foodOrder.id = :id")
    Optional<FoodOrder> findDetailedById(@Param("id") UUID id);

    boolean existsByListing_Id(UUID listingId);

    @EntityGraph(attributePaths = {"chef", "listing", "payment"})
    @Query("select foodOrder from FoodOrder foodOrder where (:pattern is null or lower(foodOrder.listingTitleSnapshot) like :pattern or lower(foodOrder.chefDisplayNameSnapshot) like :pattern) and (:status is null or foodOrder.status = :status) and (:paymentStatus is null or foodOrder.paymentStatus = :paymentStatus)")
    Page<FoodOrder> findAllForAdmin(@Param("pattern") String pattern,
        @Param("status") FoodOrder.Status status, @Param("paymentStatus") FoodOrder.PaymentStatus paymentStatus,
        Pageable pageable);

    @Query("""
        select foodOrder.id from FoodOrder foodOrder
        where foodOrder.paymentMethod = :paymentMethod
          and foodOrder.paymentStatus = :paymentStatus
          and foodOrder.status = :status
          and foodOrder.createdAt < :cutoff
        order by foodOrder.createdAt asc
        """)
    List<UUID> findExpiredRazorpayOrderIds(
        @Param("paymentMethod") FoodOrder.PaymentMethod paymentMethod,
        @Param("paymentStatus") FoodOrder.PaymentStatus paymentStatus,
        @Param("status") FoodOrder.Status status,
        @Param("cutoff") Instant cutoff,
        Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"chef", "listing", "payment"})
    @Query("select foodOrder from FoodOrder foodOrder where foodOrder.id = :id")
    Optional<FoodOrder> findByIdForUpdate(@Param("id") UUID id);
}
