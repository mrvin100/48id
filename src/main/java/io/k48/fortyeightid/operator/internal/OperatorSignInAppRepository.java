package io.k48.fortyeightid.operator.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface OperatorSignInAppRepository extends JpaRepository<OperatorSignInApp, UUID> {

    Optional<OperatorSignInApp> findByClientId(String clientId);

    List<OperatorSignInApp> findByOperatorAccountIdOrderByCreatedAtAsc(UUID operatorAccountId);

    long countByOperatorAccountId(UUID operatorAccountId);

    Optional<OperatorSignInApp> findByIdAndOperatorAccountId(UUID id, UUID operatorAccountId);
}
