package pe.edu.vallegrande.vg_ms_assistance.infrastructure.rest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.*;
import pe.edu.vallegrande.vg_ms_assistance.application.service.StorageService;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
@Tag(name = "File Upload", description = "File upload endpoints for Supabase Storage")
public class FileUploadController {

    private final StorageService storageService;
    private static final String[] ALLOWED_EXTENSIONS = { ".pdf", ".jpg", ".jpeg", ".png", ".doc", ".docx" };

    @PostMapping("/upload")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload justification document to Supabase Storage")
    public Mono<Map<String, String>> uploadFile(
            @RequestPart("file") FilePart filePart,
            @RequestParam(value = "folder", defaultValue = "justifications") String folder) {

        String originalFilename = filePart.filename();
        
        log.info("=== UPLOAD REQUEST RECEIVED ===");
        log.info("Original filename: {}", originalFilename);
        log.info("Target folder: {}", folder);
        log.info("File headers: {}", filePart.headers());

        // Validar extensión
        if (!isValidExtension(originalFilename)) {
            log.error("Invalid file extension: {}", originalFilename);
            return Mono.error(new IllegalArgumentException(
                    "Tipo de archivo no permitido. Solo se permiten: PDF, JPG, PNG, DOC, DOCX"));
        }

        log.info("Starting upload to Supabase...");

        return storageService.uploadFile(filePart, folder)
                .doOnNext(fileUrl -> log.info("Upload completed. URL: {}", fileUrl))
                .map(fileUrl -> {
                    Map<String, String> response = new HashMap<>();
                    response.put("url", fileUrl);
                    response.put("originalName", originalFilename);
                    response.put("message", "File uploaded successfully");
                    log.info("=== UPLOAD SUCCESS ===");
                    log.info("Response: {}", response);
                    return response;
                })
                .doOnError(error -> log.error("=== UPLOAD FAILED ===", error))
                .onErrorResume(error -> {
                    log.error("Error uploading file: {}", error.getMessage(), error);
                    return Mono.error(new RuntimeException("Error al subir el archivo: " + error.getMessage()));
                });
    }

    @DeleteMapping("/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete file from Supabase Storage")
    public Mono<Void> deleteFile(@RequestParam("url") String fileUrl) {
        log.info("Deleting file: {}", fileUrl);
        return storageService.deleteFile(fileUrl);
    }

    @GetMapping("/list")
    @Operation(summary = "List files from Supabase Storage folder")
    public reactor.core.publisher.Flux<Map<String, Object>> listFiles(
            @RequestParam(value = "folder", defaultValue = "justifications") String folder) {
        log.info("Listing files from folder: {}", folder);
        return storageService.listFiles(folder);
    }

    private boolean isValidExtension(String filename) {
        String lowerFilename = filename.toLowerCase();
        for (String ext : ALLOWED_EXTENSIONS) {
            if (lowerFilename.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }
}
