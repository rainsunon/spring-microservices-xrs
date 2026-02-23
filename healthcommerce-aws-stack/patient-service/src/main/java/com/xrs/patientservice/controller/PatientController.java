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
import java.util.List;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/patients")
@Tag(name = "Patient", description = "API for managing Patients")
public class PatientController {

  private final PatientService patientService;
  private final IdempotencyService idempotencyService;

  public PatientController(PatientService patientService, IdempotencyService idempotencyService) {
    this.patientService = patientService;
    this.idempotencyService = idempotencyService;
  }

  @GetMapping
  @Operation(summary = "Get Patients")
  @Cacheable(value = "patients", key = "'all'")
  public ResponseEntity<List<PatientResponseDTO>> getPatients() {
    List<PatientResponseDTO> patients = patientService.getPatients();
    return ResponseEntity.ok().body(patients);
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
      PatientResponseDTO patientResponseDTO = patientService.createPatient(patientRequestDTO);

      // Store response for idempotency
      if (idempotencyKey != null) {
        idempotencyService.storeResponse(idempotencyKey, patientResponseDTO);
        idempotencyService.releaseLock(idempotencyKey);
      }

      return ResponseEntity.ok().body(patientResponseDTO);
    } catch (Exception e) {
      if (idempotencyKey != null) {
        idempotencyService.releaseLock(idempotencyKey);
      }
      throw e;
    }
  }

  @PutMapping("/{id}")
  @Operation(summary = "Update a new Patient")
  @CacheEvict(value = "patients", allEntries = true)
  public ResponseEntity<PatientResponseDTO> updatePatient(@PathVariable UUID id,
      @Validated({Default.class}) @RequestBody PatientRequestDTO patientRequestDTO) {

    PatientResponseDTO patientResponseDTO = patientService.updatePatient(id,
        patientRequestDTO);

    return ResponseEntity.ok().body(patientResponseDTO);
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Delete a Patient")
  @CacheEvict(value = "patients", allEntries = true)
  public ResponseEntity<Void> deletePatient(@PathVariable UUID id) {
    patientService.deletePatient(id);
    return ResponseEntity.noContent().build();
  }
}
