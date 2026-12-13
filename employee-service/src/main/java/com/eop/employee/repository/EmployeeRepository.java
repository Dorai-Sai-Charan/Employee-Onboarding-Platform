package com.eop.employee.repository;

import java.util.List;
import java.util.Optional;
import com.eop.employee.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    List<Employee> findByManagerUserId(Long managerUserId);

    Optional<Employee> findByUserId(Long userId);

}
