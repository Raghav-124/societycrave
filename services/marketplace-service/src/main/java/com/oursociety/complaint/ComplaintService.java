package com.oursociety.complaint;

import com.oursociety.order.FoodOrderRepository;
import com.oursociety.interaction.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import java.util.stream.Collectors;

/** Enforces complaint ownership and lifecycle transitions while retaining a durable response history. */
@Service
public class ComplaintService {
    private final ComplaintRepository complaints;
    private final ComplaintHistoryRepository history;
    private final FoodOrderRepository orders;
    private final NotificationService notifications;

    @Autowired
    public ComplaintService(ComplaintRepository complaints, ComplaintHistoryRepository history,
                            FoodOrderRepository orders, NotificationService notifications) {
        this.complaints = complaints;
        this.history = history;
        this.orders = orders;
        this.notifications = notifications;
    }

    public ComplaintService(ComplaintRepository complaints, ComplaintHistoryRepository history,
                            FoodOrderRepository orders) {
        this(complaints, history, orders, null);
    }

    @Transactional
    public Complaint open(UUID userId, UUID orderId, Complaint.Category category, String description) {
        var order = orderId == null ? null : orders.findDetailedById(orderId).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order != null && !order.getResidentUserId().equals(userId)
            && !order.getChef().getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }

        Complaint complaint = complaints.saveAndFlush(
            new Complaint(userId, order, category, description.trim()));
        history.save(new ComplaintHistory(complaint, userId, null, Complaint.Status.OPEN.name(), "Complaint submitted"));
        return complaint;
    }

    @Transactional(readOnly = true)
    public ComplaintDetails mineDetail(UUID userId, UUID complaintId) {
        Complaint complaint = complaints.findDetailedById(complaintId).orElseThrow(ComplaintService::missing);
        if (!complaint.getCreatedByUserId().equals(userId)) throw missing();
        return details(complaint);
    }

    @Transactional(readOnly = true)
    public List<ComplaintDetails> mineDetails(UUID userId) {
        return withHistory(complaints.findAllByCreatedByUserIdOrderByCreatedAtDesc(userId));
    }

    @Transactional(readOnly = true)
    public Page<ComplaintDetails> pageForAdmin(String pattern, Complaint.Status status, Pageable pageable) {
        Page<Complaint> page = complaints.findAllForAdmin(pattern, status, pageable);
        List<ComplaintDetails> details = withHistory(page.getContent());
        return new PageImpl<>(details, pageable, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ComplaintDetails adminDetail(UUID complaintId) {
        return details(complaints.findDetailedById(complaintId).orElseThrow(ComplaintService::missing));
    }

    @Transactional
    public ComplaintDetails update(UUID adminId, UUID complaintId, Complaint.Status next, String note) {
        // Serialize admin transitions so state and the history row describe the same winning update.
        Complaint complaint = complaints.findByIdForUpdate(complaintId).orElseThrow(ComplaintService::missing);
        if (!allowed(complaint.getStatus(), next)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid complaint transition");
        }
        if ((next == Complaint.Status.RESOLVED || next == Complaint.Status.CLOSED)
            && (note == null || note.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Resolution note is required");
        }

        Complaint.Status previous = complaint.getStatus();
        complaint.update(next);
        String cleanNote = note == null ? "" : note.trim();
        history.save(new ComplaintHistory(complaint, adminId, previous.name(), next.name(), cleanNote));
        if (notifications != null) notifications.create(complaint.getCreatedByUserId(),
            "complaint:" + complaintId + ":" + next.name(), "COMPLAINT_STATUS", "Complaint update",
            "Your complaint " + complaint.getReference() + " is now " + next.name().toLowerCase().replace('_', ' ') + ".",
            "COMPLAINT", complaintId);
        return details(complaint);
    }

    private ComplaintDetails details(Complaint complaint) {
        List<HistoryResponse> changes = history.findAllByComplaint_IdOrderByCreatedAtAsc(complaint.getId()).stream()
            .map(ComplaintService::historyResponse)
            .toList();
        return ComplaintDetails.from(complaint, changes);
    }

    /** Loads history for a result set in one query instead of issuing one query per complaint. */
    private List<ComplaintDetails> withHistory(List<Complaint> rows) {
        if (rows.isEmpty()) return List.of();
        List<UUID> ids = rows.stream().map(Complaint::getId).toList();
        Map<UUID, List<HistoryResponse>> historyByComplaint = history
            .findAllByComplaint_IdInOrderByCreatedAtAsc(ids).stream()
            .collect(Collectors.groupingBy(ComplaintHistory::getComplaintId,
                Collectors.mapping(ComplaintService::historyResponse, Collectors.toList())));

        return rows.stream().map(complaint -> ComplaintDetails.from(complaint,
            historyByComplaint.getOrDefault(complaint.getId(), List.of()))).toList();
    }

    private static HistoryResponse historyResponse(ComplaintHistory item) {
        return new HistoryResponse(item.getActorUserId(), item.getFromStatus(), item.getToStatus(),
            item.getNote(), item.getCreatedAt());
    }

    private static boolean allowed(Complaint.Status current, Complaint.Status next) {
        if (next == null || next == current) return false;
        return switch (current) {
            case OPEN -> next == Complaint.Status.IN_PROGRESS;
            case IN_PROGRESS -> next == Complaint.Status.OPEN || next == Complaint.Status.RESOLVED;
            case RESOLVED -> next == Complaint.Status.IN_PROGRESS || next == Complaint.Status.CLOSED;
            case CLOSED -> false;
        };
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Complaint not found");
    }

    public record HistoryResponse(UUID actorUserId, String fromStatus, String toStatus, String note,
                                  Instant createdAt) {}

    public record ComplaintDetails(UUID id, String reference, UUID createdByUserId, UUID orderId, String category,
                                   String description, String status, Instant createdAt, Instant updatedAt,
                                   List<HistoryResponse> history) {
        static ComplaintDetails from(Complaint complaint, List<HistoryResponse> history) {
            UUID orderId = complaint.getOrder() == null ? null : complaint.getOrder().getId();
            return new ComplaintDetails(complaint.getId(), complaint.getReference(), complaint.getCreatedByUserId(),
                orderId, complaint.getCategory().name(), complaint.getDescription(), complaint.getStatus().name(),
                complaint.getCreatedAt(), complaint.getUpdatedAt(), history);
        }
    }
}
