package com.whitequantex.auth.repository;

import com.whitequantex.auth.entity.OtpVerificationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OtpVerificationRepository extends JpaRepository<OtpVerificationEntity, Long> {
    Optional<OtpVerificationEntity> findTopByEmailAndVerifiedFalseOrderByCreatedAtDesc(String email);
    Optional<OtpVerificationEntity> findTopByEmailAndPurposeAndVerifiedTrueOrderByCreatedAtDesc(String email, String purpose);
}
