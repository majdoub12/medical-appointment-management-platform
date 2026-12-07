package tn.issat.medical.rendez_vous_service.exception;

public class AppointmentNotCancellableException extends RuntimeException {
    public AppointmentNotCancellableException(String message) {
        super(message);
    }
}
