package com.policyparse.repo;

import com.policyparse.domain.Policy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PolicyRepository extends JpaRepository<Policy, Long> {
    List<Policy> findByOwnerIdOrderByCreatedAtDesc(Long ownerId);
    List<Policy> findByIdInAndOwnerId(List<Long> ids, Long ownerId);
}
