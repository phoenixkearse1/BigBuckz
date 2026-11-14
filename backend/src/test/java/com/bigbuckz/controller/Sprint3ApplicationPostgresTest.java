package com.bigbuckz.controller;

import com.bigbuckz.repository.*;
import com.bigbuckz.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Full Spring Boot/JPA/security integration; only external mail and storage transports are mocked. */
@EnabledIfSystemProperty(named="sprint3.http.postgres.url",
    matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/bigbuckz_sprint3_http_test")
@SpringBootTest
@AutoConfigureMockMvc
class Sprint3ApplicationPostgresTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JournalNotificationProcessor notifications;
    @Autowired JournalNotificationRepository outbox;
    @Autowired EmailLogRepository logs;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean JavaMailSender mail;
    @MockitoBean JournalDocumentStorageService storage;
    private final JsonMapper json = JsonMapper.builder().build();
    private MockHttpSession author, manager, admin, reader;
    private long cash, revenue;
    private final Map<String,byte[]> objects = new ConcurrentHashMap<>();

    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) throws Exception {
        String url = System.getProperty("sprint3.http.postgres.url");
        if (url == null || !url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/bigbuckz_sprint3_http_test"))
            throw new IllegalArgumentException("Only the named disposable HTTP test database is permitted.");
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(url,"postgres",""));
        String marker = jdbc.queryForObject("SELECT shobj_description(oid,'pg_database') FROM pg_database WHERE datname=current_database()",String.class);
        if (!"BigBuckz disposable Sprint 3 HTTP integration tests".equals(marker))
            throw new IllegalArgumentException("Disposable HTTP database marker missing; setup refused.");
        jdbc.execute("""
            DO $$ BEGIN
              IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='anon') THEN CREATE ROLE anon; END IF;
              IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='authenticated') THEN CREATE ROLE authenticated; END IF;
            END $$;
            CREATE SCHEMA IF NOT EXISTS storage;
            CREATE TABLE IF NOT EXISTS storage.buckets(id TEXT PRIMARY KEY,name TEXT,public BOOLEAN,
                file_size_limit BIGINT,allowed_mime_types TEXT[]);
            """);
        for (String file : List.of("schema.sql","sprint2_chart_of_accounts.sql","sprint3_journalizing_ledger.sql","error_messages.sql"))
            jdbc.execute(Files.readString(Path.of("../database",file)));
        // Minimum S4 header contract needed by journal detail; real S4 migration is tested separately.
        jdbc.execute("ALTER TABLE public.journal_entries ADD COLUMN IF NOT EXISTS entry_kind varchar(12) NOT NULL DEFAULT 'STANDARD'");
        registry.add("spring.datasource.url",() -> url);
        registry.add("spring.datasource.driver-class-name",() -> "org.postgresql.Driver");
        registry.add("spring.datasource.username",() -> "postgres");
        registry.add("spring.datasource.password",() -> "");
        registry.add("spring.jpa.database-platform",() -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto",() -> "validate");
        registry.add("RESEND_API_KEY",() -> ""); // Always use the mocked SMTP transport, even if the host has a provider key.
        registry.add("app.journal-notifications.enabled",() -> "false");
    }

    @BeforeEach void fixtures() throws Exception {
        jdbc.execute("TRUNCATE public.users,public.accounts,public.journal_entries,public.journal_event_log RESTART IDENTITY CASCADE");
        jdbc.update("INSERT INTO public.roles(name) VALUES('ADMIN'),('MANAGER'),('ACCOUNTANT') ON CONFLICT(name) DO NOTHING");
        for (var user : List.of(new Object[]{7,"author","ACCOUNTANT"},new Object[]{8,"manager","MANAGER"},
                new Object[]{9,"otherManager","MANAGER"},new Object[]{10,"admin","ADMIN"},new Object[]{11,"reader","ACCOUNTANT"})) {
            jdbc.update("""
                INSERT INTO public.users(id,username,first_name,last_name,email,password_hash,role_id,account_status)
                VALUES(?,?,'Test','User',?,'test-only-no-login',(SELECT id FROM public.roles WHERE name=?),'ACTIVE')
                """,user[0],user[1],user[1]+"@example.test",user[2]);
        }
        author = session("author",7); manager = session("manager",8); admin = session("admin",10); reader = session("reader",11);
        cash = account("Cash",100,"Asset",1000);
        revenue = account("Revenue",400,"Revenue",200);
        objects.clear();
        doAnswer(call -> { objects.put(call.getArgument(0),((byte[])call.getArgument(2)).clone()); return null; })
            .when(storage).upload(anyString(),anyString(),any(byte[].class));
        when(storage.download(anyString())).thenAnswer(call -> objects.get(call.getArgument(0)));
        doAnswer(call -> { objects.remove(call.getArgument(0)); return null; }).when(storage).delete(anyString());
    }

    private MockHttpSession session(String username,long id) {
        var session = new MockHttpSession(); session.setAttribute("username",username); session.setAttribute("userId",id); return session;
    }

    private RequestBuilder csrf(AbstractMockHttpServletRequestBuilder<?> request,MockHttpSession session) throws Exception {
        JsonNode token = json.readTree(mvc.perform(get("/api/auth/csrf").session(session)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        return request.session(session).header(token.get("headerName").asText(),token.get("token").asText());
    }

    private JsonNode write(MockHttpServletRequestBuilder request,MockHttpSession session,String body,int expected) throws Exception {
        if (body != null) request.contentType("application/json").content(body);
        var secured = csrf(request,session);
        String response = mvc.perform(secured).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    private long account(String name,int number,String category,int initial) throws Exception {
        short categoryId = jdbc.queryForObject("SELECT id FROM public.account_categories WHERE category_name=?",Short.class,category);
        short subcategory = jdbc.queryForObject("SELECT min(id) FROM public.account_subcategories WHERE category_id=?",Short.class,categoryId);
        return write(post("/api/accounts"),admin,"""
            {"accountName":"%s","accountNumber":%d,"accountDescription":"Integration fixture",
             "categoryId":%d,"subcategoryId":%d,"displayOrder":1,"initialBalance":%d}
            """.formatted(name,number,categoryId,subcategory,initial),200).get("accountId").asLong();
    }

    private long draft(MockHttpSession session) throws Exception {
        return write(post("/api/journals"),session,"{\"entryDate\":\"2026-11-01\",\"description\":\"Office supplies\"}",201).at("/journal/id").asLong();
    }
    private void addLine(MockHttpSession session,long id,int number,long account,String side,String amount) throws Exception {
        write(post("/api/journals/"+id+"/lines"),session,
            "{\"lineNumber\":"+number+",\"accountId\":"+account+",\"side\":\""+side+"\",\"amount\":"+amount+"}",201);
    }
    private long balanced(MockHttpSession session,String amount) throws Exception {
        long id = draft(session); addLine(session,id,1,cash,"DEBIT",amount); addLine(session,id,2,revenue,"CREDIT",amount); return id;
    }

    @Test void fullHttpJournalAttachmentNotificationApprovalAndLedgerFlow() throws Exception {
        long id = balanced(author,"125.50");
        var upload = multipart("/api/journals/"+id+"/attachments")
            .file(new MockMultipartFile("file","source.csv","text/csv",new byte[]{65,44,66}));
        var metadata = json.readTree(mvc.perform(csrf(upload,author)).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString());
        assertFalse(metadata.has("storageObjectPath"));
        long attachment = metadata.get("id").asLong();
        mvc.perform(get("/api/journals/"+id+"/attachments/"+attachment+"/download").session(reader))
            .andExpect(status().isOk()).andExpect(content().bytes(new byte[]{65,44,66}))
            .andExpect(header().string("Cache-Control","no-store"));
        assertEquals("PENDING",write(put("/api/journals/"+id+"/submit"),author,null,200).at("/journal/status").asText());
        long event = outbox.candidates(20).getFirst(); assertTrue(notifications.process(event));
        assertTrue(logs.existsByUserIdAndEmailTypeAndDeliveryStatus(8L,"JRN_SUBMITTED_"+event,"SENT"));
        assertTrue(logs.existsByUserIdAndEmailTypeAndDeliveryStatus(9L,"JRN_SUBMITTED_"+event,"SENT"));
        write(put("/api/journals/"+id+"/approve"),manager,null,200);
        write(put("/api/journals/"+id+"/approve"),manager,null,409);
        mvc.perform(get("/api/accounts/"+cash+"/ledger").session(author)).andExpect(status().isOk())
            .andExpect(jsonPath("$.account.initialBalance").value(1000.00))
            .andExpect(jsonPath("$.entries[0].balance").value(1125.50))
            .andExpect(jsonPath("$.entries[0].posting.postReference").value((int)id));
        mvc.perform(get("/api/accounts/"+revenue+"/ledger").session(author)).andExpect(status().isOk())
            .andExpect(jsonPath("$.entries[0].balance").value(325.50));
        mvc.perform(get("/api/journals/"+id).session(reader)).andExpect(status().isOk()).andExpect(jsonPath("$.journal.status").value("APPROVED"));
        mvc.perform(get("/api/accounts/"+cash+"/events").session(manager)).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].beforeData").isEmpty()).andExpect(jsonPath("$[0].changedByUserId").value(10));
        verify(mail,times(2)).send(any(SimpleMailMessage.class));
    }

    @Test void unbalancedHttpSubmissionReturnsCatalogErrorAfterRealRollback() throws Exception {
        long id = draft(author); addLine(author,id,1,cash,"DEBIT","10.00"); addLine(author,id,2,revenue,"CREDIT","9.99");
        JsonNode error = write(put("/api/journals/"+id+"/submit"),author,null,400);
        assertEquals("JRN002",error.get("code").asText()); assertEquals("Total debits must equal total credits.",error.get("error").asText());
        assertEquals("DRAFT",jdbc.queryForObject("SELECT status FROM public.journal_entries WHERE id=?",String.class,id));
        assertTrue(outbox.candidates(20).isEmpty());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ledger_entries",Integer.class));
    }

    @Test void rejectionCorrectionAndResubmissionThroughHttp() throws Exception {
        long id = balanced(author,"10.00"); write(put("/api/journals/"+id+"/submit"),author,null,200);
        write(put("/api/journals/"+id+"/reject"),manager,"{\"rejectionComment\":\" \"}",400);
        write(put("/api/journals/"+id+"/reject"),manager,"{\"rejectionComment\":\"Correct source\"}",200);
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ledger_entries",Integer.class));
        JsonNode details = json.readTree(mvc.perform(get("/api/journals/"+id).session(author))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        for (int index=0;index<2;index++) {
            long lineId = details.get("lines").get(index).get("id").asLong();
            write(put("/api/journals/"+id+"/lines/"+lineId),author,
                "{\"lineNumber\":"+(index+1)+",\"accountId\":"+(index==0 ? cash : revenue)
                    +",\"side\":\""+(index==0 ? "DEBIT" : "CREDIT")+"\",\"amount\":12.50}",200);
        }
        JsonNode result = write(put("/api/journals/"+id+"/submit"),author,null,200);
        assertTrue(result.at("/journal/rejectionComment").isNull());
        write(put("/api/journals/"+id+"/approve"),manager,null,200);
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ledger_entries",Integer.class));
        mvc.perform(get("/api/accounts/"+cash+"/ledger").session(author)).andExpect(status().isOk())
            .andExpect(jsonPath("$.entries[0].balance").value(1012.50));
    }

    @Test void realJpaRecipientCommitsSurviveRetryAndOutboxRollback() throws Exception {
        long id = balanced(author,"10.00"); write(put("/api/journals/"+id+"/submit"),author,null,200);
        long event = outbox.candidates(20).getFirst(); var failOnce = new AtomicBoolean(true);
        doAnswer(call -> {
            SimpleMailMessage message = call.getArgument(0);
            if (message.getTo()[0].equals("otherManager@example.test") && failOnce.compareAndSet(true,false))
                throw new MailSendException("Simulated temporary failure");
            return null;
        }).when(mail).send(any(SimpleMailMessage.class));
        assertFalse(notifications.process(event));
        assertTrue(logs.existsByUserIdAndEmailTypeAndDeliveryStatus(8L,"JRN_SUBMITTED_"+event,"SENT"));
        assertTrue(logs.existsByUserIdAndEmailTypeAndDeliveryStatus(9L,"JRN_SUBMITTED_"+event,"FAILED"));
        assertTrue(notifications.process(event)); verify(mail,times(3)).send(any(SimpleMailMessage.class));
        long another = balanced(author,"20.00"); write(put("/api/journals/"+another+"/submit"),author,null,200);
        long next = outbox.candidates(20).getFirst();
        assertThrows(IllegalStateException.class,() -> new TransactionTemplate(transactions).execute(status -> {
            assertTrue(notifications.process(next)); throw new IllegalStateException("Simulated outer rollback");
        }));
        assertTrue(logs.existsByUserIdAndEmailTypeAndDeliveryStatus(8L,"JRN_SUBMITTED_"+next,"SENT"));
        assertNull(jdbc.queryForObject("SELECT processed_at FROM public.journal_notification_outbox WHERE id=?",java.time.OffsetDateTime.class,next));
        assertTrue(notifications.process(next)); verify(mail,times(5)).send(any(SimpleMailMessage.class));
    }

    @Test void accountEmailUsesRealUsersAndJpaLogsWithRoleEnforcement() throws Exception {
        mvc.perform(get("/api/accounts/"+cash+"/email-recipients").session(author)).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3)).andExpect(jsonPath("$[0].email").doesNotExist());
        write(post("/api/accounts/"+cash+"/email"),author,"{\"recipientUserId\":8,\"subject\":\"Question\",\"message\":\"Please review\"}",200);
        assertTrue(logs.existsByUserIdAndEmailTypeAndDeliveryStatus(8L,"ACCOUNT_MESSAGE","SENT"));
        write(post("/api/accounts/"+cash+"/email"),author,"{\"recipientUserId\":11,\"subject\":\"Question\",\"message\":\"Please review\"}",403);
        mvc.perform(get("/api/accounts/"+cash+"/email-recipients").session(manager)).andExpect(status().isForbidden());
        verify(mail,times(1)).send(any(SimpleMailMessage.class));
    }

    @Test void selfApprovalAndRoleRevocationAreEnforcedUsingDatabaseUsers() throws Exception {
        long id = balanced(manager,"10.00"); write(put("/api/journals/"+id+"/submit"),manager,null,200);
        assertEquals("SELF_APPROVAL",write(put("/api/journals/"+id+"/approve"),manager,null,403).get("code").asText());
        jdbc.update("UPDATE public.users SET role_id=(SELECT id FROM public.roles WHERE name='ACCOUNTANT') WHERE id=8");
        mvc.perform(csrf(put("/api/journals/"+id+"/approve"),manager)).andExpect(status().isForbidden());
        assertEquals("PENDING",jdbc.queryForObject("SELECT status FROM public.journal_entries WHERE id=?",String.class,id));
    }
}
