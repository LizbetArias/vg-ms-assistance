package pe.edu.vallegrande.vg_ms_assistance.application.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vg_ms_assistance.application.config.SupabaseConfig;
import pe.edu.vallegrande.vg_ms_assistance.application.service.StorageService;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupabaseStorageService implements StorageService {

    private final SupabaseConfig supabaseConfig;
    private final WebClient.Builder webClientBuilder;

    @Override
    public Mono<String> uploadFile(FilePart filePart, String folder) {
        String originalFilename = filePart.filename();
        String extension = getFileExtension(originalFilename);
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String uniqueFilename = String.format("%s_%s%s", UUID.randomUUID(), timestamp, extension);
        String filePath = folder != null && !folder.isEmpty()
                ? folder + "/" + uniqueFilename
                : uniqueFilename;

        log.info("Uploading file to Supabase: {}", filePath);

        return DataBufferUtils.join(filePart.content())
                .flatMap(dataBuffer -> {
                    byte[] bytes = new byte[dataBuffer.readableByteCount()];
                    dataBuffer.read(bytes);
                    DataBufferUtils.release(dataBuffer);

                    // Determinar el Content-Type basado en la extensión
                    String contentType = getContentType(extension);
                    
                    return webClientBuilder.build()
                            .post()
                            .uri(supabaseConfig.getSupabaseUrl() + "/storage/v1/object/"
                                    + supabaseConfig.getBucketName() + "/" + filePath)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + supabaseConfig.getApiKey())
                            .header("apikey", supabaseConfig.getApiKey())
                            .header(HttpHeaders.CONTENT_TYPE, contentType)
                            .header("x-upsert", "false")
                            .header("cache-control", "public, max-age=31536000")
                            .body(BodyInserters.fromValue(bytes))
                            .retrieve()
                            .bodyToMono(String.class)
                            .map(response -> {
                                String publicUrl = getPublicUrl(filePath);
                                log.info("File uploaded successfully: {}", publicUrl);
                                return publicUrl;
                            })
                            .onErrorResume(error -> {
                                log.error("Error uploading file to Supabase: {}", error.getMessage());
                                return Mono.error(new RuntimeException("Failed to upload file: " + error.getMessage()));
                            });
                });
    }

    @Override
    public Mono<Void> deleteFile(String fileUrl) {
        if (fileUrl == null || fileUrl.isEmpty()) {
            return Mono.empty();
        }

        String filePath = extractFilePathFromUrl(fileUrl);
        log.info("Deleting file from Supabase: {}", filePath);

        return webClientBuilder.build()
                .delete()
                .uri(supabaseConfig.getSupabaseUrl() + "/storage/v1/object/"
                        + supabaseConfig.getBucketName() + "/" + filePath)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + supabaseConfig.getApiKey())
                .header("apikey", supabaseConfig.getApiKey())
                .retrieve()
                .bodyToMono(Void.class)
                .doOnSuccess(v -> log.info("File deleted successfully: {}", filePath))
                .onErrorResume(error -> {
                    log.warn("Error deleting file from Supabase: {}", error.getMessage());
                    return Mono.empty();
                });
    }

    @Override
    public String getPublicUrl(String filePath) {
        return String.format("%s/storage/v1/object/public/%s/%s",
                supabaseConfig.getSupabaseUrl(),
                supabaseConfig.getBucketName(),
                filePath);
    }

    private String getFileExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf("."));
    }

    private String getContentType(String extension) {
        return switch (extension.toLowerCase()) {
            case ".pdf" -> "application/pdf";
            case ".png" -> "image/png";
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".doc" -> "application/msword";
            case ".docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            default -> "application/octet-stream";
        };
    }

    private String extractFilePathFromUrl(String fileUrl) {
        String bucketPath = "/storage/v1/object/public/" + supabaseConfig.getBucketName() + "/";
        int index = fileUrl.indexOf(bucketPath);
        if (index != -1) {
            return fileUrl.substring(index + bucketPath.length());
        }
        return fileUrl;
    }

    @Override
    @SuppressWarnings("unchecked")
    public reactor.core.publisher.Flux<java.util.Map<String, Object>> listFiles(String folder) {
        String path = folder != null && !folder.isEmpty() ? folder : "";
        log.info("Listing files from Supabase folder: {}", path);
        log.info("Request URL: {}/storage/v1/object/list/{}", supabaseConfig.getSupabaseUrl(),
                supabaseConfig.getBucketName());
        log.info("Request body: prefix={}, limit=100, offset=0", path);

        return webClientBuilder.build()
                .post()
                .uri(supabaseConfig.getSupabaseUrl() + "/storage/v1/object/list/" + supabaseConfig.getBucketName())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + supabaseConfig.getApiKey())
                .header("apikey", supabaseConfig.getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(java.util.Map.of(
                        "prefix", path,
                        "limit", 100,
                        "offset", 0))
                .retrieve()
                .bodyToMono(java.util.List.class)
                .doOnNext(response -> log.info("Supabase list response: {}", response))
                .flatMapMany(list -> reactor.core.publisher.Flux.fromIterable((java.util.List<java.util.Map>) list))
                .map(file -> {
                    java.util.Map<String, Object> fileMap = (java.util.Map<String, Object>) file;
                    String fileName = (String) fileMap.get("name");
                    if (fileName != null && !fileName.isEmpty()) {
                        String filePath = path.isEmpty() ? fileName : path + "/" + fileName;
                        fileMap.put("publicUrl", getPublicUrl(filePath));
                        log.info("File found: {} -> {}", fileName, fileMap.get("publicUrl"));
                    }
                    return fileMap;
                })
                .doOnError(error -> log.error("Error listing files from Supabase", error))
                .onErrorResume(error -> {
                    log.error("Error listing files from Supabase: {}", error.getMessage(), error);
                    return reactor.core.publisher.Flux.empty();
                });
    }
}
