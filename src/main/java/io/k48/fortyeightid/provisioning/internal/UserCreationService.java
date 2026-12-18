package io.k48.fortyeightid.provisioning.internal;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.PasswordResetPort;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserProvisioningPort;
import io.k48.fortyeightid.identity.UserRoleService;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds one person from the admin form. The rules are the same as for a CSV row: a valid
 * email, a batch such as B3 and a matricule that matches it. The account starts in
 * PENDING_ACTIVATION and the person gets the usual welcome email with a temporary password,
 * unless the admin asked to hand the password over; it is then returned once.
 * An admin can create the account directly with the ADMIN role.
 */
@Service
@RequiredArgsConstructor
class UserCreationService {

    private final CsvImportService csvImportService;
    private final UserProvisioningPort userProvisioning;
    private final UserRoleService userRoleService;
    private final PasswordResetPort passwordReset;
    private final AuditService auditService;

    /** The new account, and its temporary password when the admin hands it over. */
    record Created(User user, String temporaryPassword) {}

    @Transactional
    Created create(CreateUserRequest request, UUID adminId) {
        var row = new CsvRow(1,
                trim(request.matricule()), trim(request.email()), trim(request.name()),
                trim(request.phone()), trim(request.batch()), trim(request.specialization()));
        var error = csvImportService.validateRow(row);
        if (error != null) {
            var code = error.error().split(":", 2)[0];
            throw new CsvImportService.CsvImportException(code, error.error());
        }

        var role = request.roleOrDefault();
        var tempPassword = csvImportService.generateTemporaryPassword();
        var user = userProvisioning.createUser(row.matricule(), row.email(), row.name(),
                row.phone(), row.batch(), row.specialization(), tempPassword);
        if ("ADMIN".equals(role)) {
            user = userRoleService.changeRole(user.getId(), "ADMIN");
        }

        auditService.log(adminId, "USER_CREATED", Map.of(
                "targetUser", user.getId().toString(),
                "matricule", user.getMatricule(),
                "role", role,
                "welcomeEmail", request.sendEmailOrDefault()));
        if (request.sendEmailOrDefault()) {
            passwordReset.sendWelcomeCredentials(user, tempPassword);
            return new Created(user, null);
        }
        return new Created(user, tempPassword);
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
