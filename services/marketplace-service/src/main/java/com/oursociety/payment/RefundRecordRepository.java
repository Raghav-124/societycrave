package com.oursociety.payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
public interface RefundRecordRepository extends JpaRepository<RefundRecord,UUID>{
 Optional<RefundRecord> findByIdempotencyKey(String key);
 Optional<RefundRecord> findByProviderRefundId(String id);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select r from RefundRecord r where r.providerRefundId=:id") Optional<RefundRecord> findByProviderRefundIdForUpdate(@Param("id") String id);
 List<RefundRecord> findAllByOrderIdOrderByCreatedAtAsc(UUID orderId);
 @Query("select r from RefundRecord r where (:status is null or r.status = :status) and (:pattern is null or lower(r.reason) like :pattern)")
 Page<RefundRecord> findAllForAdmin(@Param("status") RefundRecord.Status status, @Param("pattern") String pattern,
                                    Pageable pageable);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select r from RefundRecord r where r.idempotencyKey=:key") Optional<RefundRecord> findByKeyForUpdate(@Param("key") String key);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select r from RefundRecord r where r.id=:id") Optional<RefundRecord> findByIdForUpdate(@Param("id") UUID id);
 @Query("select coalesce(sum(r.amountPaise),0) from RefundRecord r where r.orderId=:order and r.status in :statuses") long sumReservedForOrder(@Param("order") UUID orderId,@Param("statuses") List<RefundRecord.Status> statuses);
}
