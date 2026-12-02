package com.oursociety.complaint;

import com.oursociety.order.FoodOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ComplaintServiceTest {
    private ComplaintRepository complaints;
    private ComplaintHistoryRepository history;
    private ComplaintService service;
    private UUID owner;
    private UUID otherUser;
    private UUID complaintId;
    private Complaint complaint;

    @BeforeEach
    void setUp() {
        complaints = mock(ComplaintRepository.class);
        history = mock(ComplaintHistoryRepository.class);
        service = new ComplaintService(complaints, history, mock(FoodOrderRepository.class));
        owner = UUID.randomUUID();
        otherUser = UUID.randomUUID();
        complaintId = UUID.randomUUID();
        complaint = new Complaint(owner, null, Complaint.Category.APP_ISSUE, "Checkout page failed");
        ReflectionTestUtils.setField(complaint, "id", complaintId);
        when(complaints.findDetailedById(complaintId)).thenReturn(Optional.of(complaint));
        when(complaints.findByIdForUpdate(complaintId)).thenReturn(Optional.of(complaint));
        when(history.findAllByComplaint_IdOrderByCreatedAtAsc(complaintId)).thenReturn(List.of());
        when(history.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void hidesAnotherResidentsComplaint() {
        assertThatThrownBy(() -> service.mineDetail(otherUser, complaintId))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void recordsAdminStatusTransitionAndResolutionNote() {
        var updated = service.update(UUID.randomUUID(), complaintId, Complaint.Status.IN_PROGRESS, "We are investigating");

        assertThat(updated.status()).isEqualTo("IN_PROGRESS");
        verify(history).save(argThat(item -> item.getFromStatus().equals("OPEN") && item.getToStatus().equals("IN_PROGRESS")));
    }

    @Test
    void requiresResolutionNotesAndRejectsInvalidTransitions() {
        assertThatThrownBy(() -> service.update(UUID.randomUUID(), complaintId, Complaint.Status.RESOLVED, " "))
            .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.update(UUID.randomUUID(), complaintId, Complaint.Status.CLOSED, "premature"))
            .isInstanceOf(ResponseStatusException.class);
        verify(history, never()).save(any());
    }

    @Test
    void complaintListsLoadHistoryInOneBatch() {
        Complaint second = new Complaint(owner, null, Complaint.Category.ORDER, "Pickup was delayed");
        UUID secondId = UUID.randomUUID();
        ReflectionTestUtils.setField(second, "id", secondId);
        when(complaints.findAllByCreatedByUserIdOrderByCreatedAtDesc(owner)).thenReturn(List.of(complaint, second));
        when(history.findAllByComplaint_IdInOrderByCreatedAtAsc(anyCollection())).thenReturn(List.of());

        var details = service.mineDetails(owner);

        assertThat(details).hasSize(2);
        verify(history).findAllByComplaint_IdInOrderByCreatedAtAsc(List.of(complaintId, secondId));
        verify(history, never()).findAllByComplaint_IdOrderByCreatedAtAsc(any());
    }
}
