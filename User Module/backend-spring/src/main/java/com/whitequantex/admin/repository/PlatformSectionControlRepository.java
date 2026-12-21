package com.whitequantex.admin.repository;

import com.whitequantex.admin.entity.PlatformSectionControlEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PlatformSectionControlRepository extends JpaRepository<PlatformSectionControlEntity, String> {
}
