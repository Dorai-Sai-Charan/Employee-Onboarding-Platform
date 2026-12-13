package com.eop.employee.exception;

/**
 * Thrown when a downstream service call has no safe fallback (e.g.
 * AuthServiceClient.createNewHire failing - there's no sane way to
 * "pretend" a login account was created). Mapped to HTTP 503.
 */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }

}
