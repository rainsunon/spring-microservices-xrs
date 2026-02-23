package com.xrs.patientservice.controller;

import com.xrs.patientservice.dto.PatientRequestDTO;
import com.xrs.patientservice.dto.PatientResponseDTO;
import com.xrs.patientservice.dto.validators.CreatePatientValidationGroup;
import com.xrs.patientservice.idempotency.Idempotent;
import com.xrs.patientservice.idempotency.IdempotencyService;
import com.xrs.patientservice.service.PatientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.groups.Default;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Functional Programming implementation of PatientController
 * Uses Optional, Functional Interfaces, and Streams
 */
@RestController
@RequestMapping("/patients")
@Tag(name = "Patient", description = "API for managing Patients")
public class PatientControllerFunctional {

  private final PatientService patientService;
  private final IdempotencyService idempotencyService;

  public PatientControllerFunctional(PatientService patientService,
                                     IdempotencyService idempotencyService) {
    this.patientService = patientService;
    this.idempotencyService = idempotencyService;
  }

  /**
   * Release idempotency lock for a given key
   */
  private void releaseLock(String key) {
    Optional.ofNullable(key).ifPresent(this.idempotencyService::releaseLock);
  }

  @GetMapping
  @Operation(summary = "Get Patients")
  @Cacheable(value = "patients", key = "'all'")
  public ResponseEntity<List<PatientResponseDTO>> getPatients() {
    return Optional.of(patientService.getPatients())
        .filter(patients -> !patients.isEmpty())
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.ok(List.of()));
  }

  @PostMapping
  @Operation(summary = "Create a new Patient")
  @Idempotent
  @CacheEvict(value = "patients", allEntries = true)
  public ResponseEntity<PatientResponseDTO> createPatient(
      @Validated({Default.class, CreatePatientValidationGroup.class})
      @RequestBody PatientRequestDTO patientRequestDTO,
      HttpServletRequest httpRequest) {

    String idempotencyKey = (String) httpRequest.getAttribute("idempotencyKey");

    try {
      return Optional.of(patientRequestDTO)
          .map(patientService::createPatient)
          .map(dto -> {
            // Store response for idempotency
            Optional.ofNullable(idempotencyKey)
                .ifPresent(key -> this.idempotencyService.storeResponse(key, dto));
            return ResponseEntity.ok(dto);
          })
          .orElseThrow(() -> new IllegalStateException("Failed to create patient"));
    } catch (Exception e) {
      releaseLock(idempotencyKey);
      return ResponseEntity.badRequest().body(null);
    }
  }

  @PutMapping("/{id}")
  @Operation(summary = "Update a Patient")
  @CacheEvict(value = "patients", allEntries = true)
  public ResponseEntity<PatientResponseDTO> updatePatient(
      @PathVariable UUID id,
      @Validated({Default.class})
      @RequestBody PatientRequestDTO patientRequestDTO) {

    try {
      return Optional.of(id)
          .flatMap(patientId -> Optional.of(patientService.updatePatient(patientId, patientRequestDTO)))
          .map(ResponseEntity::ok)
          .orElseThrow(() -> new IllegalStateException("Failed to update patient"));
    } catch (Exception e) {
      return ResponseEntity.badRequest().body(null);
    }
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Delete a Patient")
  @CacheEvict(value = "patients", allEntries = true)
  public ResponseEntity<Void> deletePatient(@PathVariable UUID id) {
    try {
      Optional.of(id)
          .ifPresentOrElse(
              patientService::deletePatient,
              () -> {
                throw new IllegalArgumentException("Invalid patient ID");
              }
          );
      return ResponseEntity.noContent().build();
    } catch (Exception e) {
      return ResponseEntity.badRequest().build();
    }
  }

  /**
   * Functional endpoint to search patients by name
   */
  @GetMapping("/search")
  public ResponseEntity<List<PatientResponseDTO>> searchPatients(
      @RequestParam(required = false) String name) {

    return Optional.ofNullable(name)
        .filter(n -> !n.isBlank())
        .map(n -> patientService.getPatients().stream()
            .filter(p -> p.getName().toLowerCase().contains(n.toLowerCase()))
            .toList())
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.ok(List.of()));
  }

  /**
   * Batch operation using functional composition
   */
  @GetMapping("/batch/{ids}")
  public ResponseEntity<List<PatientResponseDTO>> getPatientsByIds(
      @PathVariable List<UUID> ids) {

    Set<UUID> idSet = new HashSet<>(ids);

    return ResponseEntity.ok(
        patientService.getPatients()
            .stream()
            .filter(p -> idSet.contains(p.getId()))
            .toList()
    );
  }
}

