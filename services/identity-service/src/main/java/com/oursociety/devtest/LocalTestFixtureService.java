package com.oursociety.devtest;

import com.oursociety.auth.AuthService;
import com.oursociety.membership.MembershipRepository;
import com.oursociety.membership.SocietyMembership;
import com.oursociety.society.Society;
import com.oursociety.society.SocietyRepository;
import com.oursociety.user.User;
import com.oursociety.user.UserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** Owns only the reserved DEV-41 fixture namespace in the configured local Identity database. */
@Service
@Profile("local-test")
@ConditionalOnProperty(name = "app.dev-test-auth.enabled", havingValue = "true")
public class LocalTestFixtureService {
    private static final String FIXTURE_SOURCE = "DEV41_TEST";
    private static final String FIXTURE_SOCIETY_ID = "DEV41_TEST_SOCIETY";

    private final UserRepository users;
    private final SocietyRepository societies;
    private final MembershipRepository memberships;

    public LocalTestFixtureService(UserRepository users, SocietyRepository societies,
                                   MembershipRepository memberships) {
        this.users = users;
        this.societies = societies;
        this.memberships = memberships;
    }

    /** Repeated startup creates only missing fixture rows and never searches by real-user email. */
    @Transactional
    public void initialize() {
        Society society = societies.findBySourceAndExternalPlaceId(FIXTURE_SOURCE, FIXTURE_SOCIETY_ID)
            .orElseGet(() -> societies.saveAndFlush(new Society(
                "DEV-41 Local Test Society", "Isolated local testing fixture; not a real address",
                "DEV-41 Test Locality", "DEV-41 Test City", "000000", null, null,
                FIXTURE_SOURCE, FIXTURE_SOCIETY_ID, "DEV41_FIXTURE", null, null,
                "DEV-41", "TEST_FIXTURE")));

        for (TestIdentity identity : TestIdentity.values()) {
            User user = users.findByProviderAndProviderSubject(AuthService.LOCAL_TEST_PROVIDER, identity.subject())
                .orElseGet(() -> users.saveAndFlush(new User(AuthService.LOCAL_TEST_PROVIDER,
                    identity.subject(), identity.email(), identity.displayName())));

            // Test accounts always carry the resident application role, including the test chef account.
            if (user.getRole() != User.Role.RESIDENT) user.setRole(User.Role.RESIDENT);

            SocietyMembership membership = memberships.findByUserIdAndSocietyId(user.getId(), society.getId())
                .orElseGet(() -> memberships.saveAndFlush(new SocietyMembership(
                    user, society, identity.unitNumber())));
            if (membership.getStatus() != SocietyMembership.Status.ACTIVE) {
                membership.setStatus(SocietyMembership.Status.ACTIVE);
            }
        }
    }

    @Transactional(readOnly = true)
    public User user(TestIdentity identity) {
        return users.findByProviderAndProviderSubject(AuthService.LOCAL_TEST_PROVIDER, identity.subject())
            .orElseThrow(() -> new IllegalStateException("DEV-41 local identity fixtures are not initialized"));
    }

    public enum TestIdentity {
        RESIDENT("resident", "dev41-resident@invalid.local", "Test Resident", "DEV41-R-01"),
        CHEF("chef", "dev41-chef@invalid.local", "Test Chef", "DEV41-C-01");

        private final String subject;
        private final String email;
        private final String displayName;
        private final String unitNumber;

        TestIdentity(String subject, String email, String displayName, String unitNumber) {
            this.subject = subject;
            this.email = email;
            this.displayName = displayName;
            this.unitNumber = unitNumber;
        }

        public String subject() { return subject; }
        public String email() { return email; }
        public String displayName() { return displayName; }
        public String unitNumber() { return unitNumber; }

        public static TestIdentity fromRequest(String value) {
            if (value == null) throw new IllegalArgumentException("Test identity is required");
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        }
    }
}
