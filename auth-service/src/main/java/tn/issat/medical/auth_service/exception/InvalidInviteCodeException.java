package tn.issat.medical.auth_service.exception;

public class InvalidInviteCodeException extends RuntimeException {
    public InvalidInviteCodeException() {
        super("Invalid invitation code");
    }
}
