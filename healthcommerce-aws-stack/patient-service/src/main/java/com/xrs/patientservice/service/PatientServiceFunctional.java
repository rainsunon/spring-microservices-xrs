package com.xrs.patientservice.service;

import com.xrs.patientservice.dto.PatientRequestDTO;
import com.xrs.patientservice.dto.PatientResponseDTO;
import com.xrs.patientservice.exception.EmailAlreadyExistsException;
import com.xrs.patientservice.exception.PatientNotFoundException;
import com.xrs.patientservice.grpc.BillingServiceGrpcClient;
import com.xrs.patientservice.kafka.KafkaProducer;
import com.xrs.patientservice.mapper.PatientMapper;
import com.xrs.patientservice.model.Patient;
import com.xrs.patientservice.repository.PatientRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Functional Programming implementation of PatientService
 * Uses Optional, Streams, and functional composition
 */
@Service
public class PatientServiceFunctional {

  private final PatientRepository patientRepository;
  private final BillingServiceGrpcClient billingServiceGrpcClient;
  private final KafkaProducer kafkaProducer;

  public PatientServiceFunctional(PatientRepository patientRepository,
                                  BillingServiceGrpcClient billingServiceGrpcClient,
                                  KafkaProducer kafkaProducer) {
    this.patientRepository = patientRepository;
    this.billingServiceGrpcClient = billingServiceGrpcClient;
    this.kafkaProducer = kafkaProducer;
  }

  /**
   * Get all patients
   * Functional approach: Stream-based transformation
   */
  public List<PatientResponseDTO> getPatients() {
    return patientRepository.findAll()
        .stream()
        .map(PatientMapper::toDTO)
        .toList();
  }

  /**
   * Create a new patient
   * Functional approach: Optional-based validation and composition
   */
  public PatientResponseDTO createPatient(PatientRequestDTO patientRequestDTO) {
    // Validate email doesn't exist
    if (patientRepository.existsByEmail(patientRequestDTO.getEmail())) {
      throw new EmailAlreadyExistsException(
          "A patient with this email already exists: " + patientRequestDTO.getEmail());
    }

    // Create and save patient
    Patient patient = patientRepository.save(PatientMapper.toModel(patientRequestDTO));

    // Execute side effects
    billingServiceGrpcClient.createBillingAccount(
        patient.getId().toString(),
        patient.getName(),
        patient.getEmail()
    );
    kafkaProducer.sendEvent(patient);

    return PatientMapper.toDTO(patient);
  }

  /**
   * Update a patient
   * Functional approach: Optional-based null-safety and composition
   */
  public PatientResponseDTO updatePatient(UUID id, PatientRequestDTO patientRequestDTO) {
    Patient patient = patientRepository.findById(id)
        .orElseThrow(() -> new PatientNotFoundException("Patient not found with ID: " + id));

    // Validate email for update
    if (patientRepository.existsByEmailAndIdNot(patientRequestDTO.getEmail(), id)) {
      throw new EmailAlreadyExistsException(
          "A patient with this email already exists: " + patientRequestDTO.getEmail());
    }

    // Update patient data
    patient.setName(patientRequestDTO.getName());
    patient.setAddress(patientRequestDTO.getAddress());
    patient.setEmail(patientRequestDTO.getEmail());
    patient.setDateOfBirth(LocalDate.parse(patientRequestDTO.getDateOfBirth()));

    return PatientMapper.toDTO(patientRepository.save(patient));
  }

  /**
   * Delete a patient
   * Functional approach: Optional-based deletion
   */
  public void deletePatient(UUID id) {
    patientRepository.findById(id)
        .ifPresentOrElse(
            patient -> patientRepository.deleteById(id),
            () -> {
              throw new PatientNotFoundException("Patient not found with ID: " + id);
            }
        );
  }

  /**
   * Get patients by name using functional filtering
   * Stream-based approach
   */
  public List<PatientResponseDTO> searchByName(String namePattern) {
    return patientRepository.findAll()
        .stream()
        .filter(patient -> patient.getName().toLowerCase()
            .contains(namePattern.toLowerCase()))
        .map(PatientMapper::toDTO)
        .toList();
  }

  /**
   * Update multiple patients with side effects
   * Higher-order function demonstrating composition
   */
  public List<PatientResponseDTO> updateMultiplePatients(
      List<UUID> ids,
      UnaryOperator<Patient> updateFunction) {

    return ids.stream()
        .flatMap(id -> patientRepository.findById(id).stream())
        .map(updateFunction)
        .map(patientRepository::save)
        .map(PatientMapper::toDTO)
        .toList();
  }
}

