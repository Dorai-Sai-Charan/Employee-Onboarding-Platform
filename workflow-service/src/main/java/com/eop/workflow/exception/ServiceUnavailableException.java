package com.eop.workflow.exception;

/**
 * Thrown by AuthServiceClientFallback.createNewHire - not actually invoked by
 * workflow-service (it never creates users), kept only because CONTRACTS.md §4.1
 * specifies employee-service and workflow-service each declare the SAME Feign
 * method signatures for auth-service's internal contract.
 */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }

}
