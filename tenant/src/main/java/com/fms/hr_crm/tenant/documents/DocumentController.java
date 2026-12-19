package com.fms.hr_crm.tenant.documents;

import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Files on leads, clients and properties. Permissions per record type are checked in {@link DocumentService}. */
@RestController
@RequestMapping("/api/tenant/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documents;

    @GetMapping
    public List<DocumentView> list(@AuthenticationPrincipal TenantUser user, @RequestParam String entityType,
                                   @RequestParam UUID entityId) {
        return documents.list(user, entityType, entityId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentView upload(@AuthenticationPrincipal TenantUser user, @RequestParam String entityType,
                               @RequestParam UUID entityId, @RequestPart("file") MultipartFile file) throws IOException {
        return documents.upload(user, entityType, entityId, file.getOriginalFilename(), file.getBytes());
    }

    /** {"url": ...} when the storage gives a signed link, otherwise {"url": null} and the client uses /content. */
    @GetMapping("/{id}/link")
    public Map<String, Object> link(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        var body = new HashMap<String, Object>();
        body.put("url", documents.link(user, id).orElse(null));
        return body;
    }

    @GetMapping("/{id}/content")
    public ResponseEntity<byte[]> content(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        var file = documents.content(user, id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        documents.delete(user, id);
    }
}
