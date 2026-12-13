package com.eop.workflow.repository;

import java.util.List;
import com.eop.workflow.entity.OnboardingTask;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OnboardingTaskRepository extends JpaRepository<OnboardingTask, Long> {

    List<OnboardingTask> findByEmployeeId(Long employeeId);

}
