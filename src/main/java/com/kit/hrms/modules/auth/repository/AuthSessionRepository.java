package com.kit.hrms.modules.auth.repository;

import com.kit.hrms.modules.auth.entity.AuthSession;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.refreshTokenHash = :hash or s.previousTokenHash = :hash")
    Optional<AuthSession> findByTokenHash(String hash);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update AuthSession s set s.revokedAt = :now, s.revokedReason = :reason, s.version = s.version + 1
            where s.userId = :userId and s.revokedAt is null and (:exceptId is null or s.id <> :exceptId)
            """)
    int revokeAll(UUID userId, UUID exceptId, String reason, Instant now);

    @Modifying
    @Query("delete from AuthSession s where s.expiresAt < :before")
    int deleteExpiredBefore(Instant before);
}
