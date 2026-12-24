-- SlotFlow core schema (MySQL 8.0)
-- Aligned with DESIGN.md section 7

CREATE DATABASE IF NOT EXISTS slotflow
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE slotflow;

CREATE TABLE IF NOT EXISTS event (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    title         VARCHAR(128) NOT NULL,
    total_slots   INT          NOT NULL,
    remaining     INT          NOT NULL,
    pending_slots INT          NOT NULL DEFAULT 0,
    next_seq      INT          NOT NULL DEFAULT 1,
    open_time     DATETIME     NOT NULL,
    start_time    DATETIME     NOT NULL,
    status        VARCHAR(32)  NOT NULL COMMENT 'DRAFT / OPEN / CLOSED',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_event_status_open_time (status, open_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS student (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    student_no    VARCHAR(32)  NOT NULL,
    name          VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(128) NOT NULL,
    role          VARCHAR(16)  NOT NULL DEFAULT 'STUDENT' COMMENT 'STUDENT / ADMIN',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_student_no (student_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS enrollment (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    event_id    BIGINT      NOT NULL,
    student_id  BIGINT      NOT NULL,
    status      VARCHAR(32) NOT NULL COMMENT 'ENROLLED / PENDING_CHECKIN / CHECKED_IN / NO_SHOW / CANCELLED',
    retry_count INT         NOT NULL DEFAULT 0,
    version     INT         NOT NULL DEFAULT 0,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_enrollment_event_student (event_id, student_id),
    KEY idx_enrollment_event_status (event_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS enrollment_history (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    enrollment_id BIGINT       NOT NULL,
    from_status   VARCHAR(32)  NOT NULL,
    to_status     VARCHAR(32)  NOT NULL,
    reason        VARCHAR(255) DEFAULT NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_history_enrollment_id (enrollment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS waitlist (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    event_id    BIGINT      NOT NULL,
    student_id  BIGINT      NOT NULL,
    seq         INT         NOT NULL,
    status      VARCHAR(32) NOT NULL COMMENT 'WAITING / NOTIFIED / CONFIRMED / EXPIRED / CANCELLED',
    notified_at DATETIME    DEFAULT NULL,
    deadline    DATETIME    DEFAULT NULL,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_waitlist_event_student (event_id, student_id),
    UNIQUE KEY uk_waitlist_event_seq (event_id, seq),
    KEY idx_waitlist_event_status_seq (event_id, status, seq)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS release_event (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    event_id     BIGINT      NOT NULL,
    source       VARCHAR(32) NOT NULL COMMENT 'CANCEL / NO_SHOW / EXPIRED',
    status       VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / PROCESSED',
    created_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at DATETIME    DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_release_status_created_at (status, created_at),
    KEY idx_release_event_status (event_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS admin_idempotency (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    idem_key          VARCHAR(128) NOT NULL,
    response_snapshot TEXT         NOT NULL,
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_admin_idem_key (idem_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
