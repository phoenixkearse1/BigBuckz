package com.bigbuckz.service;

import com.bigbuckz.exception.JournalOperationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;

/** Private storage transport. Callers must authorize the journal before accessing this adapter. */
@Service
public class JournalDocumentStorageService {
    private final HttpClient client;
    private final String base;
    private final String key;

    @Autowired
    public JournalDocumentStorageService(@Value("${SUPABASE_URL}") String base,
                                         @Value("${SUPABASE_SERVICE_ROLE_KEY}") String key) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build(),base,key);
    }

    public JournalDocumentStorageService(HttpClient client, String base, String key) {
        this.client = client; this.base = base.replaceAll("/+$",""); this.key = key;
    }

    private HttpRequest.Builder request(String route, String path) {
        if (!path.matches("journals/[1-9][0-9]*/[a-f0-9-]{36}\\.(pdf|doc|docx|xls|xlsx|csv|jpg|jpeg|png)")) throw unavailable();
        try {
            return HttpRequest.newBuilder(URI.create(base + "/storage/v1/object/" + route + "journal-source-documents/" + path))
                .timeout(Duration.ofSeconds(20)).header("Authorization","Bearer " + key).header("apikey",key);
        } catch (IllegalArgumentException ex) { throw unavailable(); }
    }

    public void upload(String path, String mime, byte[] bytes) {
        send(request("",path).header("Content-Type",mime).header("x-upsert","false")
            .POST(HttpRequest.BodyPublishers.ofByteArray(bytes)).build(),false);
    }

    public byte[] download(String path) { return send(request("authenticated/",path).GET().build(),false); }

    public void delete(String path) { send(request("",path).DELETE().build(),true); }

    private byte[] send(HttpRequest request, boolean allowMissing) {
        try {
            var bytes = new ByteArrayOutputStream();
            HttpResponse<Void> response = client.send(request, info -> {
                if (!request.method().equals("GET") || info.statusCode() < 200 || info.statusCode() >= 300)
                    return HttpResponse.BodySubscribers.discarding();
                return HttpResponse.BodySubscribers.ofByteArrayConsumer(part -> part.ifPresent(chunk -> {
                    if ((long)bytes.size() + chunk.length > JournalDocumentValidator.MAX_BYTES) throw unavailable();
                    bytes.writeBytes(chunk);
                }));
            });
            if ((response.statusCode() < 200 || response.statusCode() >= 300)
                && !(allowMissing && response.statusCode() == 404)) throw unavailable();
            return bytes.toByteArray();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt(); throw unavailable();
        } catch (java.io.IOException | IllegalArgumentException ex) { throw unavailable(); }
    }

    private JournalOperationException unavailable() {
        return new JournalOperationException(HttpStatus.SERVICE_UNAVAILABLE,"STORAGE_UNAVAILABLE");
    }
}
