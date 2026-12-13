package com.eop.workflow.feign;

import java.util.List;
import java.util.Map;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * CONTRACTS.md §4.1. Only getUserById/listByRole are actually called from this
 * service today (ReminderScheduler's IT-notify loop uses listByRole; getUserById
 * is kept for parity since employee-service and workflow-service declare the
 * same method signatures per the contract, and is available for any future
 * manager/user lookup need). createNewHire is never invoked here - workflow-
 * service never creates users - but is declared for the same contract-parity
 * reason.
 */
@FeignClient(name = "auth-service", path = "/internal/users",
        fallback = AuthServiceClientFallback.class, configuration = InternalFeignConfig.class)
public interface AuthServiceClient {

    @GetMapping("/{userId}")
    UserRef getUserById(@PathVariable("userId") Long userId);

    @GetMapping
    List<UserRef> listByRole(@RequestParam("role") String role);

    @PostMapping("/new-hire")
    NewHireResult createNewHire(@RequestBody Map<String, String> body);

}
