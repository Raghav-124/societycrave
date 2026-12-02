package com.oursociety.devtest;

import com.oursociety.membership.MembershipRepository;
import com.oursociety.membership.SocietyMembership;
import com.oursociety.society.Society;
import com.oursociety.society.SocietyRepository;
import com.oursociety.user.User;
import com.oursociety.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LocalTestFixtureServiceTest {
    @Test
    void testIdentitiesUseDistinctReservedSubjectsAndNeverAdminRole() {
        assertThat(LocalTestFixtureService.TestIdentity.RESIDENT.subject())
            .isNotEqualTo(LocalTestFixtureService.TestIdentity.CHEF.subject());
        assertThat(LocalTestFixtureService.TestIdentity.RESIDENT.email())
            .isEqualTo("dev41-resident@invalid.local");
        assertThat(LocalTestFixtureService.TestIdentity.CHEF.email())
            .isEqualTo("dev41-chef@invalid.local");
        User resident = new User("dev41-test", "resident", "dev41-resident@invalid.local", "Test Resident");
        User chef = new User("dev41-test", "chef", "dev41-chef@invalid.local", "Test Chef");
        assertThat(resident.getRole()).isEqualTo(User.Role.RESIDENT);
        assertThat(chef.getRole()).isEqualTo(User.Role.RESIDENT);
    }

    @Test
    void firstInitializationCreatesOnlyReservedAccountsAndActiveMembershipsInOneFixtureSociety() {
        UserRepository users = mock(UserRepository.class);
        SocietyRepository societies = mock(SocietyRepository.class);
        MembershipRepository memberships = mock(MembershipRepository.class);
        when(societies.findBySourceAndExternalPlaceId("DEV41_TEST", "DEV41_TEST_SOCIETY"))
            .thenReturn(Optional.empty());
        when(societies.saveAndFlush(any(Society.class))).thenAnswer(invocation -> {
            Society society = invocation.getArgument(0);
            ReflectionTestUtils.setField(society, "id", UUID.randomUUID());
            return society;
        });
        when(users.findByProviderAndProviderSubject(eq("dev41-test"), anyString())).thenReturn(Optional.empty());
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
            return user;
        });
        when(memberships.findByUserIdAndSocietyId(any(), any())).thenReturn(Optional.empty());
        when(memberships.saveAndFlush(any(SocietyMembership.class))).thenAnswer(invocation -> invocation.getArgument(0));

        new LocalTestFixtureService(users, societies, memberships).initialize();

        ArgumentCaptor<User> userRows = ArgumentCaptor.forClass(User.class);
        verify(users, times(2)).saveAndFlush(userRows.capture());
        assertThat(userRows.getAllValues()).extracting(User::getProvider)
            .containsOnly("dev41-test");
        assertThat(userRows.getAllValues()).extracting(User::getDisplayName)
            .containsExactlyInAnyOrder("Test Resident", "Test Chef");
        assertThat(userRows.getAllValues()).extracting(User::getRole).containsOnly(User.Role.RESIDENT);

        ArgumentCaptor<SocietyMembership> membershipsCreated = ArgumentCaptor.forClass(SocietyMembership.class);
        verify(memberships, times(2)).saveAndFlush(membershipsCreated.capture());
        assertThat(membershipsCreated.getAllValues()).extracting(SocietyMembership::getStatus)
            .containsOnly(SocietyMembership.Status.ACTIVE);
        assertThat(membershipsCreated.getAllValues()).extracting(membership -> membership.getSociety().getSource())
            .containsOnly("DEV41_TEST");
        assertThat(membershipsCreated.getAllValues()).extracting(membership -> membership.getUser().getId())
            .doesNotHaveDuplicates().doesNotContainNull();
    }

    @Test
    void rerunningInitializationWithExistingFixtureRowsDoesNotCreateOrModifyUnrelatedRows() {
        UserRepository users = mock(UserRepository.class);
        SocietyRepository societies = mock(SocietyRepository.class);
        MembershipRepository memberships = mock(MembershipRepository.class);
        Society society = new Society("DEV-41 Local Test Society", "fixture", "DEV-41 Test Locality",
            "DEV-41 Test City", "000000", null, null, "DEV41_TEST", "DEV41_TEST_SOCIETY");
        ReflectionTestUtils.setField(society, "id", UUID.randomUUID());
        when(societies.findBySourceAndExternalPlaceId("DEV41_TEST", "DEV41_TEST_SOCIETY"))
            .thenReturn(Optional.of(society));

        for (LocalTestFixtureService.TestIdentity identity : LocalTestFixtureService.TestIdentity.values()) {
            User user = new User("dev41-test", identity.subject(), identity.email(), identity.displayName());
            ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
            when(users.findByProviderAndProviderSubject("dev41-test", identity.subject()))
                .thenReturn(Optional.of(user));
            SocietyMembership membership = mock(SocietyMembership.class);
            when(membership.getStatus()).thenReturn(SocietyMembership.Status.ACTIVE);
            when(memberships.findByUserIdAndSocietyId(user.getId(), society.getId()))
                .thenReturn(Optional.of(membership));
        }

        new LocalTestFixtureService(users, societies, memberships).initialize();

        verify(users, never()).saveAndFlush(any());
        verify(societies, never()).saveAndFlush(any());
        verify(memberships, never()).saveAndFlush(any());
        verify(societies).findBySourceAndExternalPlaceId("DEV41_TEST", "DEV41_TEST_SOCIETY");
        verify(users).findByProviderAndProviderSubject("dev41-test", "resident");
        verify(users).findByProviderAndProviderSubject("dev41-test", "chef");
    }
}
