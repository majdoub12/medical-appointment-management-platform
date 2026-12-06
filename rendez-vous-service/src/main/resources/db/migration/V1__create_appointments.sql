CREATE TABLE appointments (
    id            UUID PRIMARY KEY,
    patient_id    UUID         NOT NULL,
    patient_email VARCHAR(255) NOT NULL,
    patient_name  VARCHAR(255) NOT NULL,
    doctor_id     UUID         NOT NULL,
    doctor_name   VARCHAR(255) NOT NULL,
    slot_id       UUID         NOT NULL,
    start_time    TIMESTAMPTZ  NOT NULL,
    end_time      TIMESTAMPTZ  NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    cancelled_at  TIMESTAMPTZ,

    CONSTRAINT chk_appt_times  CHECK (end_time > start_time),
    CONSTRAINT chk_appt_status CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    CONSTRAINT chk_appt_cancelled_at
        CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL))
);

CREATE UNIQUE INDEX uq_one_confirmed_per_slot
    ON appointments (slot_id) WHERE status = 'CONFIRMED';

CREATE INDEX idx_appt_patient ON appointments (patient_id, start_time DESC);
CREATE INDEX idx_appt_doctor  ON appointments (doctor_id, start_time DESC);
