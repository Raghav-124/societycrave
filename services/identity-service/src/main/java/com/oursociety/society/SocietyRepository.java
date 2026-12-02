package com.oursociety.society;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SocietyRepository extends JpaRepository<Society, UUID> {
    @Query("select s from Society s where :pattern is null or lower(s.name) like :pattern or lower(s.locality) like :pattern or lower(s.city) like :pattern or lower(s.pinCode) like :pattern")
    Page<Society> searchForAdmin(@Param("pattern") String pattern, Pageable pageable);
    @Query("""
        select society from Society society
        where society.verificationStatus <> 'ADMIN_REJECTED'
          and (:name = '' or lower(society.name) like lower(concat('%', :name, '%')))
          and (:locality = '' or lower(society.locality) like lower(concat('%', :locality, '%')))
          and (:city = '' or lower(society.city) like lower(concat('%', :city, '%')))
          and (:pinCode = '' or society.pinCode = :pinCode)
        """)
    Page<Society> search(
        @Param("name") String name,
        @Param("locality") String locality,
        @Param("city") String city,
        @Param("pinCode") String pinCode,
        Pageable pageable
    );

    @Query("""
        select society from Society society
        where society.verificationStatus <> 'ADMIN_REJECTED'
          and (:pattern = '%%'
           or lower(society.name) like :pattern
           or lower(society.locality) like :pattern
           or lower(society.city) like :pattern
           or lower(society.pinCode) like :pattern)
        """)
    Page<Society> searchText(@Param("pattern") String pattern, Pageable pageable);

    @Query("""
        select society from Society society
        where society.verificationStatus <> 'ADMIN_REJECTED'
          and society.latitude between :south and :north
          and society.latitude is not null and society.longitude is not null
          and (:allLongitudes = true
               or (:crossesAntimeridian = false and society.longitude between :west and :east)
               or (:crossesAntimeridian = true and (society.longitude >= :west or society.longitude <= :east)))
          and 2 * 6371.0088 * asin(sqrt(
                power(sin(radians(society.latitude - :latitude) / 2), 2)
                + cos(radians(:latitude)) * cos(radians(society.latitude))
                * power(sin(radians(society.longitude - :longitude) / 2), 2)
              )) <= :radiusKm
        order by 2 * 6371.0088 * asin(sqrt(
            power(sin(radians(society.latitude - :latitude) / 2), 2)
            + cos(radians(:latitude)) * cos(radians(society.latitude))
            * power(sin(radians(society.longitude - :longitude) / 2), 2)
        )), society.id
        """)
    List<Society> findNearbyCandidates(
        @Param("latitude") double latitude,
        @Param("longitude") double longitude,
        @Param("radiusKm") double radiusKm,
        @Param("south") double south,
        @Param("north") double north,
        @Param("west") double west,
        @Param("east") double east,
        @Param("crossesAntimeridian") boolean crossesAntimeridian,
        @Param("allLongitudes") boolean allLongitudes,
        Pageable pageable
    );

    List<Society> findAllBySourceAndExternalPlaceIdIn(String source, List<String> externalPlaceIds);

    Optional<Society> findBySourceAndExternalPlaceId(String source, String externalPlaceId);

    Optional<Society> findByManualSubmissionKey(String manualSubmissionKey);

    List<Society> findByCityIgnoreCase(String city, Pageable pageable);

    long countByCreatedByUserIdAndCreatedAtAfter(java.util.UUID userId, java.time.Instant createdAfter);

    long deleteBySourceAndExternalPlaceId(String source, String externalPlaceId);
}
