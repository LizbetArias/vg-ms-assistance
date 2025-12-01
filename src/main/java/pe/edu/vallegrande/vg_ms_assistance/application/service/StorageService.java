package pe.edu.vallegrande.vg_ms_assistance.application.service;

import org.springframework.http.codec.multipart.FilePart;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

public interface StorageService {

    Mono<String> uploadFile(FilePart filePart, String folder);

    Mono<Void> deleteFile(String fileUrl);

    String getPublicUrl(String filePath);

    Flux<Map<String, Object>> listFiles(String folder);
}
