package com.oursociety.complaint;

import com.oursociety.security.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {
    private final ComplaintService complaints; private final CurrentUserService currentUser;
    public ComplaintController(ComplaintService complaints, CurrentUserService currentUser) { this.complaints=complaints; this.currentUser=currentUser; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    ComplaintService.ComplaintDetails open(Authentication auth, @Valid @RequestBody OpenRequest request) {
        UUID userId = currentUser.requireUserId(auth);
        var complaint=complaints.open(userId, request.orderId(), request.category(), request.description());
        return complaints.mineDetail(userId, complaint.getId());
    }
    @GetMapping List<ComplaintService.ComplaintDetails> mine(Authentication auth) {
        UUID user=currentUser.requireUserId(auth);
        return complaints.mineDetails(user);
    }
    @GetMapping("/{id}") ComplaintService.ComplaintDetails detail(Authentication auth,@PathVariable UUID id) {
        return complaints.mineDetail(currentUser.requireUserId(auth),id);
    }
    public record OpenRequest(UUID orderId,@NotNull Complaint.Category category,@NotBlank @Size(max=4000) String description) {}
}
