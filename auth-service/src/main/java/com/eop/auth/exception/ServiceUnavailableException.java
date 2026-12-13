package com.eop.auth.exception;

/** Not currently thrown by auth-service itself (it calls nothing external) -
 *  included per the plan's suggestion so a consistent 503 shape is available
 *  if a future dependency (e.g. an outbound Feign client) needs one. */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }

}
