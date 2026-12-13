package com.eop.workflow.repository;

import java.util.List;
import com.eop.workflow.entity.AccessRequest;
import com.eop.workflow.entity.AccessStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccessRequestRepository extends JpaRepository<AccessRequest, Long> {

    List<AccessRequest> findByEmployeeId(Long employeeId);

    List<AccessRequest> findByStatus(AccessStatus status);

}
