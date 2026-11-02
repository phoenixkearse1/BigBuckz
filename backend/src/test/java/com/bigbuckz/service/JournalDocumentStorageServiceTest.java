package com.bigbuckz.service;

import com.bigbuckz.exception.JournalOperationException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class JournalDocumentStorageServiceTest {
    HttpServer server;
    JournalDocumentStorageService storage;
    String path = "journals/1/12345678-1234-1234-1234-123456789abc.pdf";
    AtomicReference<String> method = new AtomicReference<>(), route = new AtomicReference<>(), auth = new AtomicReference<>();
    AtomicReference<byte[]> requestBody = new AtomicReference<>();
    int status = 200;
    byte[] response = "document".getBytes(StandardCharsets.UTF_8);

    @BeforeEach void setup() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",exchange -> {
            method.set(exchange.getRequestMethod()); route.set(exchange.getRequestURI().getPath());
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(exchange.getRequestBody().readAllBytes());
            exchange.sendResponseHeaders(status,response.length);
            try (var out = exchange.getResponseBody()) { out.write(response); }
        });
        server.start();
        storage = new JournalDocumentStorageService(HttpClient.newHttpClient(),
            "http://127.0.0.1:" + server.getAddress().getPort(),"test-only-key");
    }
    @AfterEach void stop() { server.stop(0); }

    @Test void uploadsToPrivateBucketUsingServerCredentials() {
        byte[] bytes = "%PDF-1.7 %%EOF".getBytes(StandardCharsets.UTF_8);
        storage.upload(path,"application/pdf",bytes);
        assertEquals("POST",method.get());
        assertEquals("/storage/v1/object/journal-source-documents/" + path,route.get());
        assertEquals("Bearer test-only-key",auth.get()); assertArrayEquals(bytes,requestBody.get());
    }

    @Test void downloadsThroughAuthenticatedRoute() {
        assertArrayEquals(response,storage.download(path));
        assertEquals("GET",method.get());
        assertEquals("/storage/v1/object/authenticated/journal-source-documents/" + path,route.get());
    }

    @Test void cleanupDeletesGeneratedObjectAndAcceptsAlreadyMissing() {
        status = 404; storage.delete(path);
        assertEquals("DELETE",method.get());
    }

    @Test void failuresDoNotExposeRemoteErrorBodies() {
        status = 500; response = "secret storage internals".getBytes(StandardCharsets.UTF_8);
        var ex = assertThrows(JournalOperationException.class,() -> storage.download(path));
        assertEquals("STORAGE_UNAVAILABLE",ex.getCode()); assertFalse(ex.getMessage().contains("secret"));
    }

    @Test void unsafePathsNeverReachStorage() {
        assertThrows(JournalOperationException.class,() -> storage.download("../another-bucket/file.pdf"));
        assertNull(method.get());
    }

    @Test void oversizedDownloadIsBounded() {
        response = new byte[JournalDocumentValidator.MAX_BYTES + 1];
        assertThrows(JournalOperationException.class,() -> storage.download(path));
    }
}
