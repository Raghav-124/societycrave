package com.oursociety.complaint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;
import java.util.Collection;
import java.util.UUID;
public interface ComplaintHistoryRepository extends JpaRepository<ComplaintHistory, UUID> {
    List<ComplaintHistory> findAllByComplaint_IdOrderByCreatedAtAsc(UUID complaintId);

    @EntityGraph(attributePaths = "complaint")
    List<ComplaintHistory> findAllByComplaint_IdInOrderByCreatedAtAsc(Collection<UUID> complaintIds);
}
