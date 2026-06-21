package org.example.collaborativefileeditor.storageservice.service;

import org.example.collaborativefileeditor.common.dto.FileRef;
import org.example.collaborativefileeditor.storageservice.config.S3Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.UUID;

@Component
public class StorageService {

    private static final Logger log = LoggerFactory.getLogger(StorageService.class);

    private final S3AsyncClient s3Client;
    private final S3Presigner presigner;
    private final S3Properties props;

    public StorageService(S3AsyncClient s3Client, S3Presigner presigner, S3Properties props) {
        this.s3Client = s3Client;
        this.presigner = presigner;
        this.props = props;
    }

    public Mono<FileRef> upload(FilePart filePart) {
        String fileName = filePart.filename();
        String key = UUID.randomUUID() + "/" + fileName;
        String contentType = filePart.headers().getContentType() != null
                ? filePart.headers().getContentType().toString()
                : "application/octet-stream";

        return filePart.content()
                .reduce(
                    new java.io.ByteArrayOutputStream(),
                    (baos, db) -> {
                        byte[] bytes = new byte[db.readableByteCount()];
                        db.read(bytes);
                        DataBufferUtils.release(db);
                        baos.write(bytes, 0, bytes.length);
                        return baos;
                    }
                )
                .flatMap(baos -> {
                    byte[] allBytes = baos.toByteArray();
                    PutObjectRequest request = PutObjectRequest.builder()
                            .bucket(props.getBucket())
                            .key(key)
                            .contentType(contentType)
                            .contentLength((long) allBytes.length)
                            .overrideConfiguration(c -> c.requestChecksumCalculation(software.amazon.awssdk.core.RequestChecksumCalculation.WHEN_REQUIRED))
                            .build();
                    return Mono.fromFuture(s3Client.putObject(request, AsyncRequestBody.fromBytes(allBytes)))
                            .map(response -> {
                                log.info("Uploaded key={} size={} eTag={}", key, allBytes.length, response.eTag());
                                return new FileRef(key, fileName, allBytes.length, contentType);
                            });
                })
                .onErrorMap(e -> {
                    log.error("Upload failed for {}", fileName, e);
                    return new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Upload failed: " + e.getMessage());
                });
    }

    public Mono<FileDescriptor> download(String key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(props.getBucket())
                .key(key)
                .build();

        return Mono.fromFuture(
                s3Client.getObject(request, AsyncResponseTransformer.toPublisher())
        ).flatMap(response -> {
            GetObjectResponse objResponse = response.response();
            long contentLength = objResponse.contentLength();
            String contentType = objResponse.contentType();
            Flux<ByteBuffer> content = Flux.from(response);
            return Mono.just(new FileDescriptor(key, contentLength, contentType, content));
        }).onErrorResume(NoSuchKeyException.class, e -> {
            log.warn("Key not found: {}", key);
            return Mono.empty();
        }).onErrorMap(e -> {
            log.error("Download failed for key={}", key, e);
            return new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Download failed: " + e.getMessage());
        });
    }

    public Mono<Void> delete(String key) {
        DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(props.getBucket())
                .key(key)
                .build();

        return Mono.fromFuture(s3Client.deleteObject(request))
                .doOnSuccess(r -> log.info("Deleted key={}", key))
                .onErrorMap(e -> {
                    log.error("Delete failed for key={}", key, e);
                    return new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Delete failed: " + e.getMessage());
                })
                .then();
    }

    public Mono<String> generateUploadUrl(String fileName, long contentLength) {
        String key = UUID.randomUUID() + "/" + fileName;

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(props.getBucket())
                .key(key)
                .contentLength(contentLength)
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .putObjectRequest(request)
                .signatureDuration(Duration.ofHours(1))
                .build();

        PresignedPutObjectRequest presigned = presigner.presignPutObject(presignRequest);
        String url = presigned.url().toString();
        log.info("Generated upload URL for key={}", key);
        return Mono.just(url);
    }

    public Mono<String> generateDownloadUrl(String key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(props.getBucket())
                .key(key)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .getObjectRequest(request)
                .signatureDuration(Duration.ofHours(1))
                .build();

        PresignedGetObjectRequest presigned = presigner.presignGetObject(presignRequest);
        log.info("Generated download URL for key={}", key);
        return Mono.just(presigned.url().toString());
    }

    public record FileDescriptor(String key, long contentLength, String contentType, Flux<ByteBuffer> content) {}
}
