package com.example.waya.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.waya.entity.Place;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.PlaceSource;
import com.example.waya.entity.enums.PlaceStatus;

import java.util.Optional;

public interface PlaceRepository extends JpaRepository<Place, Long> {

    Optional<Place> findBySourceAndSourceId(PlaceSource source, String sourceId);

    boolean existsBySourceAndSourceId(PlaceSource source, String sourceId);

    @Query("""
            select p from Place p
            where p.status = :status
              and (:category is null or p.category = :category)
              and (:q is null or lower(p.name) like lower(concat('%', cast(:q as string), '%')))
            order by p.name asc
            """)
    Page<Place> search(
            @Param("q") String q,
            @Param("category") Category category,
            @Param("status") PlaceStatus status,
            Pageable pageable);
}
