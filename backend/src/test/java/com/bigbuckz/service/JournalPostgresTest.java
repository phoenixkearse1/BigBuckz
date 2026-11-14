package com.bigbuckz.service;

import com.bigbuckz.dto.*;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Opt-in, real-trigger tests. Never reads application configuration or Supabase credentials. */
@EnabledIfSystemProperty(named = "sprint3.postgres.url",
    matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/bigbuckz_sprint3_test")
class JournalPostgresTest {
    private static JdbcTemplate jdbc;
    private static DataSourceTransactionManager transactions;
    private JournalService journals;
    private LedgerService ledger;
    private JournalAttachmentService attachments;
    private JournalDocumentStorageService documentStorage;
    private UserRepository notificationUsers;

    @BeforeAll static void initializeDisposableDatabase() throws Exception {
        String url = System.getProperty("sprint3.postgres.url");
        if (url == null || !url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/bigbuckz_sprint3_test"))
            throw new IllegalArgumentException("Only the named disposable loopback database is allowed.");
        var source = new DriverManagerDataSource(url,"postgres","");
        jdbc = new JdbcTemplate(source);
        jdbc.setQueryTimeout(10);
        // Require an explicit marker before any fixture/schema writes, even at a permitted URL.
        String marker = jdbc.queryForObject("""
            SELECT shobj_description(oid,'pg_database') FROM pg_database WHERE datname=current_database()
            """,String.class);
        if (!"BigBuckz disposable Sprint 3 integration tests".equals(marker))
            throw new IllegalArgumentException("Disposable database marker is missing; setup refused.");
        transactions = new DataSourceTransactionManager(source);
        jdbc.execute("""
            DO $$ BEGIN
              IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='anon') THEN CREATE ROLE anon; END IF;
              IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='authenticated') THEN CREATE ROLE authenticated; END IF;
            END $$;
            CREATE TABLE IF NOT EXISTS public.roles(id SMALLINT PRIMARY KEY,name VARCHAR(20));
            CREATE TABLE IF NOT EXISTS public.users(id BIGINT PRIMARY KEY,username VARCHAR(100),
                role_id SMALLINT REFERENCES public.roles(id),account_status VARCHAR(20));
            CREATE TABLE IF NOT EXISTS public.accounts(id BIGINT PRIMARY KEY,account_number INTEGER,
                account_name VARCHAR(100),normal_side VARCHAR(10),initial_balance NUMERIC(15,2),active BOOLEAN);
            CREATE SCHEMA IF NOT EXISTS storage;
            CREATE TABLE IF NOT EXISTS storage.buckets(id TEXT PRIMARY KEY,name TEXT,public BOOLEAN,
                file_size_limit BIGINT,allowed_mime_types TEXT[]);
            INSERT INTO public.roles VALUES(1,'ACCOUNTANT'),(2,'MANAGER'),(3,'ADMIN') ON CONFLICT DO NOTHING;
            INSERT INTO public.users VALUES(7,'author',1,'ACTIVE'),(8,'manager',2,'ACTIVE'),
                (9,'otherManager',2,'ACTIVE'),(10,'admin',3,'ACTIVE') ON CONFLICT DO NOTHING;
            INSERT INTO public.accounts VALUES(1,100,'Cash','DEBIT',1000,true),
                (2,400,'Revenue','CREDIT',200,true),(3,101,'Unused','DEBIT',50,true) ON CONFLICT DO NOTHING;
            """);
        // Execute the team's actual SQL unchanged, including audit, posting and outbox triggers.
        jdbc.execute(Files.readString(Path.of("../database/sprint3_journalizing_ledger.sql")));
        // Minimum S4 header contract needed by journal detail; real S4 migration is tested separately.
        jdbc.execute("ALTER TABLE public.journal_entries ADD COLUMN IF NOT EXISTS entry_kind varchar(12) NOT NULL DEFAULT 'STANDARD'");
        String baseSchema = Files.readString(Path.of("../database/schema.sql"));
        int emailTable = baseSchema.indexOf("CREATE TABLE IF NOT EXISTS email_log (");
        jdbc.execute(baseSchema.substring(emailTable,baseSchema.indexOf(";",emailTable)+1));
    }

    @BeforeEach void resetFixtures() {
        jdbc.execute("""
            TRUNCATE public.journal_entries,public.journal_entry_lines,public.journal_source_documents,
                public.ledger_entries,public.journal_event_log,public.journal_notification_outbox,public.email_log RESTART IDENTITY CASCADE
            """);
        jdbc.update("UPDATE public.accounts SET active=true");
        jdbc.update("UPDATE public.users SET account_status='ACTIVE'");
        var users = mock(UserRepository.class);
        notificationUsers = users;
        actor(users,"author",7,"ACCOUNTANT"); actor(users,"manager",8,"MANAGER");
        actor(users,"otherManager",9,"MANAGER"); actor(users,"admin",10,"ADMIN");
        journals = transactional(new JournalService(new JournalRepository(jdbc),new JournalLineRepository(jdbc),users));
        ledger = transactional(new LedgerService(new LedgerRepository(jdbc),users));
        documentStorage = mock(JournalDocumentStorageService.class);
        attachments = transactional(new JournalAttachmentService(new JournalRepository(jdbc),
            new JournalAttachmentRepository(jdbc),users,new JournalDocumentValidator(),documentStorage));
    }

    private void actor(UserRepository users, String name, long id, String role) {
        User user = new User(); user.setId(id); user.setUsername(name); user.setRole(new Role(role));
        user.setEmail(name + "@example.test");
        user.setAccountStatus("ACTIVE"); when(users.findByUsername(name)).thenReturn(Optional.of(user));
    }

    @SuppressWarnings("unchecked")
    private <T> T transactional(T target) {
        var factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(transactions,new AnnotationTransactionAttributeSource()));
        return (T)factory.getProxy();
    }

    private long draft(String author, LocalDate date) {
        return journals.create(author,new JournalCreateRequest(date,"Test posting")).journal().id();
    }

    private JournalLineRequest line(int number,long account,String side,String amount) {
        return new JournalLineRequest(number,account,side,new BigDecimal(amount),null);
    }

    private long balanced(String author,LocalDate date,String amount) {
        long id = draft(author,date);
        journals.addLine(author,id,line(1,1,"DEBIT",amount));
        journals.addLine(author,id,line(2,2,"CREDIT",amount));
        return id;
    }

    private int count(String table) {
        // Called only with constant test-owned table names, never user input.
        return jdbc.queryForObject("SELECT COUNT(*) FROM public." + table,Integer.class);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings={"   ", " Test "})
    void optionalDescriptionCanBeCreatedClearedAndPosted(String description) {
        LocalDate date = LocalDate.of(2026,11,1);
        long id = journals.create("author",new JournalCreateRequest(date,description)).journal().id();
        String expected = description == null || description.isBlank() ? null : "Test";
        assertEquals(expected,journals.get("author",id).journal().description());
        journals.update("author",id,new JournalCreateRequest(date,"Existing"));
        journals.update("author",id,new JournalCreateRequest(date,description));
        assertEquals(expected,journals.get("author",id).journal().description());
        journals.addLine("author",id,line(1,1,"DEBIT","10.00"));
        journals.addLine("author",id,line(2,2,"CREDIT","10.00"));
        journals.submit("author",id);
        journals.approve("manager",id);
        assertEquals(2,count("ledger_entries"));
        assertEquals(expected,jdbc.queryForObject(
            "SELECT description FROM public.ledger_entries WHERE journal_entry_id=? LIMIT 1",String.class,id));
    }

    @Test void apiMessageSeedIsRepeatableAndPreservesExistingMessages() throws Exception {
        var catalog = new JournalErrorRepository(jdbc);
        var transaction = new TransactionTemplate(transactions);
        String seed = Files.readString(Path.of("../database/sprint3_error_messages.sql"));
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            jdbc.update("DELETE FROM public.journal_error_messages WHERE error_code NOT LIKE 'JRN%'");
            jdbc.update("INSERT INTO public.journal_error_messages(error_code,message,active) VALUES('FORBIDDEN','Custom wording',false)");
            jdbc.execute(seed);
            jdbc.execute(seed);
            assertEquals(27, jdbc.queryForObject("SELECT count(*) FROM public.journal_error_messages", Integer.class));
            assertNull(catalog.findMessage("FORBIDDEN"));
            assertEquals("Custom wording",jdbc.queryForObject("SELECT message FROM public.journal_error_messages WHERE error_code='FORBIDDEN'",String.class));
            for (String code : List.of("INVALID_REQUEST","INVALID_FILTER","NOT_FOUND","CONFLICT","UNAVAILABLE",
                "SELF_APPROVAL","ATTACHMENT_TYPE","ATTACHMENT_SIZE","STORAGE_UNAVAILABLE","EMAIL_RECIPIENT",
                "EMAIL_UNAVAILABLE","CSRF_INVALID","AUTHENTICATION_REQUIRED","SESSION_UNAVAILABLE",
                "UNSUPPORTED_MEDIA_TYPE","METHOD_NOT_ALLOWED")) assertNotNull(catalog.findMessage(code),code);
        });
    }

    @Test void deploymentSqlRetiresLegacyGuardAndKeepsRejectedCorrection() throws Exception {
        // Let TransactionTemplate own the outer boundary so this regression fixture rolls back.
        String migration = Files.readString(Path.of("../database/sprint3_journalizing_ledger.sql"))
            .replaceFirst("(?m)^BEGIN;\\R", "").replaceFirst("(?m)^COMMIT;\\s*$", "");
        var transaction = new TransactionTemplate(transactions);
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            jdbc.execute("""
                CREATE OR REPLACE FUNCTION public.guard_journal_lines_draft() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                  IF (SELECT status FROM public.journal_entries WHERE id=NEW.journal_entry_id) <> 'DRAFT' THEN
                    RAISE EXCEPTION 'Only draft journal entries can be modified';
                  END IF;
                  RETURN NEW;
                END $$;
                CREATE TRIGGER trg_journal_lines_draft BEFORE INSERT OR UPDATE ON public.journal_entry_lines
                FOR EACH ROW EXECUTE FUNCTION public.guard_journal_lines_draft();
                """);
            jdbc.execute(migration);
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM pg_trigger WHERE tgrelid='public.journal_entry_lines'::regclass AND tgname='trg_journal_lines_draft'",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pg_trigger WHERE tgrelid='public.journal_entry_lines'::regclass AND tgname='trg_bb_s3_guard_line' AND tgenabled='O'",Integer.class));
            long id = balanced("author",LocalDate.of(2026,11,1),"10.00");
            journals.submit("author",id);
            journals.reject("manager",id,new JournalReviewRequest("Correct amounts"));
            long lineId = journals.get("author",id).lines().getFirst().id();
            journals.updateLine("author",id,lineId,line(1,1,"DEBIT","12.50"));
            assertEquals("REJECTED",journals.get("author",id).journal().status());
        });
    }

    @Test void approvalPostsOnceAndAttributesAuditToManager() {
        long id = balanced("author",LocalDate.of(2026,11,1),"125.50");
        assertEquals("PENDING",journals.submit("author",id).journal().status());
        assertEquals(0,count("ledger_entries"));
        var approved = journals.approve("manager",id).journal();
        assertEquals("APPROVED",approved.status()); assertEquals(8L,approved.reviewedByUserId());
        assertEquals(2,count("ledger_entries"));
        assertEquals(409,assertThrows(JournalOperationException.class,
            () -> journals.approve("manager",id)).getStatus().value());
        assertEquals(2,count("ledger_entries"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.journal_notification_outbox WHERE event_type='APPROVED'",Integer.class));
        assertEquals(1,jdbc.queryForObject("""
            SELECT COUNT(*) FROM public.journal_event_log WHERE entity_name='journal_entries'
              AND after_image->>'status'='APPROVED' AND changed_by_user_id=8
            """,Integer.class));
        var cash = ledger.get("author",1,null,null,null,null,100,0);
        var revenue = ledger.get("author",2,null,null,null,null,100,0);
        assertEquals(new BigDecimal("1125.50"),cash.entries().getFirst().balance());
        assertEquals(new BigDecimal("325.50"),revenue.entries().getFirst().balance());
        assertEquals(id,cash.entries().getFirst().posting().postReference());
    }

    @Test void unbalancedSubmissionRollsBackStatusAuditAndOutbox() {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00");
        long credit = journals.get("author",id).lines().getLast().id();
        journals.updateLine("author",id,credit,line(2,2,"CREDIT","9.99"));
        int auditBefore = count("journal_event_log");
        assertThrows(DataAccessException.class,() -> journals.submit("author",id));
        assertEquals("DRAFT",journals.get("author",id).journal().status());
        assertEquals(auditBefore,count("journal_event_log"));
        assertEquals(0,count("journal_notification_outbox")); assertEquals(0,count("ledger_entries"));
        assertEquals("Total debits must equal total credits.",new JournalErrorRepository(jdbc).findMessage("JRN002"));
    }

    @Test void missingDebitOrCreditCannotSubmit() {
        for (String side : List.of("DEBIT","CREDIT")) {
            long id = draft("author",LocalDate.of(2026,11,1));
            journals.addLine("author",id,line(1,1,side,"10.00"));
            assertThrows(DataAccessException.class,() -> journals.submit("author",id));
            assertEquals("DRAFT",journals.get("author",id).journal().status());
        }
        assertEquals(0,count("ledger_entries")); assertEquals(0,count("journal_notification_outbox"));
    }

    @Test void multipleDebitsAndCreditsBalanceExactly() {
        long id = draft("author",LocalDate.of(2026,11,1));
        journals.addLine("author",id,line(1,2,"CREDIT","0.20"));
        journals.addLine("author",id,line(2,1,"DEBIT","0.10"));
        journals.addLine("author",id,line(3,1,"DEBIT","0.20"));
        journals.addLine("author",id,line(4,2,"CREDIT","0.10"));
        assertEquals("DEBIT",journals.get("author",id).lines().getFirst().side());
        journals.submit("author",id); journals.approve("manager",id);
        assertEquals(4,count("ledger_entries"));
        assertEquals(new BigDecimal("1000.30"),ledger.get("author",1,null,null,null,null,100,0).entries().getLast().balance());
    }

    @Test void invalidAndInactiveAccountsLeaveNoLinesOrAuditWrites() {
        long id = draft("author",LocalDate.of(2026,11,1));
        int before = count("journal_event_log");
        assertThrows(DataAccessException.class,() -> journals.addLine("author",id,line(1,999,"DEBIT","1.00")));
        jdbc.update("UPDATE public.accounts SET active=false WHERE id=1");
        assertThrows(DataAccessException.class,() -> journals.addLine("author",id,line(1,1,"DEBIT","1.00")));
        assertEquals(0,count("journal_entry_lines")); assertEquals(before,count("journal_event_log"));
    }

    @Test void rejectionRequiresReasonAndNeverPostsThenAllowsResubmission() {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00");
        journals.submit("author",id);
        assertThrows(JournalOperationException.class,() -> journals.reject("manager",id,new JournalReviewRequest(" ")));
        assertEquals("PENDING",journals.get("author",id).journal().status());
        assertEquals("REJECTED",journals.reject("manager",id,new JournalReviewRequest("Fix source")).journal().status());
        assertEquals(0,count("ledger_entries"));
        long lineId = journals.get("author",id).lines().getFirst().id();
        journals.updateLine("author",id,lineId,line(1,1,"DEBIT","10.00"));
        assertNull(journals.submit("author",id).journal().rejectionComment());
        journals.approve("manager",id);
        assertEquals(2,count("ledger_entries"));
    }

    @Test void approvalFailureRollsBackAllTransactionalWrites() {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00");
        journals.submit("author",id);
        int before = count("journal_event_log");
        assertThrows(IllegalStateException.class,() -> new TransactionTemplate(transactions).execute(status -> {
            journals.approve("manager",id);
            assertEquals(2,count("ledger_entries"));
            throw new IllegalStateException("Simulate failure after posting");
        }));
        assertEquals("PENDING",journals.get("author",id).journal().status());
        assertEquals(0,count("ledger_entries")); assertEquals(before,count("journal_event_log"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.journal_notification_outbox WHERE event_type='APPROVED'",Integer.class));
        journals.approve("manager",id); assertEquals(2,count("ledger_entries"));
    }

    @Test void concurrentApprovalsPostOnlyOnce() throws Exception {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00"); journals.submit("author",id);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> first = () -> reviewAfter(start,"manager",id);
            Callable<Integer> second = () -> reviewAfter(start,"otherManager",id);
            var a = executor.submit(first); var b = executor.submit(second); start.countDown();
            var results = List.of(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
            assertEquals(1,results.stream().filter(n -> n == 200).count());
            assertEquals(1,results.stream().filter(n -> n == 409).count());
        }
        assertEquals(2,count("ledger_entries"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.journal_notification_outbox WHERE event_type='APPROVED'",Integer.class));
    }

    private int reviewAfter(CountDownLatch start,String username,long id) throws InterruptedException {
        if (!start.await(5,TimeUnit.SECONDS)) throw new IllegalStateException("Test start timed out");
        try { journals.approve(username,id); return 200; }
        catch (JournalOperationException ex) { return ex.getStatus().value(); }
    }

    @Test void approvedDataIsImmutableEvenAtDatabaseLayer() {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00");
        journals.submit("author",id); journals.approve("manager",id);
        assertThrows(DataAccessException.class,() -> jdbc.update("UPDATE public.journal_entries SET description='Changed' WHERE id=?",id));
        assertThrows(DataAccessException.class,() -> jdbc.update("UPDATE public.journal_entry_lines SET amount=20 WHERE journal_entry_id=?",id));
        assertThrows(DataAccessException.class,() -> jdbc.update("DELETE FROM public.ledger_entries WHERE journal_entry_id=?",id));
        assertEquals(2,count("ledger_entries"));
    }

    @Test void ownManagerJournalNeedsAnotherManagerToApprove() {
        long id = balanced("manager",LocalDate.of(2026,11,1),"10.00"); journals.submit("manager",id);
        assertEquals("SELF_APPROVAL",assertThrows(JournalOperationException.class,() -> journals.approve("manager",id)).getCode());
        assertEquals(0,count("ledger_entries")); journals.approve("otherManager",id);
        assertEquals(2,count("ledger_entries"));
    }

    @Test void filteredLedgerRetainsOpeningBalanceAndPriorMovements() {
        long first = balanced("author",LocalDate.of(2026,11,1),"100.00");
        long second = balanced("author",LocalDate.of(2026,11,2),"10.00");
        for (long id : List.of(first,second)) { journals.submit("author",id); journals.approve("manager",id); }
        var result = ledger.get("author",1,LocalDate.of(2026,11,2),LocalDate.of(2026,11,2),"cAsH",new BigDecimal("10.00"),1,0);
        assertEquals(1,result.entries().size());
        assertEquals(new BigDecimal("1110.00"),result.entries().getFirst().balance());
        assertEquals(second,result.entries().getFirst().posting().postReference());
        assertTrue(journals.search("author","APPROVED",null,null,"Revenue",new BigDecimal("10.00"),100)
            .stream().anyMatch(j -> j.id() == second));
    }

    @Test void journalPaginationReachesBeyondFiveHundredWithStableOrdering() {
        jdbc.update("""
            INSERT INTO public.journal_entries(entry_date,description,created_by_user_id)
            SELECT DATE '2026-11-01','Page fixture',7 FROM generate_series(1,503)
            """);
        var first = journals.search("author","DRAFT",null,null,null,null,500,0);
        var last = journals.search("author","DRAFT",null,null,null,null,500,500);
        assertEquals(500,first.size()); assertEquals(3,last.size());
        assertEquals(503L,first.getFirst().id()); assertEquals(4L,first.getLast().id());
        assertEquals(3L,last.getFirst().id()); assertEquals(1L,last.getLast().id());
        assertTrue(journals.search("author","DRAFT",null,null,null,null,500,503).isEmpty());
    }

    @Test void editWaitsForSubmissionThenCannotChangePendingLines() throws Exception {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00");
        var submitted = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var submit = executor.submit(() -> new TransactionTemplate(transactions).execute(status -> {
                    journals.submit("author",id);
                    submitted.countDown();
                    awaitRelease(release);
                    return null;
                }));
                assertTrue(submitted.await(10,TimeUnit.SECONDS));
                var edit = executor.submit(() -> {
                    try {
                        new TransactionTemplate(transactions).execute(status -> {
                            jdbc.queryForObject("SELECT set_config('application_name',?,true)",String.class,"s3_waiting_edit");
                            return journals.addLine("author",id,line(3,1,"DEBIT","1.00"));
                        });
                        return 200;
                    } catch (JournalOperationException ex) { return ex.getStatus().value(); }
                });
                awaitDatabaseLock("s3_waiting_edit");
                release.countDown();
                submit.get(20,TimeUnit.SECONDS);
                assertEquals(409,edit.get(20,TimeUnit.SECONDS));
            } finally { release.countDown(); }
        }
        assertEquals("PENDING",journals.get("author",id).journal().status());
        assertEquals(2,journals.get("author",id).lines().size());
        assertEquals(1,count("journal_notification_outbox")); assertEquals(0,count("ledger_entries"));
    }

    @Test void submissionWaitsForEditAndValidatesTheCommittedAmounts() throws Exception {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00");
        long lineId = journals.get("author",id).lines().getFirst().id();
        var edited = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var edit = executor.submit(() -> new TransactionTemplate(transactions).execute(status -> {
                    journals.updateLine("author",id,lineId,line(1,1,"DEBIT","20.00"));
                    edited.countDown();
                    awaitRelease(release);
                    return null;
                }));
                assertTrue(edited.await(10,TimeUnit.SECONDS));
                var submit = executor.submit(() -> {
                    try {
                        new TransactionTemplate(transactions).execute(status -> {
                            jdbc.queryForObject("SELECT set_config('application_name',?,true)",String.class,"s3_waiting_submit");
                            return journals.submit("author",id);
                        });
                        return "UNEXPECTED_SUCCESS";
                    } catch (DataAccessException ex) {
                        // Assert the real trigger's balancing failure, not just any database exception.
                        return ex.getMostSpecificCause().getMessage();
                    }
                });
                awaitDatabaseLock("s3_waiting_submit");
                release.countDown();
                edit.get(20,TimeUnit.SECONDS);
                assertTrue(submit.get(20,TimeUnit.SECONDS).contains("JRN002"));
            } finally { release.countDown(); }
        }
        var result = journals.get("author",id).journal();
        assertEquals("DRAFT",result.status());
        assertEquals(new BigDecimal("20.00"),result.totalDebits());
        assertEquals(new BigDecimal("10.00"),result.totalCredits());
        assertEquals(0,count("journal_notification_outbox")); assertEquals(0,count("ledger_entries"));
    }

    private void awaitRelease(CountDownLatch release) {
        try {
            if (!release.await(15,TimeUnit.SECONDS)) throw new IllegalStateException("Test release timed out");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Test interrupted",ex);
        }
    }

    private org.springframework.mock.web.MockMultipartFile sourceDocument() {
        return new org.springframework.mock.web.MockMultipartFile("file","source.csv","text/csv",new byte[]{65,44,66});
    }

    @Test void attachmentMetadataPersistsAndDownloadsRemainJournalScoped() {
        long id = draft("author",LocalDate.of(2026,11,1));
        var result = attachments.upload("author",id,sourceDocument());
        assertEquals(7L,result.uploadedByUserId()); assertEquals(3L,result.fileSizeBytes());
        assertEquals(1,attachments.list("admin",id).size());
        String path = jdbc.queryForObject("SELECT storage_object_path FROM public.journal_source_documents WHERE id=?",String.class,result.id());
        assertTrue(path.startsWith("journals/" + id + "/"));
        when(documentStorage.download(path)).thenReturn(new byte[]{65,44,66});
        assertArrayEquals(new byte[]{65,44,66},attachments.download("manager",id,result.id()).bytes());
        long other = draft("author",LocalDate.of(2026,11,1));
        assertEquals(404,assertThrows(JournalOperationException.class,
            () -> attachments.download("author",other,result.id())).getStatus().value());
        verify(documentStorage,never()).delete(anyString());
    }

    @Test void attachmentRollbackRemovesMetadataAndRequestsStorageCleanup() {
        long id = draft("author",LocalDate.of(2026,11,1));
        assertThrows(IllegalStateException.class,() -> new TransactionTemplate(transactions).execute(status -> {
            attachments.upload("author",id,sourceDocument());
            assertEquals(1,count("journal_source_documents"));
            throw new IllegalStateException("Simulated failure after upload");
        }));
        assertEquals(0,count("journal_source_documents"));
        verify(documentStorage).delete(matches("journals/" + id + "/[a-f0-9-]{36}\\.csv"));
        assertEquals("DRAFT",journals.get("author",id).journal().status());
    }

    @Test void attachmentPermissionsLockAtSubmissionAndReopenAfterRejection() {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00");
        assertEquals(403,assertThrows(JournalOperationException.class,
            () -> attachments.upload("manager",id,sourceDocument())).getStatus().value());
        journals.submit("author",id);
        assertEquals(409,assertThrows(JournalOperationException.class,
            () -> attachments.upload("author",id,sourceDocument())).getStatus().value());
        journals.reject("manager",id,new JournalReviewRequest("Source missing"));
        attachments.upload("author",id,sourceDocument());
        assertEquals(1,count("journal_source_documents"));
    }

    private void awaitDatabaseLock(String applicationName) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM pg_stat_activity WHERE datname=current_database()
                    AND application_name=? AND wait_event_type='Lock')
                """,Boolean.class,applicationName))) return;
            Thread.sleep(20);
        }
        fail("The competing transaction did not wait on the journal lock.");
    }

    /** JDBC-backed repository double tests real per-recipient transaction commits, without calling any mail server. */
    private JournalNotificationProcessor notifications(org.springframework.mail.javamail.JavaMailSender mail) {
        var logs = mock(EmailLogRepository.class);
        when(logs.existsByUserIdAndEmailTypeAndDeliveryStatus(anyLong(),anyString(),anyString())).thenAnswer(call ->
            jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM public.email_log WHERE user_id=? AND email_type=? AND delivery_status=?)",
                Boolean.class,call.getArgument(0),call.getArgument(1),call.getArgument(2)));
        when(logs.save(any(com.bigbuckz.model.EmailLog.class))).thenAnswer(call -> {
            com.bigbuckz.model.EmailLog row = call.getArgument(0);
            jdbc.update("""
                INSERT INTO public.email_log(user_id,email_type,recipient_email,subject,delivery_status) VALUES(?,?,?,?,?)
                """,row.getUser().getId(),row.getEmailType(),row.getRecipientEmail(),row.getSubject(),row.getDeliveryStatus());
            return row;
        });
        var delivery = transactional(new JournalNotificationDeliveryService(new EmailService(mail,logs),logs));
        var manager = notificationUsers.findByUsername("manager").orElseThrow();
        var otherManager = notificationUsers.findByUsername("otherManager").orElseThrow();
        when(notificationUsers.findByRole_NameAndAccountStatus("MANAGER","ACTIVE")).thenReturn(List.of(manager,otherManager));
        return transactional(new JournalNotificationProcessor(new JournalNotificationRepository(jdbc),notificationUsers,delivery));
    }

    private long submittedNotification() {
        long id = balanced("author",LocalDate.of(2026,11,1),"10.00"); journals.submit("author",id);
        return jdbc.queryForObject("SELECT id FROM public.journal_notification_outbox WHERE event_type='SUBMITTED'",Long.class);
    }

    @Test void notificationRetrySkipsRecipientsWithCommittedSuccess() {
        long event = submittedNotification();
        var mail = mock(org.springframework.mail.javamail.JavaMailSender.class);
        var firstFailure = new java.util.concurrent.atomic.AtomicBoolean(true);
        doAnswer(call -> {
            org.springframework.mail.SimpleMailMessage message = call.getArgument(0);
            if (message.getTo()[0].equals("otherManager@example.test") && firstFailure.compareAndSet(true,false))
                throw new org.springframework.mail.MailSendException("Simulated temporary failure");
            return null;
        }).when(mail).send(any(org.springframework.mail.SimpleMailMessage.class));
        var processor = notifications(mail);
        assertFalse(processor.process(event));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.email_log WHERE delivery_status='SENT'",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.email_log WHERE delivery_status='FAILED'",Integer.class));
        assertEquals("DELIVERY_NOT_CONFIRMED",jdbc.queryForObject("SELECT last_error FROM public.journal_notification_outbox WHERE id=?",String.class,event));
        assertTrue(processor.process(event)); assertFalse(processor.process(event));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.email_log WHERE delivery_status='SENT'",Integer.class));
        verify(mail,times(3)).send(any(org.springframework.mail.SimpleMailMessage.class));
        assertNotNull(jdbc.queryForObject("SELECT processed_at FROM public.journal_notification_outbox WHERE id=?",java.time.OffsetDateTime.class,event));
    }

    @Test void notificationRecipientSuccessSurvivesOutboxTransactionRollback() {
        long event = submittedNotification();
        var mail = mock(org.springframework.mail.javamail.JavaMailSender.class);
        var processor = notifications(mail);
        assertThrows(IllegalStateException.class,() -> new TransactionTemplate(transactions).execute(status -> {
            assertTrue(processor.process(event));
            throw new IllegalStateException("Simulate outbox transaction failure");
        }));
        assertNull(jdbc.queryForObject("SELECT processed_at FROM public.journal_notification_outbox WHERE id=?",java.time.OffsetDateTime.class,event));
        assertEquals(2,count("email_log"));
        assertTrue(processor.process(event));
        verify(mail,times(2)).send(any(org.springframework.mail.SimpleMailMessage.class));
    }

    @Test void concurrentNotificationWorkersCannotClaimSameEvent() throws Exception {
        long event = submittedNotification();
        var mail = mock(org.springframework.mail.javamail.JavaMailSender.class);
        var sending = new CountDownLatch(1); var release = new CountDownLatch(1);
        var first = new java.util.concurrent.atomic.AtomicBoolean(true);
        doAnswer(call -> {
            if (first.compareAndSet(true,false)) { sending.countDown(); awaitRelease(release); }
            return null;
        }).when(mail).send(any(org.springframework.mail.SimpleMailMessage.class));
        var processor = notifications(mail);
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var a = executor.submit(() -> processor.process(event));
                assertTrue(sending.await(10,TimeUnit.SECONDS));
                var b = executor.submit(() -> processor.process(event));
                assertFalse(b.get(5,TimeUnit.SECONDS));
                release.countDown(); assertTrue(a.get(20,TimeUnit.SECONDS));
            } finally { release.countDown(); }
        }
        assertEquals(2,count("email_log")); verify(mail,times(2)).send(any(org.springframework.mail.SimpleMailMessage.class));
    }

    @Test void notificationWithoutManagersStaysRetryable() {
        long event = submittedNotification();
        assertEquals(List.of(event),new JournalNotificationRepository(jdbc).candidates(20));
        var mail = mock(org.springframework.mail.javamail.JavaMailSender.class);
        var processor = notifications(mail);
        when(notificationUsers.findByRole_NameAndAccountStatus("MANAGER","ACTIVE")).thenReturn(List.of());
        assertFalse(processor.process(event));
        assertEquals("NO_ACTIVE_MANAGERS",jdbc.queryForObject("SELECT last_error FROM public.journal_notification_outbox WHERE id=?",String.class,event));
        assertNull(jdbc.queryForObject("SELECT processed_at FROM public.journal_notification_outbox WHERE id=?",java.time.OffsetDateTime.class,event));
        assertEquals(List.of(event),new JournalNotificationRepository(jdbc).candidates(20));
        verifyNoInteractions(mail);
    }
}
