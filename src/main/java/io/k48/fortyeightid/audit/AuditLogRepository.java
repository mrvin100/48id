package io.k48.fortyeightid.audit;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID>, JpaSpecificationExecutor<AuditLog> {

    /** Filtered search, newest first unless the pageable carries its own sort. */
    default Page<AuditLog> search(AuditLogFilter filter, Pageable pageable) {
        var sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                        Sort.by(Sort.Direction.DESC, "createdAt"));
        return findAll(filter.toSpecification(), sorted);
    }

    @Query("""
            SELECT a FROM AuditLog a
            WHERE a.userId = :userId
              AND a.action LIKE 'LOGIN%'
              AND (CAST(:from AS timestamp) IS NULL OR a.createdAt >= :from)
              AND (CAST(:to AS timestamp) IS NULL OR a.createdAt <= :to)
            ORDER BY a.createdAt DESC
            """)
    Page<AuditLog> findLoginHistory(
            @Param("userId") UUID userId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    @Query("""
            SELECT COUNT(DISTINCT a.userId) FROM AuditLog a
            WHERE a.action LIKE 'LOGIN%'
              AND a.createdAt >= :since
            """)
    long countActiveSessionsSince(@Param("since") Instant since);

    @Query("""
            SELECT a FROM AuditLog a
            WHERE a.action LIKE 'LOGIN%'
              AND a.createdAt >= :since
            ORDER BY a.createdAt DESC
            """)
    java.util.List<AuditLog> findLoginActivitySince(@Param("since") Instant since);

    @Query("""
            SELECT a FROM AuditLog a
            ORDER BY a.createdAt DESC
            """)
    java.util.List<AuditLog> findRecentActivity(Pageable pageable);

    // ── Traffic queries ───────────────────────────────────────────────────────

    @Query(value = """
            SELECT * FROM audit_log
            WHERE action = 'API_KEY_USED'
              AND details->>'keyId' = :keyId
            ORDER BY created_at DESC
            """, nativeQuery = true)
    java.util.List<AuditLog> findApiKeyUsageByKeyId(@Param("keyId") String keyId);

    @Query(value = """
            SELECT * FROM audit_log
            WHERE action = 'API_KEY_USED'
              AND details->>'keyId' = :keyId
            ORDER BY created_at DESC
            """, nativeQuery = true)
    Page<AuditLog> findApiKeyUsageByKeyIdPaged(@Param("keyId") String keyId, Pageable pageable);

    /**
     * One row: total API_KEY_USED calls for the key, calls after {@code since}, last call time.
     */
    @Query(value = """
            SELECT count(*), count(*) FILTER (WHERE created_at > :since), max(created_at)
            FROM audit_log
            WHERE action = 'API_KEY_USED'
              AND details->>'keyId' = :keyId
            """, nativeQuery = true)
    java.util.List<Object[]> summarizeApiKeyUsage(@Param("keyId") String keyId, @Param("since") Instant since);

    /**
     * One row per user who called with the key: user id, call count, first and last call,
     * most recently active first.
     */
    @Query(value = """
            SELECT user_id, count(*), min(created_at), max(created_at)
            FROM audit_log
            WHERE action = 'API_KEY_USED'
              AND details->>'keyId' = :keyId
              AND user_id IS NOT NULL
            GROUP BY user_id
            ORDER BY max(created_at) DESC, user_id
            """,
            countQuery = """
            SELECT count(DISTINCT user_id)
            FROM audit_log
            WHERE action = 'API_KEY_USED'
              AND details->>'keyId' = :keyId
              AND user_id IS NOT NULL
            """,
            nativeQuery = true)
    Page<Object[]> summarizeApiKeyConsumers(@Param("keyId") String keyId, Pageable pageable);

    /**
     * One row: total OPERATOR_ACTION entries for the users, entries after {@code since}, last entry time.
     */
    @Query("""
            SELECT count(a),
                   coalesce(sum(CASE WHEN a.createdAt > :since THEN 1 ELSE 0 END), 0),
                   max(a.createdAt)
            FROM AuditLog a
            WHERE a.action = 'OPERATOR_ACTION'
              AND a.userId IN :userIds
            """)
    java.util.List<Object[]> summarizeOperatorActions(
            @Param("userIds") java.util.Collection<UUID> userIds, @Param("since") Instant since);

    @Query("""
            SELECT a FROM AuditLog a
            WHERE a.action = 'OPERATOR_ACTION'
              AND a.userId IN :userIds
            ORDER BY a.createdAt DESC
            """)
    java.util.List<AuditLog> findOperatorActionsByUserIds(@Param("userIds") java.util.Collection<UUID> userIds);

    @Query("""
            SELECT a FROM AuditLog a
            WHERE a.action = 'OPERATOR_ACTION'
              AND a.userId IN :userIds
            ORDER BY a.createdAt DESC
            """)
    Page<AuditLog> findOperatorActionsByUserIdsPaged(
            @Param("userIds") java.util.Collection<UUID> userIds, Pageable pageable);

    // ── Traffic statistics (aggregated in SQL) ────────────────────────────────

    /**
     * API calls (API_KEY_USED) per time bucket in [from, to). {@code unit} is a Postgres
     * date_trunc unit: hour, day, week or month. Buckets are UTC. Each row: [bucket, count].
     */
    @Query(value = """
            SELECT date_trunc(:unit, created_at AT TIME ZONE 'UTC') AS bucket, COUNT(*) AS calls
            FROM audit_log
            WHERE action = 'API_KEY_USED'
              AND created_at >= :from AND created_at < :to
            GROUP BY bucket
            ORDER BY bucket
            """, nativeQuery = true)
    java.util.List<Object[]> countApiCallsPerBucket(
            @Param("unit") String unit, @Param("from") Instant from, @Param("to") Instant to);

    /**
     * Operator actions per operator in [from, to), busiest first.
     * Each row: [userId, matricule, count].
     */
    @Query(value = """
            SELECT user_id, MAX(details->>'matricule') AS matricule, COUNT(*) AS actions
            FROM audit_log
            WHERE action = 'OPERATOR_ACTION'
              AND user_id IS NOT NULL
              AND created_at >= :from AND created_at < :to
            GROUP BY user_id
            ORDER BY actions DESC
            """, nativeQuery = true)
    java.util.List<Object[]> countOperatorActionsPerUser(@Param("from") Instant from, @Param("to") Instant to);

    /**
     * API calls made with one key, per UTC hour, in [from, to). Each row: [hour, count].
     */
    @Query(value = """
            SELECT date_trunc('hour', created_at AT TIME ZONE 'UTC') AS hour, COUNT(*) AS calls
            FROM audit_log
            WHERE action = 'API_KEY_USED'
              AND details->>'keyId' = :keyId
              AND created_at >= :from AND created_at < :to
            GROUP BY hour
            """, nativeQuery = true)
    java.util.List<Object[]> countApiKeyCallsPerHour(
            @Param("keyId") String keyId, @Param("from") Instant from, @Param("to") Instant to);

    /** Deletes entries older than the given instant, for the audit retention job. */
    @Modifying
    @Query("DELETE FROM AuditLog a WHERE a.createdAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
