package com.smartpay.payment;

import com.smartpay.auth.AppUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            select t from Transfer t
            where (t.sender = :user or t.recipient = :user)
              and (:status is null or t.status = :status)
              and (:category is null or upper(t.category) = :category)
              and (:query is null
                   or lower(t.recipientEmail) like :query
                   or lower(t.description) like :query)
            order by t.createdAt desc
            """)
    Page<Transfer> search(@Param("user") AppUser user,
                          @Param("status") String status,
                          @Param("category") String category,
                          @Param("query") String query,
                          Pageable pageable);

    List<Transfer> findByStatusOrderByCreatedAtAsc(String status);

    long countByStatus(String status);
}
