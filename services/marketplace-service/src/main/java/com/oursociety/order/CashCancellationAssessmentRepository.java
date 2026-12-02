package com.oursociety.order;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CashCancellationAssessmentRepository extends JpaRepository<CashCancellationAssessment, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select assessment from CashCancellationAssessment assessment where assessment.order.id = :orderId")
    Optional<CashCancellationAssessment> findByOrderIdForUpdate(@Param("orderId") UUID orderId);
}
