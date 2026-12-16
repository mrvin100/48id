package io.k48.fortyeightid.operator.internal;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface OperatorMembershipRepository extends JpaRepository<OperatorMembership, UUID> {

    List<OperatorMembership> findAllByOperatorAccountId(UUID operatorAccountId);

    Page<OperatorMembership> findAllByOperatorAccountId(UUID operatorAccountId, Pageable pageable);

    List<OperatorMembership> findAllByUserId(UUID userId);

    Page<OperatorMembership> findAllByUserIdAndStatus(UUID userId, OperatorMemberStatus status, Pageable pageable);

    Optional<OperatorMembership> findByOperatorAccountIdAndUserId(UUID operatorAccountId, UUID userId);

    Optional<OperatorMembership> findByOperatorAccountIdAndUserIdAndStatus(
            UUID operatorAccountId, UUID userId, OperatorMemberStatus status);

    void deleteByOperatorAccountIdAndUserId(UUID operatorAccountId, UUID userId);
}
