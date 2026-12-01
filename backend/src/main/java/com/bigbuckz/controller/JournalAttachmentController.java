package com.bigbuckz.controller;

import com.bigbuckz.dto.JournalAttachmentResponse;
import com.bigbuckz.service.JournalAttachmentService;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/journals/{journalId}/attachments")
public class JournalAttachmentController {
    private final JournalAttachmentService service;
    public JournalAttachmentController(JournalAttachmentService service) { this.service = service; }

    @GetMapping
    public List<JournalAttachmentResponse> list(Authentication auth, @PathVariable long journalId) {
        return service.list(auth.getName(),journalId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public JournalAttachmentResponse upload(Authentication auth, @PathVariable long journalId,
                                              @RequestParam("file") MultipartFile file) {
        return service.upload(auth.getName(),journalId,file);
    }

    @DeleteMapping("/{attachmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication auth, @PathVariable long journalId, @PathVariable long attachmentId) {
        service.delete(auth.getName(),journalId,attachmentId);
    }

    @GetMapping("/{attachmentId}/download")
    public ResponseEntity<byte[]> download(Authentication auth, @PathVariable long journalId, @PathVariable long attachmentId) {
        var result = service.download(auth.getName(),journalId,attachmentId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(result.metadata().mimeType()))
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                .filename(result.metadata().originalFilename(),StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options","nosniff").contentLength(result.bytes().length).body(result.bytes());
    }
}
