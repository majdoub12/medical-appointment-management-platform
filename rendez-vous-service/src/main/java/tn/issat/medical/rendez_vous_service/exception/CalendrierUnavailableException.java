package tn.issat.medical.rendez_vous_service.exception;

public class CalendrierUnavailableException extends RuntimeException {
    public CalendrierUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public CalendrierUnavailableException(String message) {
        super(message);
    }
}
