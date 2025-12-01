package pe.edu.vallegrande.vg_ms_assistance.infrastructure.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vg_ms_assistance.infrastructure.dto.ClassroomDTO;
import pe.edu.vallegrande.vg_ms_assistance.infrastructure.dto.InstitutionDTO;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class InstitutionClient {

    private final WebClient.Builder webClientBuilder;

    @Value("${external.services.institution.url:http://localhost:9080}")
    private String institutionServiceUrl;

    public Mono<InstitutionDTO> getInstitutionById(String institutionId) {
        log.info("Fetching institution by ID: {}", institutionId);
        
        // Usar getAllInstitutions y filtrar porque el endpoint individual tiene problemas
        return getAllInstitutions()
                .filter(institution -> {
                    String id = institution.getInstitutionId();
                    return id != null && id.equals(institutionId);
                })
                .next()
                .doOnNext(institution -> log.info("✅ Institution found: id={}, name={}", 
                        institution.getInstitutionId(), institution.getDisplayName()))
                .switchIfEmpty(Mono.defer(() -> {
                    log.warn("❌ Institution not found: {}", institutionId);
                    return Mono.empty();
                }));
    }

    public Flux<InstitutionDTO> getAllInstitutions() {
        return webClientBuilder.build()
                .get()
                .uri(institutionServiceUrl + "/api/v1/institutions")
                .retrieve()
                .bodyToMono(
                        new org.springframework.core.ParameterizedTypeReference<pe.edu.vallegrande.vg_ms_assistance.infrastructure.dto.ApiResponse<InstitutionDTO>>() {
                        })
                .flatMapMany(response -> {
                    if (response != null) {
                        List<InstitutionDTO> dataList = response.getDataAsList(InstitutionDTO.class);
                        log.debug("Received {} institutions from service", dataList.size());
                        return Flux.fromIterable(dataList);
                    }
                    log.warn("No institutions data received from service");
                    return Flux.empty();
                })
                .doOnNext(institution -> log.debug("Institution: institutionId={}",
                        institution.getInstitutionId()))
                .doOnError(error -> log.error("Error fetching institutions: {}", error.getMessage()))
                .onErrorResume(error -> Flux.empty());
    }

    public Mono<ClassroomDTO> getClassroomById(String classroomId) {
        log.info("Fetching classroom by ID: {}", classroomId);
        
        // Usar getAllClassrooms y filtrar porque el endpoint individual puede tener problemas
        return getAllClassrooms()
                .filter(classroom -> {
                    String id = classroom.getClassroomId();
                    return id != null && id.equals(classroomId);
                })
                .next()
                .doOnNext(classroom -> log.info("✅ Classroom found: id={}, name={}", 
                        classroom.getClassroomId(), classroom.getDisplayName()))
                .switchIfEmpty(Mono.defer(() -> {
                    log.warn("❌ Classroom not found: {}", classroomId);
                    return Mono.empty();
                }));
    }

    public Flux<ClassroomDTO> getAllClassrooms() {
        return webClientBuilder.build()
                .get()
                .uri(institutionServiceUrl + "/api/v1/classrooms")
                .retrieve()
                .bodyToMono(
                        new org.springframework.core.ParameterizedTypeReference<pe.edu.vallegrande.vg_ms_assistance.infrastructure.dto.ApiResponse<ClassroomDTO>>() {
                        })
                .flatMapMany(response -> {
                    if (response != null) {
                        List<ClassroomDTO> dataList = response.getDataAsList(ClassroomDTO.class);
                        log.debug("Received {} classrooms from service", dataList.size());
                        return Flux.fromIterable(dataList);
                    }
                    log.warn("No classrooms data received from service");
                    return Flux.empty();
                })
                .doOnNext(classroom -> log.debug("Classroom: classroomId={}, classroomName={}",
                        classroom.getClassroomId(), classroom.getClassroomName()))
                .doOnError(error -> log.error("Error fetching classrooms: {}", error.getMessage()))
                .onErrorResume(error -> Flux.empty());
    }

    public Flux<ClassroomDTO> getClassroomsByInstitution(String institutionId) {
        return webClientBuilder.build()
                .get()
                .uri(institutionServiceUrl + "/api/v1/classrooms/institution/" + institutionId)
                .retrieve()
                .bodyToMono(
                        new org.springframework.core.ParameterizedTypeReference<pe.edu.vallegrande.vg_ms_assistance.infrastructure.dto.ApiResponse<ClassroomDTO>>() {
                        })
                .flatMapMany(response -> {
                    if (response != null) {
                        List<ClassroomDTO> dataList = response.getDataAsList(ClassroomDTO.class);
                        log.debug("Received {} classrooms from institution {}", dataList.size(),
                                institutionId);
                        return Flux.fromIterable(dataList);
                    }
                    log.warn("No classrooms data received for institution {}", institutionId);
                    return Flux.empty();
                })
                .doOnError(error -> {
                    log.warn("Error fetching classrooms by institution endpoint, will try fallback: {}",
                            error.getMessage());
                })
                .onErrorResume(error -> {
                    // Fallback: obtener todas las aulas y filtrar por institutionId
                    log.info("Using fallback: filtering all classrooms by institutionId");
                    return getAllClassrooms()
                            .filter(classroom -> {
                                String classroomInstitutionId = classroom.getInstitutionId();
                                boolean matches = classroomInstitutionId != null
                                        && classroomInstitutionId.equals(institutionId);
                                if (matches) {
                                    log.debug("Classroom {} belongs to institution {}", classroom.getId(),
                                            institutionId);
                                }
                                return matches;
                            });
                });
    }
}
