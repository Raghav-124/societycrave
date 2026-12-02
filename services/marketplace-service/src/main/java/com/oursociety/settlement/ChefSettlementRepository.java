package com.oursociety.settlement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
public interface ChefSettlementRepository extends JpaRepository<ChefSettlement, UUID> {
    boolean existsByOrderId(UUID orderId);
    @EntityGraph(attributePaths = "order")
    List<ChefSettlement> findAllByChefUserIdOrderByRecordedAtDesc(UUID chefUserId);

    @EntityGraph(attributePaths = {"order", "order.chef"})
    @Query("select settlement from ChefSettlement settlement where :pattern is null or lower(settlement.externalReference) like :pattern or lower(settlement.note) like :pattern")
    Page<ChefSettlement> findAllWithOrder(@Param("pattern") String pattern, Pageable pageable);
    @Query("select coalesce(sum(s.amountPaise), 0) from ChefSettlement s where s.chefUserId = :chef") long sumSettled(@Param("chef") UUID chefUserId);
}
