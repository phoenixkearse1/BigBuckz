package com.bigbuckz.controller;

import com.bigbuckz.repository.JournalNotificationRepository;
import com.bigbuckz.service.JournalDocumentStorageService;
import com.bigbuckz.service.JournalNotificationProcessor;
import com.bigbuckz.service.PasswordService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real loopback HTTP, login cookies and servlet multipart parsing; external transports simulated. */
@EnabledIfSystemProperty(named="sprint3.http.postgres.url",
    matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/bigbuckz_sprint3_http_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"server.address=127.0.0.1","server.servlet.session.cookie.secure=false",
        "server.servlet.session.cookie.same-site=lax"})
class Sprint3NetworkPostgresTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordService passwords;
    @Autowired JournalNotificationProcessor notifications;
    @Autowired JournalNotificationRepository outbox;
    @MockitoBean JavaMailSender mail;
    @MockitoBean JournalDocumentStorageService storage;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Map<String,byte[]> objects = new ConcurrentHashMap<>();
    private String password;
    private HttpClient author, manager, admin;
    private long cash, revenue;

    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) throws Exception {
        // Reuse the exact-name/loopback/comment-marker guard before any fixture writes.
        Sprint3ApplicationPostgresTest.database(registry);
    }

    @BeforeEach void fixtures() throws Exception {
        jdbc.execute("TRUNCATE public.users,public.accounts,public.journal_entries,public.journal_event_log RESTART IDENTITY CASCADE");
        jdbc.execute(Files.readString(Path.of("../database/sprint3_error_messages.sql")));
        jdbc.update("INSERT INTO public.roles(name) VALUES('ADMIN'),('MANAGER'),('ACCOUNTANT') ON CONFLICT(name) DO NOTHING");
        password = "Local1!" + UUID.randomUUID();
        String hash = passwords.hashPassword(password);
        for (var user : List.of(new Object[]{7,"author","ACCOUNTANT"},new Object[]{8,"manager","MANAGER"},
            new Object[]{9,"otherManager","MANAGER"},new Object[]{10,"admin","ADMIN"})) {
            jdbc.update("""
                INSERT INTO public.users(id,username,first_name,last_name,email,password_hash,role_id,account_status)
                VALUES(?,?,'Local','Tester',?,?,(SELECT id FROM public.roles WHERE name=?),'ACTIVE')
                """,user[0],user[1],user[1]+"@example.test",hash,user[2]);
        }
        objects.clear();
        doAnswer(call -> { objects.put(call.getArgument(0),((byte[])call.getArgument(2)).clone()); return null; })
            .when(storage).upload(anyString(),anyString(),any(byte[].class));
        when(storage.download(anyString())).thenAnswer(call -> objects.get(call.getArgument(0)));
        doAnswer(call -> { objects.remove(call.getArgument(0)); return null; }).when(storage).delete(anyString());
        author=login("author"); manager=login("manager"); admin=login("admin");
        cash=account("Local cash",100,"Asset",1000);
        revenue=account("Local revenue",400,"Revenue",200);
    }

    private HttpClient client() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5)).build();
    }
    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(20));
    }
    private JsonNode send(HttpClient client,HttpRequest request,int status) throws Exception {
        var result=client.send(request,HttpResponse.BodyHandlers.ofString());
        // Do not include response bodies: login payloads, cookies and secrets never enter assertion output.
        assertEquals(status,result.statusCode(),request.method()+" "+request.uri().getPath());
        return json.readTree(result.body());
    }
    private JsonNode get(HttpClient client,String path,int status) throws Exception {
        return send(client,request(path).GET().build(),status);
    }
    private HttpRequest.Builder csrf(HttpClient client,String path) throws Exception {
        var token=get(client,"/api/auth/csrf",200);
        return request(path).header(token.get("headerName").asText(),token.get("token").asText());
    }
    private JsonNode write(HttpClient client,String method,String path,String body,int status) throws Exception {
        var builder=csrf(client,path);
        if(body!=null) builder.header("Content-Type","application/json");
        return send(client,builder.method(method,body==null ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(body)).build(),status);
    }
    private HttpClient login(String username) throws Exception {
        var client=client();
        get(client,"/api/auth/csrf",200);
        var response=send(client,request("/api/auth/login").header("Content-Type","application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("username",username,"password",password))))
            .build(),200);
        assertEquals(username,response.get("username").asText());
        return client;
    }
    private long account(String name,int number,String category,int initial) throws Exception {
        short categoryId=jdbc.queryForObject("SELECT id FROM public.account_categories WHERE category_name=?",Short.class,category);
        short sub=jdbc.queryForObject("SELECT min(id) FROM public.account_subcategories WHERE category_id=?",Short.class,categoryId);
        return write(admin,"POST","/api/accounts",json.writeValueAsString(Map.of(
            "accountName",name,"accountNumber",number,"accountDescription","Local HTTP check",
            "categoryId",categoryId,"subcategoryId",sub,"displayOrder",1,"initialBalance",initial)),200).get("accountId").asLong();
    }
    private long draft(HttpClient client) throws Exception {
        return write(client,"POST","/api/journals","{\"description\":\"Disposable HTTP workflow\"}",201).at("/journal/id").asLong();
    }
    private String line(int number,long account,String side,String amount) {
        return "{\"lineNumber\":"+number+",\"accountId\":"+account+",\"side\":\""+side+"\",\"amount\":"+amount+"}";
    }
    private long balanced(HttpClient client) throws Exception {
        long id=draft(client);
        write(client,"POST","/api/journals/"+id+"/lines",line(1,cash,"DEBIT","10.00"),201);
        write(client,"POST","/api/journals/"+id+"/lines",line(2,revenue,"CREDIT","10.00"),201);
        return id;
    }

    @Test void actualLoginRejectCorrectResubmitApproveAndLedger() throws Exception {
        long id=balanced(author); String path="/api/journals/"+id;
        write(author,"PUT",path+"/submit",null,200);
        write(manager,"PUT",path+"/reject","{\"rejectionComment\":\"Correct amounts\"}",200);
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.ledger_entries",Integer.class));
        for (var row:get(author,path,200).get("lines")) {
            String side=row.get("side").asText();
            write(author,"PUT",path+"/lines/"+row.get("id").asLong(),
                line(side.equals("DEBIT")?1:2,side.equals("DEBIT")?cash:revenue,side,"12.50"),200);
        }
        assertEquals("PENDING",write(author,"PUT",path+"/submit",null,200).at("/journal/status").asText());
        assertEquals("APPROVED",write(manager,"PUT",path+"/approve",null,200).at("/journal/status").asText());
        write(manager,"PUT",path+"/approve",null,409);
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM public.ledger_entries",Integer.class));
        assertEquals(0,new java.math.BigDecimal("1012.50").compareTo(
            get(author,"/api/accounts/"+cash+"/ledger",200).at("/entries/0/balance").decimalValue()));
        assertEquals(0,new java.math.BigDecimal("212.50").compareTo(
            get(author,"/api/accounts/"+revenue+"/ledger",200).at("/entries/0/balance").decimalValue()));
    }

    @Test void actualHttpValidationCatalogCsrfOwnershipAndSelfApproval() throws Exception {
        long id=draft(author); String path="/api/journals/"+id;
        write(author,"POST",path+"/lines",line(1,cash,"DEBIT","10.00"),201);
        write(author,"POST",path+"/lines",line(2,revenue,"CREDIT","9.00"),201);
        var error=write(author,"PUT",path+"/submit",null,400);
        assertEquals("JRN002",error.get("code").asText());
        assertEquals(jdbc.queryForObject("SELECT message FROM public.journal_error_messages WHERE error_code='JRN002'",String.class),error.get("error").asText());
        write(manager,"PUT",path+"/reset",null,403);
        var csrfError=send(author,request(path+"/submit").PUT(HttpRequest.BodyPublishers.noBody()).build(),403);
        assertEquals("CSRF_INVALID",csrfError.get("code").asText());
        long own=balanced(manager);
        write(manager,"PUT","/api/journals/"+own+"/submit",null,200);
        assertEquals("SELF_APPROVAL",write(manager,"PUT","/api/journals/"+own+"/approve",null,403).get("code").asText());
        assertEquals("AUTHENTICATION_REQUIRED",get(client(),path,403).get("code").asText());
    }

    @Test void actualMultipartDownloadsAndSimulatedEmailDelivery() throws Exception {
        long id=balanced(author); String path="/api/journals/"+id;
        String boundary="LocalBoundary"+UUID.randomUUID();
        byte[] body=("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"sample.csv\"\r\n"
            +"Content-Type: text/csv\r\n\r\nA,B\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8);
        var metadata=send(author,csrf(author,path+"/attachments").header("Content-Type","multipart/form-data; boundary="+boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(),201);
        var response=manager.send(request(path+"/attachments/"+metadata.get("id").asLong()+"/download").GET().build(),HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200,response.statusCode());
        assertArrayEquals("A,B".getBytes(StandardCharsets.UTF_8),response.body());
        assertEquals("no-store",response.headers().firstValue("Cache-Control").orElseThrow());
        write(author,"PUT",path+"/submit",null,200);
        assertTrue(notifications.process(outbox.candidates(20).getFirst()));
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM public.email_log WHERE delivery_status='SENT'",Integer.class));
        write(author,"POST","/api/accounts/"+cash+"/email",
            "{\"recipientUserId\":8,\"subject\":\"Local check\",\"message\":\"Simulated delivery only\"}",200);
        verify(mail,times(3)).send(any(SimpleMailMessage.class));
        assertEquals(3,jdbc.queryForObject("SELECT count(*) FROM public.email_log WHERE delivery_status='SENT'",Integer.class));
    }
}
