package com.oursociety.society;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ManualSocietyServiceTest {
    SocietyRepository societies;EntityManager entityManager;ManualSocietyService service;Query lock;
    @BeforeEach void setup(){
        societies=mock(SocietyRepository.class);entityManager=mock(EntityManager.class);lock=mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(lock);when(lock.setParameter(anyString(),any())).thenReturn(lock);
        service=new ManualSocietyService(societies,entityManager);
    }

    @Test void rejectsInvalidCoordinatesBeforeAcquiringDatabaseLocks(){
        var submission=new ManualSocietyService.Submission("submission-key-1234","Residence","Address","Locality","City","State","400001",91,77,true,false);
        assertThatThrownBy(()->service.register(submission,UUID.randomUUID()))
            .isInstanceOf(ResponseStatusException.class).extracting(error->((ResponseStatusException)error).getStatusCode())
            .isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(entityManager,societies);
    }

    @Test void storesManualPlacesAsUnverifiedAndUsesDatabaseLocksForIdempotencyAndDuplicates(){
        UUID user=UUID.randomUUID();
        when(societies.findByManualSubmissionKey("submission-key-1234")).thenReturn(Optional.empty());
        when(societies.countByCreatedByUserIdAndCreatedAtAfter(eq(user),any())).thenReturn(0L);
        when(societies.findByCityIgnoreCase(eq("Mumbai"),any())).thenReturn(List.of());
        when(societies.saveAndFlush(any(Society.class))).thenAnswer(invocation->invocation.getArgument(0));
        var submission=new ManualSocietyService.Submission("submission-key-1234","Harbor Homes","14 Market Road","Bandra","Mumbai","Maharashtra","400050",19.07,72.87,true,false);

        var result=service.register(submission,user);

        assertThat(result.society().getSource()).isEqualTo("MANUAL");
        assertThat(result.society().getVerificationStatus()).isEqualTo("MANUAL_SUBMITTED");
        assertThat(result.society().getCreatedByUserId()).isEqualTo(user);
        verify(entityManager,times(2)).createNativeQuery(contains("pg_advisory_xact_lock"));
        verify(societies).saveAndFlush(any(Society.class));
    }
}
