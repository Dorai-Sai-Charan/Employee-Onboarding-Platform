package com.eop.workflow.service;

import java.util.Optional;
import com.eop.workflow.dto.TaskCreateRequest;
import com.eop.workflow.dto.TaskResponse;
import com.eop.workflow.dto.TaskStatusUpdateRequest;
import com.eop.workflow.entity.OnboardingTask;
import com.eop.workflow.entity.Role;
import com.eop.workflow.entity.TaskStatus;
import com.eop.workflow.exception.AccessDeniedBusinessException;
import com.eop.workflow.exception.ResourceNotFoundException;
import com.eop.workflow.feign.EmployeeRef;
import com.eop.workflow.feign.EmployeeServiceClient;
import com.eop.workflow.kafka.WorkflowEventProducer;
import com.eop.workflow.repository.OnboardingTaskRepository;
import com.eop.workflow.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private OnboardingTaskRepository taskRepository;
    @Mock
    private EmployeeServiceClient employeeServiceClient;
    @Mock
    private WorkflowEventProducer eventProducer;
    @Mock
    private CompletionPercentageService completionPercentageService;

    @InjectMocks
    private TaskService taskService;

    private static final Long EMPLOYEE_ID = 1L;

    @BeforeEach
    void setUp() {
        lenient().when(employeeServiceClient.getEmployeeById(EMPLOYEE_ID)).thenReturn(sampleEmployeeRef());
        lenient().when(taskRepository.save(any(OnboardingTask.class))).thenAnswer(inv -> {
            OnboardingTask t = inv.getArgument(0);
            if (t.getTaskId() == null) {
                t.setTaskId(50L);
            }
            return t;
        });
    }

    @Test
    void createTask_forExistingEmployee_isSavedAsPending() {
        TaskCreateRequest request = new TaskCreateRequest();
        request.setTaskName("Submit ID proof");
        request.setOwnerRole(Role.NEW_HIRE);

        AuthenticatedUser hrActor = new AuthenticatedUser(1L, "admin@eop.local", "HR_ADMIN", null);

        TaskResponse response = taskService.createTask(EMPLOYEE_ID, request, hrActor);

        assertThat(response.getTaskName()).isEqualTo("Submit ID proof");
        assertThat(response.getStatus()).isEqualTo(TaskStatus.PENDING);
        assertThat(response.getOwnerRole()).isEqualTo(Role.NEW_HIRE);
    }

    @Test
    void updateStatus_byNewHireWhoOwnsTheTask_succeeds() {
        OnboardingTask task = taskOwnedBy(Role.NEW_HIRE);
        when(taskRepository.findById(50L)).thenReturn(Optional.of(task));

        AuthenticatedUser newHireActor = new AuthenticatedUser(10L, "raj@eop.local", "NEW_HIRE", EMPLOYEE_ID);
        TaskStatusUpdateRequest request = new TaskStatusUpdateRequest();
        request.setStatus(TaskStatus.COMPLETED);

        TaskResponse response = taskService.updateStatus(50L, request, newHireActor);

        assertThat(response.getStatus()).isEqualTo(TaskStatus.COMPLETED);
        assertThat(response.getCompletedDate()).isNotNull();
    }

    @Test
    void updateStatus_byNewHireForSomeoneElsesTask_throwsAccessDenied() {
        OnboardingTask task = taskOwnedBy(Role.NEW_HIRE);
        when(taskRepository.findById(50L)).thenReturn(Optional.of(task));

        // employeeId=2 does not match the task's employee (employeeId=1)
        AuthenticatedUser otherNewHire = new AuthenticatedUser(11L, "someone-else@eop.local", "NEW_HIRE", 2L);
        TaskStatusUpdateRequest request = new TaskStatusUpdateRequest();
        request.setStatus(TaskStatus.COMPLETED);

        assertThatThrownBy(() -> taskService.updateStatus(50L, request, otherNewHire))
                .isInstanceOf(AccessDeniedBusinessException.class);
    }

    @Test
    void updateStatus_byManagerOnNewHireOwnedTask_throwsAccessDenied() {
        OnboardingTask task = taskOwnedBy(Role.NEW_HIRE);
        when(taskRepository.findById(50L)).thenReturn(Optional.of(task));

        AuthenticatedUser managerActor = new AuthenticatedUser(5L, "manager@eop.local", "MANAGER", null);
        TaskStatusUpdateRequest request = new TaskStatusUpdateRequest();
        request.setStatus(TaskStatus.COMPLETED);

        assertThatThrownBy(() -> taskService.updateStatus(50L, request, managerActor))
                .isInstanceOf(AccessDeniedBusinessException.class);
    }

    @Test
    void updateStatus_byHrAdmin_isAllowedRegardlessOfOwnerRole() {
        OnboardingTask task = taskOwnedBy(Role.NEW_HIRE);
        when(taskRepository.findById(50L)).thenReturn(Optional.of(task));

        AuthenticatedUser hrActor = new AuthenticatedUser(1L, "admin@eop.local", "HR_ADMIN", null);
        TaskStatusUpdateRequest request = new TaskStatusUpdateRequest();
        request.setStatus(TaskStatus.IN_PROGRESS);

        TaskResponse response = taskService.updateStatus(50L, request, hrActor);

        assertThat(response.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    void updateStatus_taskDoesNotExist_throwsResourceNotFound() {
        when(taskRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> taskService.updateStatus(999L, new TaskStatusUpdateRequest(),
                new AuthenticatedUser(1L, "admin@eop.local", "HR_ADMIN", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private OnboardingTask taskOwnedBy(Role ownerRole) {
        OnboardingTask task = new OnboardingTask();
        task.setTaskId(50L);
        task.setTaskName("Submit ID proof");
        task.setOwnerRole(ownerRole);
        task.setStatus(TaskStatus.PENDING);
        task.setEmployeeId(EMPLOYEE_ID);
        return task;
    }

    private EmployeeRef sampleEmployeeRef() {
        return new EmployeeRef(EMPLOYEE_ID, "Raj Kumar", "raj@eop.local", "Engineering",
                5L, "manager@eop.local", "NOT_STARTED", 0, 100, 100, 100);
    }

}
