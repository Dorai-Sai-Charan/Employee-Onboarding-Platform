package com.eop.workflow.repository;

import java.util.List;
import com.eop.workflow.entity.ApprovalItem;
import com.eop.workflow.entity.ApprovalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalItemRepository extends JpaRepository<ApprovalItem, Long> {

    List<ApprovalItem> findByEmployeeId(Long employeeId);

    List<ApprovalItem> findByManagerUserId(Long managerUserId);

    List<ApprovalItem> findByManagerUserIdAndStatus(Long managerUserId, ApprovalStatus status);

}
