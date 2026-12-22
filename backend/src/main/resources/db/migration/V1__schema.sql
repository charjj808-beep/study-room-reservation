CREATE TABLE user_account (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(64) NOT NULL,
    role VARCHAR(16) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_username UNIQUE (username),
    CHECK (role IN ('STUDENT', 'ADMIN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE study_room (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    room_code VARCHAR(32) NOT NULL,
    name VARCHAR(80) NOT NULL,
    location VARCHAR(120) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_room_code UNIQUE (room_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE seat (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    seat_code VARCHAR(32) NOT NULL,
    row_no INT NOT NULL,
    column_no INT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_seat_room FOREIGN KEY (room_id) REFERENCES study_room (id),
    CONSTRAINT uq_seat_code UNIQUE (room_id, seat_code),
    CONSTRAINT uq_seat_position UNIQUE (room_id, row_no, column_no),
    CHECK (row_no BETWEEN 1 AND 20 AND column_no BETWEEN 1 AND 20)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE time_slot (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    label VARCHAR(32) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    CONSTRAINT uq_time_slot UNIQUE (start_time, end_time),
    CHECK (start_time < end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE room_open_slot (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    service_date DATE NOT NULL,
    slot_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    CONSTRAINT fk_open_slot_room FOREIGN KEY (room_id) REFERENCES study_room (id),
    CONSTRAINT fk_open_slot_time FOREIGN KEY (slot_id) REFERENCES time_slot (id),
    CONSTRAINT uq_room_open_slot UNIQUE (room_id, service_date, slot_id),
    INDEX ix_open_slot_date (service_date, room_id),
    CHECK (status IN ('OPEN', 'CLOSED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE reservation (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    seat_id BIGINT NOT NULL,
    open_slot_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    check_in_opens_at DATETIME(6) NOT NULL,
    check_in_deadline DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    checked_in_at DATETIME(6),
    cancelled_at DATETIME(6),
    expired_at DATETIME(6),
    completed_at DATETIME(6),
    CONSTRAINT fk_reservation_user FOREIGN KEY (user_id) REFERENCES user_account (id),
    CONSTRAINT fk_reservation_seat FOREIGN KEY (seat_id) REFERENCES seat (id),
    CONSTRAINT fk_reservation_open_slot FOREIGN KEY (open_slot_id) REFERENCES room_open_slot (id),
    INDEX ix_reservation_deadline (status, check_in_deadline),
    INDEX ix_reservation_ends (status, ends_at),
    INDEX ix_reservation_user_created (user_id, created_at),
    CHECK (status IN ('PENDING', 'CHECKED_IN', 'CANCELLED', 'EXPIRED', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE seat_occupancy (
    reservation_id BIGINT NOT NULL PRIMARY KEY,
    seat_id BIGINT NOT NULL,
    open_slot_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    service_date DATE NOT NULL,
    slot_id BIGINT NOT NULL,
    CONSTRAINT fk_occupancy_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT fk_occupancy_seat FOREIGN KEY (seat_id) REFERENCES seat (id),
    CONSTRAINT fk_occupancy_open_slot FOREIGN KEY (open_slot_id) REFERENCES room_open_slot (id),
    CONSTRAINT fk_occupancy_user FOREIGN KEY (user_id) REFERENCES user_account (id),
    CONSTRAINT fk_occupancy_time_slot FOREIGN KEY (slot_id) REFERENCES time_slot (id),
    CONSTRAINT uq_occupancy_seat UNIQUE (seat_id, open_slot_id),
    CONSTRAINT uq_occupancy_student UNIQUE (user_id, service_date, slot_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
