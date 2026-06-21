package org.example.collaborativefileeditor.storageservice.controller;

import org.example.collaborativefileeditor.common.dto.FileRef;
import org.example.collaborativefileeditor.storageservice.service.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.ByteBuffer;

@RestController
@RequestMapping("/api/storage")
public class StorageController {

    private static final Logger log = LoggerFactory.getLogger(StorageController.class);

    private final StorageService storageService;
    private final DataBufferFactory dataBufferFactory = new DefaultDataBufferFactory();

    public StorageController(StorageService storageService) {
        this.storageService = storageService;
    }

    @PostMapping("/upload")
    public Mono<FileRef> upload(@RequestPart("file") FilePart filePart) {
        log.info("Upload request: filename={}", filePart.filename());
        return storageService.upload(filePart);
    }

    @GetMapping("/download")
    public Mono<org.springframework.http.ResponseEntity<Flux<DataBuffer>>> download(@RequestParam String key) {
        log.info("Download request: key={}", key);
        return storageService.download(key)
                .map(desc -> {
                    Flux<DataBuffer> dataBufferFlux = desc.content()
                            .map(bb -> {
                                DataBuffer db = dataBufferFactory.allocateBuffer(bb.remaining());
                                db.write(bb);
                                return db;
                            });
                    return org.springframework.http.ResponseEntity.ok()
                            .header(HttpHeaders.CONTENT_DISPOSITION,
                                    "attachment; filename=\"" + key.substring(key.indexOf('/') + 1) + "\"")
                            .contentType(MediaType.parseMediaType(desc.contentType()))
                            .contentLength(desc.contentLength())
                            .body(dataBufferFlux);
                })
                .defaultIfEmpty(org.springframework.http.ResponseEntity.notFound().build());
    }

    @GetMapping("/upload-url")
    public Mono<java.util.Map<String, String>> getUploadUrl(
            @RequestParam String fileName,
            @RequestParam(defaultValue = "0") long contentLength) {
        return storageService.generateUploadUrl(fileName, contentLength)
                .map(url -> java.util.Map.of("url", url));
    }

    @GetMapping("/download-url")
    public Mono<java.util.Map<String, String>> getDownloadUrl(@RequestParam String key) {
        return storageService.generateDownloadUrl(key)
                .map(url -> java.util.Map.of("url", url));
    }

    @DeleteMapping
    public Mono<Void> delete(@RequestParam String key) {
        log.info("Delete request: key={}", key);
        return storageService.delete(key);
    }

    @GetMapping("/ping")
    public Mono<java.util.Map<String, String>> ping() {
        return Mono.just(java.util.Map.of("status", "pong"));
    }
}
