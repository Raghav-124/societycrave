package com.oursociety.chef;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChefRepository extends JpaRepository<Chef, UUID> {
    Optional<Chef> findByUserId(UUID userId);

    @Query("select c from Chef c where :pattern is null or lower(c.displayName) like :pattern or lower(c.cuisineSpecialties) like :pattern or lower(c.foodCategories) like :pattern")
    Page<Chef> searchForAdmin(@Param("pattern") String pattern, Pageable pageable);
}
