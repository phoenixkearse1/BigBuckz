package com.bigbuckz.service;

import com.bigbuckz.dto.*;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class JournalServiceTest {
    JournalRepository journals = mock(JournalRepository.class);
    JournalLineRepository lines = mock(JournalLineRepository.class);
    UserRepository users = mock(UserRepository.class);
    JournalService service = new JournalService(journals, lines, users);

    @BeforeEach void setup() {
        User user = new User(); user.setId(7L); user.setRole(new Role("ACCOUNTANT"));
        when(users.findByUsername("author")).thenReturn(Optional.of(user));
        when(journals.lock(1)).thenReturn(true);
        when(journals.findById(1)).thenReturn(journal("DRAFT", 7L));
        when(journals.findEntryKind(1)).thenReturn("STANDARD");
        when(journals.hasSourceDocuments(1)).thenReturn(true);
        when(lines.findByJournal(1)).thenReturn(List.of());
    }

    private JournalResponse journal(String status, long author) {
        return new JournalResponse(1L, LocalDate.of(2026,11,1), "Test", status, author,
            null,null,null,null,null,0,BigDecimal.ZERO,BigDecimal.ZERO,false);
    }

    @Test void createsUsingAuthenticatedUserAndSetsAuditFirst() {
        var request = new JournalCreateRequest(null, "Test");
        when(journals.createDraft(request, 7)).thenReturn(1L);
        var response = service.create("author", request);
        assertEquals(1L, response.journal().id());
        assertEquals("STANDARD", response.entryKind());
        var order = inOrder(journals);
        order.verify(journals).setAuditActor(7);
        order.verify(journals).createDraft(request, 7);
    }

    @Test void closingDraftUsesExistingJournalAndPersistsClassification() {
        var request = new JournalCreateRequest(LocalDate.of(2026,11,1), "Closing");
        when(journals.createDraft(request,7)).thenReturn(1L);
        when(journals.isClosing(1)).thenReturn(true);
        assertTrue(service.createClosing("author", request).closing());
        var order = inOrder(journals);
        order.verify(journals).setAuditActor(7);
        order.verify(journals).createDraft(request,7);
        order.verify(journals).markClosing(1);
    }

    @Test void closingAdviceRequiresAuthorAndClosingDraft() {
        when(journals.isClosing(1)).thenReturn(true);
        when(journals.closingSuggestions(LocalDate.of(2026,11,1))).thenReturn(
            List.of(new ClosingSuggestion(3,"CREDIT",new BigDecimal("25.00"))));
        var advice = service.closingAdvice("author",1);
        assertEquals(new BigDecimal("25.00"),advice.accounts().getFirst().amount());
        when(journals.findById(1)).thenReturn(journal("DRAFT",99));
        assertEquals(403, assertThrows(JournalOperationException.class, () -> service.closingAdvice("author",1)).getStatus().value());
    }

    @Test void staleClosingCannotBeApprovedOrPosted() {
        manager();
        when(journals.isClosing(1)).thenReturn(true);
        when(journals.closingLinesMatchBalances(1,LocalDate.of(2026,11,1))).thenReturn(false);
        var error = assertThrows(JournalOperationException.class, () -> service.approve("manager",1));
        assertEquals("CLOSING_BALANCE_CHANGED",error.getCode());
        verify(journals).lockPosting();
        verify(journals,never()).approve(anyLong(),anyLong());
    }

    @Test void validClosingUsesTheExistingApprovalAndPostingPath() {
        manager();
        when(journals.isClosing(1)).thenReturn(true);
        when(journals.closingLinesMatchBalances(1,LocalDate.of(2026,11,1))).thenReturn(true);
        when(journals.approve(1,8)).thenReturn(1);
        service.approve("manager",1);
        var order = inOrder(journals);
        order.verify(journals).lockPosting();
        order.verify(journals).lock(1);
        order.verify(journals).closingLinesMatchBalances(1,LocalDate.of(2026,11,1));
        order.verify(journals).approve(1,8);
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={"   ", " Test "})
    void optionalDescriptionsAreAcceptedOnCreateAndUpdate(String description) {
        var request = new JournalCreateRequest(LocalDate.of(2026,11,1), description);
        when(journals.createDraft(request,7)).thenReturn(1L);
        when(journals.updateDraft(eq(1L),any(),nullable(String.class))).thenReturn(1);
        service.create("author",request);
        service.update("author",1,request);
        verify(journals).createDraft(request,7);
        verify(journals).updateDraft(1,request.entryDate(),
            description == null || description.isBlank() ? null : "Test");
    }

    @Test void oversizedDescriptionsAndMissingBodiesAreRejected() {
        var oversized = new JournalCreateRequest(LocalDate.now(),"x".repeat(2001));
        assertThrows(JournalOperationException.class, () -> service.create("author",oversized));
        assertThrows(JournalOperationException.class, () -> service.update("author",1,oversized));
        assertThrows(JournalOperationException.class, () -> service.create("author",null));
        assertThrows(JournalOperationException.class, () -> service.update("author",1,null));
        verify(journals,never()).createDraft(any(),anyLong());
        verify(journals,never()).updateDraft(anyLong(),any(),any());
    }

    @Test void anotherAuthorsDraftCannotBeChanged() {
        when(journals.findById(1)).thenReturn(journal("DRAFT", 99L));
        assertThrows(JournalOperationException.class, () -> service.reset("author",1));
        verifyNoInteractions(lines);
        verify(journals, never()).setAuditActor(anyLong());
    }

    @ParameterizedTest @ValueSource(strings={"PENDING","APPROVED"})
    void submittedLinesAreLocked(String status) {
        when(journals.findById(1)).thenReturn(journal(status,7));
        assertThrows(JournalOperationException.class, () -> service.deleteLine("author",1,2));
        verifyNoInteractions(lines);
    }

    @ParameterizedTest @ValueSource(strings={"0","-1","1.001","10000000000000000.00"})
    void invalidAmountsNeverReachRepository(String amount) {
        assertThrows(JournalOperationException.class, () -> service.addLine("author",1,
            new JournalLineRequest(1,2L,"DEBIT",new BigDecimal(amount),null)));
        verifyNoInteractions(lines);
    }

    @Test void duplicateAccountCannotBeAddedToSameJournal() {
        when(lines.findByJournal(1)).thenReturn(List.of(
            new JournalLineResponse(3L, 1L, 1, 22L, "DEBIT", new BigDecimal("10.00"), null)
        ));
        var ex = assertThrows(JournalOperationException.class, () -> service.addLine("author", 1,
            new JournalLineRequest(2, 22L, "CREDIT", new BigDecimal("10.00"), null)));
        assertEquals("JRN011", ex.getCode());
        assertEquals(409, ex.getStatus().value());
        verify(lines, never()).addLine(anyLong(), any());
    }

    @Test void updatingLineMayKeepItsOwnAccount() {
        when(lines.findByJournal(1)).thenReturn(List.of(
            new JournalLineResponse(3L, 1L, 1, 22L, "DEBIT", new BigDecimal("10.00"), null)
        ));
        when(lines.updateLine(eq(1L), eq(3L), any())).thenReturn(1);
        service.updateLine("author", 1, 3,
            new JournalLineRequest(1, 22L, "DEBIT", new BigDecimal("12.00"), null));
        verify(lines).updateLine(eq(1L), eq(3L), any());
    }

    @Test void balancedDraftWithoutDocumentCannotBeSubmitted() {
        when(journals.hasSourceDocuments(1)).thenReturn(false);
        var ex=assertThrows(JournalOperationException.class, ()-> service.submit("author",1));
        assertEquals("JRN012",ex.getCode());
        assertEquals(409,ex.getStatus().value());
        verify(journals,never()).submit(anyLong());
    }

    @Test void pendingJournalWithoutDocumentCannotBeApproved() {
        manager();
        when(journals.hasSourceDocuments(1)).thenReturn(false);
        var ex=assertThrows(JournalOperationException.class, ()-> service.approve("manager",1));
        assertEquals("JRN012",ex.getCode());
        verify(journals,never()).approve(anyLong(),anyLong());
    }

    @Test void rejectedLinesCanBeCorrectedAndResubmitted() {
        when(journals.findById(1)).thenReturn(journal("REJECTED",7));
        when(journals.submit(1)).thenReturn(1);
        service.submit("author",1);
        var order = inOrder(journals);
        order.verify(journals).lock(1);
        order.verify(journals).findById(1);
        order.verify(journals).setAuditActor(7);
        order.verify(journals).submit(1);
    }

    @Test void zeroRowSubmissionIsAConflict() {
        var ex = assertThrows(JournalOperationException.class, () -> service.submit("author",1));
        assertEquals(409, ex.getStatus().value());
    }

    @Test void ownerCanDeleteOwnDraftAndItsLines() {
        when(journals.deleteDraft(1)).thenReturn(1);
        service.deleteDraft("author", 1);
        var order = inOrder(journals);
        order.verify(journals).lock(1);
        order.verify(journals).findById(1);
        order.verify(journals).setAuditActor(7);
        order.verify(journals).hasDeletionDependencies(1);
        order.verify(journals).deleteDraftLines(1);
        order.verify(journals).deleteDraft(1);
    }

    @Test void anotherUsersDraftCannotBeDeleted() {
        when(journals.findById(1)).thenReturn(journal("DRAFT", 99));
        assertThrows(JournalOperationException.class, () -> service.deleteDraft("author", 1));
        verify(journals, never()).deleteDraft(anyLong());
    }

    @ParameterizedTest @ValueSource(strings={"PENDING", "APPROVED", "REJECTED"})
    void onlyDraftCanBeDeleted(String status) {
        when(journals.findById(1)).thenReturn(journal(status, 7));
        assertThrows(JournalOperationException.class, () -> service.deleteDraft("author", 1));
        verify(journals, never()).deleteDraft(anyLong());
    }

    @Test void draftWithDependenciesCannotBeDeleted() {
        when(journals.hasDeletionDependencies(1)).thenReturn(true);
        assertThrows(JournalOperationException.class, () -> service.deleteDraft("author", 1));
        verify(journals, never()).deleteDraftLines(anyLong());
        verify(journals, never()).deleteDraft(anyLong());
    }

    @Test void resetClearsDraftLinesWithoutDeletingHeader() {
        service.reset("author",1);
        verify(lines).resetDraft(1);
        verify(journals, never()).submit(anyLong());
    }

    @Test void resetIsNotAllowedAfterRejection() {
        when(journals.findById(1)).thenReturn(journal("REJECTED",7));
        assertThrows(JournalOperationException.class, () -> service.reset("author",1));
        verifyNoInteractions(lines);
    }

    @Test void invalidDateRangeDoesNotRunSearch() {
        assertThrows(JournalOperationException.class, () -> service.search("author",null,
            LocalDate.of(2026,11,2),LocalDate.of(2026,11,1),null,null,100));
        verify(journals,never()).search(any(),any(),any(),any(),any(),anyInt(),anyInt());
    }

    @Test void searchNormalizesStatusAndPassesExactAmount() {
        service.search("author","pending",null,null," Cash ",new BigDecimal("10.00"),100);
        verify(journals).search("PENDING",null,null,"Cash",new BigDecimal("10.00"),100,0);
    }

    @Test void paginatedSearchValidatesOffsetAndPreservesFilters() {
        service.search("author","approved",null,null," Cash ",new BigDecimal("10.00"),500,500);
        verify(journals).search("APPROVED",null,null,"Cash",new BigDecimal("10.00"),500,500);
        assertThrows(JournalOperationException.class, () -> service.search("author",null,null,null,null,null,100,-1));
        assertThrows(JournalOperationException.class, () -> service.search("author",null,null,null,null,null,100,Integer.MAX_VALUE));
    }

    @Test void administratorCannotCreateJournal() {
        User admin = new User(); admin.setId(8L); admin.setRole(new Role("ADMIN"));
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        assertThrows(JournalOperationException.class, () -> service.create("admin",new JournalCreateRequest(null,"Test")));
        verifyNoInteractions(journals,lines);
    }

    private void manager() {
        User user = new User(); user.setId(8L); user.setRole(new Role("MANAGER")); user.setAccountStatus("ACTIVE");
        when(users.findByUsername("manager")).thenReturn(Optional.of(user));
        when(journals.findById(1)).thenReturn(journal("PENDING",7));
    }

    @Test void approvalLocksSetsActorAndUsesManagerIdentity() {
        manager(); when(journals.approve(1,8)).thenReturn(1);
        service.approve("manager",1);
        var order = inOrder(journals);
        order.verify(journals).lock(1);
        order.verify(journals).findById(1);
        order.verify(journals).setAuditActor(8);
        order.verify(journals).approve(1,8);
    }

    @Test void managerCannotApproveOwnJournal() {
        manager(); when(journals.findById(1)).thenReturn(journal("PENDING",8));
        var ex = assertThrows(JournalOperationException.class, () -> service.approve("manager",1));
        assertEquals("SELF_APPROVAL",ex.getCode());
        verify(journals,never()).approve(anyLong(),anyLong());
    }

    @ParameterizedTest @ValueSource(strings={"DRAFT","APPROVED","REJECTED"})
    void nonPendingJournalCannotBeReviewed(String status) {
        manager(); when(journals.findById(1)).thenReturn(journal(status,7));
        assertEquals(409,assertThrows(JournalOperationException.class,
            () -> service.approve("manager",1)).getStatus().value());
        assertThrows(JournalOperationException.class,
            () -> service.reject("manager",1,new JournalReviewRequest("Fix")));
        verify(journals,never()).approve(anyLong(),anyLong());
        verify(journals,never()).reject(anyLong(),anyLong(),anyString());
    }

    @ParameterizedTest @ValueSource(strings={"","   "})
    void rejectionRequiresReason(String reason) {
        manager();
        assertEquals("JRN005",assertThrows(JournalOperationException.class,
            () -> service.reject("manager",1,new JournalReviewRequest(reason))).getCode());
        verify(journals,never()).reject(anyLong(),anyLong(),anyString());
    }

    @Test void rejectionTrimsReasonAndSetsActor() {
        manager(); when(journals.reject(1,8,"Fix account")).thenReturn(1);
        service.reject("manager",1,new JournalReviewRequest("  Fix account  "));
        var order = inOrder(journals);
        order.verify(journals).setAuditActor(8);
        order.verify(journals).reject(1,8,"Fix account");
    }

    @Test void accountantCannotReview() {
        assertThrows(JournalOperationException.class, () -> service.approve("author",1));
        assertThrows(JournalOperationException.class, () -> service.reject("author",1,new JournalReviewRequest("Fix")));
        verify(journals,never()).lock(anyLong());
    }

    @Test void missingJournalReturns404() {
        manager(); when(journals.lock(1)).thenReturn(false);
        assertEquals(404,assertThrows(JournalOperationException.class,
            () -> service.approve("manager",1)).getStatus().value());
    }

    @Test void zeroRowApprovalIsConflict() {
        manager();
        assertEquals(409,assertThrows(JournalOperationException.class,
            () -> service.approve("manager",1)).getStatus().value());
    }

    @Test void rejectionReasonLengthIsBounded() {
        manager();
        assertThrows(JournalOperationException.class,
            () -> service.reject("manager",1,new JournalReviewRequest("x".repeat(2001))));
        verify(journals,never()).reject(anyLong(),anyLong(),anyString());
    }

    @Test void inactiveManagerCannotReviewEvenWhenCalledOutsideHttp() {
        manager();
        User suspended = new User(); suspended.setId(8L); suspended.setRole(new Role("MANAGER"));
        suspended.setAccountStatus("SUSPENDED");
        when(users.findByUsername("manager")).thenReturn(Optional.of(suspended));
        assertThrows(JournalOperationException.class, () -> service.approve("manager",1));
        verify(journals,never()).lock(anyLong());
    }

    @Test void sprint4AdjustmentDraftUsesAuthenticatedUserAndAuditTrail() {
        var request=new JournalCreateRequest(LocalDate.of(2026,11,13),"Prepaid insurance");
        when(journals.createAdjustingDraft(request,7L)).thenReturn(1L);
        when(journals.findEntryKind(1)).thenReturn("ADJUSTING");
        var response=service.createAdjusting("author",request);
        assertEquals("ADJUSTING",response.entryKind());
        assertEquals(1L,response.journal().id());
        var order=inOrder(journals);
        order.verify(journals).setAuditActor(7L);
        order.verify(journals).createAdjustingDraft(request,7L);
        verify(journals,never()).createDraft(any(),anyLong());
    }

    @Test void sprint4AdjustmentCreateRejectsAnonymousAndAdminActors() {
        assertThrows(JournalOperationException.class,()->
            service.createAdjusting(null,new JournalCreateRequest(null,"No actor")));
        var admin=new User();admin.setId(8L);admin.setRole(new Role("ADMIN"));
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        assertThrows(JournalOperationException.class,()->
            service.createAdjusting("admin",new JournalCreateRequest(null,"Admin")));
        verify(journals,never()).createAdjustingDraft(any(),anyLong());
    }

    @Test void sprint4AdjustmentSearchNormalizesFilters() {
        service.searchAdjusting("author","pending",LocalDate.of(2026,11,1),
            LocalDate.of(2026,11,13)," Cash ",new BigDecimal("25.00"),100,20);
        verify(journals).searchAdjusting("PENDING",LocalDate.of(2026,11,1),
            LocalDate.of(2026,11,13),"Cash",new BigDecimal("25.00"),100,20);
    }

    @Test void sprint4InvalidAdjustmentSearchNeverHitsDatabase() {
        assertThrows(JournalOperationException.class,()->
            service.searchAdjusting("author","invalid",null,null,null,null,100,0));
        assertThrows(JournalOperationException.class,()->
            service.searchAdjusting("author",null,null,null,null,null,100,-1));
        assertThrows(JournalOperationException.class,()->
            service.searchAdjusting("author",null,LocalDate.of(2026,11,13),
                LocalDate.of(2026,11,12),null,null,100,0));
        verify(journals,never()).searchAdjusting(any(),any(),any(),any(),any(),anyInt(),anyInt());
    }
}
