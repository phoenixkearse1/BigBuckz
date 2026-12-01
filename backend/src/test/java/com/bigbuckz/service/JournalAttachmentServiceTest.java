package com.bigbuckz.service;

import com.bigbuckz.dto.*;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.*;
import com.bigbuckz.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.AdditionalMatchers.aryEq;

class JournalAttachmentServiceTest {
    JournalRepository journals = mock(JournalRepository.class);
    JournalAttachmentRepository attachments = mock(JournalAttachmentRepository.class);
    UserRepository users = mock(UserRepository.class);
    JournalDocumentStorageService storage = mock(JournalDocumentStorageService.class);
    JournalAttachmentService service = new JournalAttachmentService(journals,attachments,users,new JournalDocumentValidator(),storage);
    byte[] bytes = "name,amount\nCash,10".getBytes(StandardCharsets.UTF_8);

    @BeforeEach void setup() {
        User user = new User(); user.setId(7L); user.setRole(new Role("ACCOUNTANT"));
        when(users.findByUsername("author")).thenReturn(Optional.of(user));
        when(journals.lock(1)).thenReturn(true); state("DRAFT",7);
        TransactionSynchronizationManager.initSynchronization();
    }
    @AfterEach void clear() { TransactionSynchronizationManager.clearSynchronization(); }

    private void state(String status,long actor) {
        when(journals.findById(1)).thenReturn(new JournalResponse(1L,LocalDate.of(2026,11,1),"Test",status,actor,
            null,null,null,null,null,0,BigDecimal.ZERO,BigDecimal.ZERO,false));
    }
    private MockMultipartFile file() { return new MockMultipartFile("file","source.csv","text/csv",bytes); }
    private JournalAttachmentResponse metadata() {
        return new JournalAttachmentResponse(11L,1L,"source.csv","text/csv",(long)bytes.length,7L,null);
    }
    private void rolledBack() {
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
    }

    @Test void uploadUsesGeneratedPathAndSessionActor() {
        when(attachments.insert(eq(1L),eq("source.csv"),eq("text/csv"),anyString(),eq((long)bytes.length),eq(7L))).thenReturn(metadata());
        assertEquals(11L,service.upload("author",1,file()).id());
        verify(storage).upload(matches("journals/1/[a-f0-9-]{36}\\.csv"),eq("text/csv"),aryEq(bytes));
        verify(journals).setAuditActor(7);
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        verify(storage,never()).delete(anyString());
    }

    @ParameterizedTest @ValueSource(strings={"PENDING","APPROVED"})
    void uploadsLockedAfterSubmission(String status) {
        state(status,7);
        assertEquals(409,assertThrows(JournalOperationException.class,() -> service.upload("author",1,file())).getStatus().value());
        verifyNoInteractions(storage,attachments);
    }

    @Test void anotherAuthorsJournalCannotReceiveUploads() {
        state("DRAFT",99);
        assertThrows(JournalOperationException.class,() -> service.upload("author",1,file()));
        verifyNoInteractions(storage,attachments);
    }

    @Test void rejectedJournalAllowsUpload() {
        state("REJECTED",7); service.upload("author",1,file());
        verify(storage).upload(anyString(),eq("text/csv"),any(byte[].class));
    }

    @Test void metadataFailureRegistersStorageCleanupAfterRollback() {
        when(attachments.insert(anyLong(),anyString(),anyString(),anyString(),anyLong(),anyLong()))
            .thenThrow(new DataIntegrityViolationException("Test failure"));
        assertThrows(DataIntegrityViolationException.class,() -> service.upload("author",1,file()));
        rolledBack(); verify(storage).delete(matches("journals/1/[a-f0-9-]{36}\\.csv"));
    }

    @Test void uploadTimeoutAlsoAttemptsCleanupOnRollback() {
        doThrow(new JournalOperationException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"STORAGE_UNAVAILABLE"))
            .when(storage).upload(anyString(),anyString(),any(byte[].class));
        assertThrows(JournalOperationException.class,() -> service.upload("author",1,file()));
        rolledBack(); verify(storage).delete(anyString()); verifyNoInteractions(attachments);
    }

    @Test void failedCleanupDoesNotHideTheOriginalDatabaseFailure() {
        when(attachments.insert(anyLong(),anyString(),anyString(),anyString(),anyLong(),anyLong()))
            .thenThrow(new DataIntegrityViolationException("Original metadata failure"));
        doThrow(new IllegalStateException("Storage unreachable")).when(storage).delete(anyString());
        var ex = assertThrows(DataIntegrityViolationException.class,() -> service.upload("author",1,file()));
        assertDoesNotThrow(this::rolledBack);
        assertEquals("Original metadata failure",ex.getMessage());
    }

    @Test void draftOwnerCanRemoveAndStorageDeletesOnlyAfterCommit() {
        String path="journals/1/12345678-1234-1234-1234-123456789abc.csv";
        when(attachments.find(1,11)).thenReturn(new JournalAttachmentRepository.StoredAttachment(metadata(),"journal-source-documents",path));
        when(attachments.delete(1,11)).thenReturn(1);
        service.delete("author",1,11);
        verify(storage,never()).delete(anyString());
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(storage).delete(path);
    }

    @ParameterizedTest @ValueSource(strings={"PENDING","APPROVED","REJECTED"})
    void submittedDocumentsCannotBeRemoved(String status) {
        state(status,7);
        assertEquals(409,assertThrows(JournalOperationException.class,()->service.delete("author",1,11)).getStatus().value());
        verifyNoInteractions(attachments,storage);
    }

    @Test void otherOwnerCannotRemoveDocument() {
        state("DRAFT",99);
        assertEquals(403,assertThrows(JournalOperationException.class,()->service.delete("author",1,11)).getStatus().value());
        verifyNoInteractions(attachments,storage);
    }

    @Test void attachmentIdMustBelongToRequestedJournal() {
        assertEquals(404,assertThrows(JournalOperationException.class,() -> service.download("author",1,999)).getStatus().value());
        verify(attachments).find(1,999); verifyNoInteractions(storage);
    }

    @Test void privateDownloadChecksStoredPathAndSize() {
        String path = "journals/1/12345678-1234-1234-1234-123456789abc.csv";
        when(attachments.find(1,11)).thenReturn(new JournalAttachmentRepository.StoredAttachment(metadata(),"journal-source-documents",path));
        when(storage.download(path)).thenReturn(bytes);
        assertArrayEquals(bytes,service.download("author",1,11).bytes());
        when(storage.download(path)).thenReturn(new byte[]{1});
        assertEquals(503,assertThrows(JournalOperationException.class,() -> service.download("author",1,11)).getStatus().value());
    }
}
