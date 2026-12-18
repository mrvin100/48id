package io.k48.fortyeightid.provisioning.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.PasswordResetPort;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserProvisioningPort;
import io.k48.fortyeightid.identity.UserStatus;
import io.k48.fortyeightid.shared.exception.DuplicateMatriculeException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class CsvImportServiceTest {

    @Mock private UserProvisioningPort userProvisioningService;
    @Mock private PasswordResetPort passwordResetService;
    @Mock private AuditService auditService;
    @InjectMocks private CsvImportService csvImportService;

    @Test
    void generateTemplate_returnsValidCsvWithHeaderAndExampleRow() {
        var template = csvImportService.generateTemplate();

        assertThat(template).contains("matricule,email,name,phone,batch,specialization");
        assertThat(template).contains("K48-B1-1");
        assertThat(template).contains("john.doe@example.com");
    }

    @Test
    void generateTemplate_hasCorrectCsvFormat() {
        var template = csvImportService.generateTemplate();
        var lines = template.split("\n");

        assertThat(lines).hasSize(2);
        assertThat(lines[0].trim()).isEqualTo("matricule,email,name,phone,batch,specialization");
        assertThat(lines[1].trim()).contains("K48-B1-1,john.doe@example.com,John Doe");
    }

    @Test
    void importUsers_successfullyImportsAllValidRows() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B1-1,user1@k48.io,User One,+123,B1,SE
                K48-B1-2,user2@k48.io,User Two,+456,B1,DA
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var adminId = UUID.randomUUID();

        when(userProvisioningService.createUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(User.builder()
                        .id(UUID.randomUUID())
                        .matricule("K48-B1-1")
                        .email("user1@k48.io")
                        .name("User One")
                        .status(UserStatus.PENDING_ACTIVATION)
                        .build());

        var result = csvImportService.importUsers(file, adminId);

        assertThat(result.imported()).isEqualTo(2);
        assertThat(result.failed()).isEqualTo(0);
        verify(userProvisioningService, times(2)).createUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        verify(passwordResetService, times(2)).sendWelcomeCredentials(org.mockito.ArgumentMatchers.any(User.class), anyString());
    }

    @Test
    void importUsers_withoutEmail_returnsEachTemporaryPasswordAndSendsNothing() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B1-1,user1@gmail.com,User One,+123,B1,SE
                K48-B1-2,user2@yahoo.fr,User Two,,B1,DA
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var passwords = org.mockito.ArgumentCaptor.forClass(String.class);
        when(userProvisioningService.createUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), passwords.capture()))
                .thenAnswer(call -> User.builder().id(UUID.randomUUID())
                        .matricule(call.getArgument(0)).email(call.getArgument(1)).name(call.getArgument(2))
                        .status(UserStatus.PENDING_ACTIVATION).build());

        var result = csvImportService.importUsers(file, UUID.randomUUID(), false);

        assertThat(result.imported()).isEqualTo(2);
        assertThat(result.credentials()).hasSize(2);
        assertThat(result.credentials().get(0).matricule()).isEqualTo("K48-B1-1");
        assertThat(result.credentials().get(1).email()).isEqualTo("user2@yahoo.fr");
        assertThat(result.credentials()).extracting(CsvImportResult.Credential::temporaryPassword)
                .containsExactlyElementsOf(passwords.getAllValues());
        org.mockito.Mockito.verifyNoInteractions(passwordResetService);
    }

    @Test
    void importUsers_withEmail_returnsNoPasswords() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B1-1,user1@gmail.com,User One,+123,B1,SE
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        when(userProvisioningService.createUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(User.builder().id(UUID.randomUUID()).matricule("K48-B1-1").email("user1@gmail.com")
                        .name("User One").status(UserStatus.PENDING_ACTIVATION).build());

        var result = csvImportService.importUsers(file, UUID.randomUUID(), true);

        assertThat(result.credentials()).isNull();
        verify(passwordResetService).sendWelcomeCredentials(org.mockito.ArgumentMatchers.any(User.class), anyString());
    }

    @Test
    void importUsers_skipsDuplicateMatricules() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B1-1,user1@k48.io,User One,+123,B1,SE
                K48-B1-2,user2@k48.io,User Two,+456,B1,DA
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var adminId = UUID.randomUUID();

        when(userProvisioningService.createUser(eq("K48-B1-1"), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new DuplicateMatriculeException("Matricule already exists"));
        when(userProvisioningService.createUser(eq("K48-B1-2"), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(User.builder().id(UUID.randomUUID()).matricule("K48-B1-2").email("user2@k48.io").name("User Two").status(UserStatus.PENDING_ACTIVATION).build());

        var result = csvImportService.importUsers(file, adminId);

        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors().get(0).error()).isEqualTo("MATRICULE_ALREADY_EXISTS");
    }

    @Test
    void importUsers_skipsRowsWithMissingRequiredFields() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B1-1,,User One,+123,B1,SE
                K48-B1-2,user2@k48.io,User Two,+456,B1,DA
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var adminId = UUID.randomUUID();

        when(userProvisioningService.createUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(User.builder().id(UUID.randomUUID()).matricule("K48-B1-2").email("user2@k48.io").name("User Two").status(UserStatus.PENDING_ACTIVATION).build());

        var result = csvImportService.importUsers(file, adminId);

        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors().get(0).error()).contains("MISSING_REQUIRED_FIELD: email");
    }

    @Test
    void importUsers_skipsRowsWithInvalidEmailFormat() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B1-1,invalid-email,User One,+123,B1,SE
                K48-B1-2,user2@k48.io,User Two,+456,B1,DA
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var adminId = UUID.randomUUID();

        when(userProvisioningService.createUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(User.builder().id(UUID.randomUUID()).matricule("K48-B1-2").email("user2@k48.io").name("User Two").status(UserStatus.PENDING_ACTIVATION).build());

        var result = csvImportService.importUsers(file, adminId);

        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors().get(0).error()).isEqualTo("INVALID_EMAIL_FORMAT");
    }

    @Test
    void importUsers_allowsBlankPhone() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B1-1,user1@k48.io,User One,,B1,SE
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var adminId = UUID.randomUUID();

        when(userProvisioningService.createUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(User.builder()
                        .id(UUID.randomUUID())
                        .matricule("K48-B1-1")
                        .email("user1@k48.io")
                        .name("User One")
                        .status(UserStatus.PENDING_ACTIVATION)
                        .build());

        var result = csvImportService.importUsers(file, adminId);

        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(0);
    }

    @Test
    void importUsers_rejectsInvalidBatchFormat() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B1-1,user1@k48.io,User One,+237600000000,2024,SE
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var adminId = UUID.randomUUID();

        var result = csvImportService.importUsers(file, adminId);

        assertThat(result.imported()).isEqualTo(0);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors().get(0).error()).isEqualTo("INVALID_BATCH_FORMAT");
    }

    @Test
    void importUsers_rejectsMismatchedMatriculeBatch() {
        var csv = """
                matricule,email,name,phone,batch,specialization
                K48-B2-1,user1@k48.io,User One,+237600000000,B1,SE
                """;
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var adminId = UUID.randomUUID();

        var result = csvImportService.importUsers(file, adminId);

        assertThat(result.imported()).isEqualTo(0);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors().get(0).error()).contains("INVALID_MATRICULE_FORMAT");
    }

    @Test
    void importUsers_throwsExceptionForEmptyCsv() {
        var csv = "matricule,email,name,phone,batch,specialization\n";
        var file = new MockMultipartFile("file", "users.csv", "text/csv", csv.getBytes());
        var adminId = UUID.randomUUID();

        assertThatThrownBy(() -> csvImportService.importUsers(file, adminId))
                .isInstanceOfSatisfying(CsvImportService.CsvImportException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo("CSV_NO_DATA_ROWS");
                    assertThat(ex.getMessage()).contains("no data rows");
                });

        verify(userProvisioningService, never()).createUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void importUsers_throwsExceptionForNullFile() {
        var adminId = UUID.randomUUID();

        assertThatThrownBy(() -> csvImportService.importUsers(null, adminId))
                .isInstanceOfSatisfying(CsvImportService.CsvImportException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo("INVALID_FILE_FORMAT");
                    assertThat(ex.getMessage()).contains("empty or missing");
                });
    }
}
