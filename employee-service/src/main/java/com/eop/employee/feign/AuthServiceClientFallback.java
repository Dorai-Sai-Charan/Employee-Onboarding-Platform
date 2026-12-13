package com.eop.employee.feign;

import java.util.List;
import java.util.Map;
import com.eop.employee.exception.ServiceUnavailableException;
import org.springframework.stereotype.Component;

@Component
public class AuthServiceClientFallback implements AuthServiceClient {

    @Override
    public UserRef getUserById(Long userId) {
        return new UserRef(userId, "unknown@example.com", "NEW_HIRE");
    }

    @Override
    public List<UserRef> listByRole(String role) {
        return List.of();
    }

    @Override
    public NewHireResult createNewHire(Map<String, String> body) {
        // No safe fallback for "couldn't create the login account" - the
        // employee create must fail loudly, not silently succeed with a
        // broken/unlinked employee record.
        throw new ServiceUnavailableException("Auth service unavailable - cannot create new-hire login account");
    }

}
