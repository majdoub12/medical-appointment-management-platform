CREATE TABLE availability_slots (
    id          UUID PRIMARY KEY,
    doctor_id   UUID         NOT NULL,
    doctor_name VARCHAR(255) NOT NULL,
    start_time  TIMESTAMPTZ  NOT NULL,
    end_time    TIMESTAMPTZ  NOT NULL,
    status      VARCHAR(20)  NOT NULL,

    CONSTRAINT chk_slot_times  CHECK (end_time > start_time),
    CONSTRAINT chk_slot_status CHECK (status IN ('AVAILABLE', 'BOOKED')),
    CONSTRAINT uq_slot_doctor_start UNIQUE (doctor_id, start_time),
    CONSTRAINT no_overlap_per_doctor
        EXCLUDE USING gist (doctor_id WITH =, tstzrange(start_time, end_time) WITH &&)
);
