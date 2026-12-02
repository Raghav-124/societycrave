package com.oursociety.user;

import com.oursociety.auth.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.Optional;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ProfilePhotoServiceTest {
    @Test
    void photoPriorityHonoursInitialsPreferenceAndGoogleFallback() {
        User user = new User("google", "subject", "member@example.test", "Member");
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        OidcUser principal = mock(OidcUser.class);
        AuthService auth = mock(AuthService.class);
        ProfilePhotoRepository photos = mock(ProfilePhotoRepository.class);
        when(auth.requireAuthenticatedUser(principal)).thenReturn(user);
        when(photos.updatedAt(user.getId())).thenReturn(Optional.empty());
        ProfilePhotoService service = new ProfilePhotoService(auth, mock(UserRepository.class), photos, mock(ProfilePhotoImageProcessor.class));

        assertThat(service.view(principal, "https://accounts.google.test/photo").profilePhotoUrl())
            .isEqualTo("https://accounts.google.test/photo");
        user.setAvatarPreference(User.AvatarPreference.INITIALS);
        assertThat(service.view(principal, "https://accounts.google.test/photo").profilePhotoUrl()).isNull();
    }

    @Test
    void uploadReplacesStoredPhotoAndGoogleRestoreRemovesIt() throws Exception {
        User user = new User("google", "subject", "member@example.test", "Member");
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        OidcUser principal = mock(OidcUser.class);
        AuthService auth = mock(AuthService.class);
        UserRepository users = mock(UserRepository.class);
        ProfilePhotoRepository photos = mock(ProfilePhotoRepository.class);
        when(auth.requireAuthenticatedUser(principal)).thenReturn(user);
        when(principal.getClaimAsString("picture")).thenReturn("https://accounts.google.test/photo");
        when(photos.updatedAt(user.getId())).thenReturn(Optional.of(Instant.now()), Optional.empty());
        ProfilePhotoService service = new ProfilePhotoService(auth, users, photos, new ProfilePhotoImageProcessor());

        byte[] png = new ProfilePhotoImageProcessorTestImage().png();
        var uploaded = service.upload(principal, png, "image/png");
        assertThat(uploaded.customProfilePhotoUrl()).startsWith("/api/auth/profile-photo?v=");
        org.mockito.ArgumentCaptor<byte[]> storedPhoto = org.mockito.ArgumentCaptor.forClass(byte[].class);
        verify(photos).save(eq(user.getId()), storedPhoto.capture());
        assertThat(storedPhoto.getValue()).startsWith((byte) 0xff, (byte) 0xd8, (byte) 0xff);

        var restored = service.restoreGooglePhoto(principal);
        assertThat(restored.profilePhotoUrl()).isEqualTo("https://accounts.google.test/photo");
        assertThat(user.getAvatarPreference()).isEqualTo(User.AvatarPreference.AUTO);
        verify(photos).delete(user.getId());
    }

    @Test
    void removingThePhotoDeletesStoredBytesAndPersistsInitialsPreference() {
        User user = new User("google", "subject", "member@example.test", "Member");
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        OidcUser principal = mock(OidcUser.class);
        AuthService auth = mock(AuthService.class);
        ProfilePhotoRepository photos = mock(ProfilePhotoRepository.class);
        when(auth.requireAuthenticatedUser(principal)).thenReturn(user);
        when(principal.getClaimAsString("picture")).thenReturn("https://accounts.google.test/photo");
        when(photos.updatedAt(user.getId())).thenReturn(Optional.empty());
        ProfilePhotoService service = new ProfilePhotoService(auth, mock(UserRepository.class), photos, mock(ProfilePhotoImageProcessor.class));

        var result = service.removeCustomPhoto(principal);

        verify(photos).delete(user.getId());
        assertThat(result.profilePhotoUrl()).isNull();
        assertThat(user.getAvatarPreference()).isEqualTo(User.AvatarPreference.INITIALS);
    }

    @Test
    void photoMutationRejectsRequestsWithoutAnAuthenticatedOidcPrincipal() {
        AuthService auth = new AuthService(mock(UserRepository.class));
        ProfilePhotoRepository photos = mock(ProfilePhotoRepository.class);
        ProfilePhotoService service = new ProfilePhotoService(auth, mock(UserRepository.class), photos, mock(ProfilePhotoImageProcessor.class));

        assertThatThrownBy(() -> service.upload(null, new byte[]{1}, "image/jpeg"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
            .satisfies(exception -> assertThat(((org.springframework.web.server.ResponseStatusException) exception).getStatusCode().value()).isEqualTo(401));
        verifyNoInteractions(photos);
    }

    private static final class ProfilePhotoImageProcessorTestImage {
        byte[] png() throws Exception {
            java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(image, "png", output);
            return output.toByteArray();
        }
    }
}
