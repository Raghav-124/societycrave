package com.oursociety.membership;

import com.oursociety.auth.AuthService;
import com.oursociety.society.SocietyRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Owns resident-to-society membership state; Marketplace checks active status through Identity. */
@Service
public class MembershipService {
    private final MembershipRepository memberships;
    private final SocietyRepository societies;
    private final AuthService auth;

    public MembershipService(MembershipRepository memberships, SocietyRepository societies, AuthService auth) {
        this.memberships = memberships;
        this.societies = societies;
        this.auth = auth;
    }

    @Transactional
    public SocietyMembership join(OidcUser principal, UUID societyId, String unitNumber) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        var user = auth.requireAuthenticatedUser(principal);
        var society = societies.findById(societyId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Society not found"));
        if (memberships.existsByUserIdAndSocietyId(user.getId(), society.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Membership already exists");
        }
        try {
            // The database unique key closes the race between the existence check and two joins.
            // The accepted resident declaration is recorded by the entity when ACTIVE membership is created.
            return memberships.saveAndFlush(new SocietyMembership(user, society, unitNumber.trim()));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Membership already exists", exception);
        }
    }

    @Transactional(readOnly = true)
    public java.util.List<SocietyMembership> membershipsFor(OidcUser principal) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        var user = auth.requireAuthenticatedUser(principal);
        return memberships.findAllByUserId(user.getId());
    }

    @Transactional(readOnly = true)
    public ActiveMembership activeMembership(UUID userId, UUID societyId) {
        SocietyMembership membership = memberships.findByUserIdAndSocietyIdAndStatus(
                userId, societyId, SocietyMembership.Status.ACTIVE)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Active membership not found"));
        return new ActiveMembership(membership.getUser().getId(), membership.getSociety().getId(), membership.getUnitNumber());
    }

    @Transactional(readOnly = true)
    public List<SocietyMembership> activeMemberships(UUID userId) {
        return memberships.findAllByUserIdAndStatus(userId, SocietyMembership.Status.ACTIVE);
    }

    @Transactional(readOnly = true)
    public Page<SocietyMembership> pageForAdmin(String pattern, SocietyMembership.Status status, Pageable pageable) {
        return memberships.searchForAdmin(pattern, status, pageable);
    }

    @Transactional
    public SocietyMembership updateStatus(UUID membershipId, SocietyMembership.Status status) {
        SocietyMembership membership = memberships.findById(membershipId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Membership not found"));
        membership.setStatus(status);
        return membership;
    }

    public record ActiveMembership(UUID userId, UUID societyId, String unitNumber) {}
}
