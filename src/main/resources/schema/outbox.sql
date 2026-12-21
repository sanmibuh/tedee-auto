-- liquibase formatted sql

-- changeset davidbelmezvicente:GH391-outbox-schema-1 splitStatements:true
CREATE TABLE outbox_pending
(
  event_id           UUID                     NOT NULL,
  aggregate_id       VARCHAR(255)             NOT NULL,
  aggregate_type     VARCHAR(255)             NOT NULL,
  aggregate_position BIGINT                   NOT NULL,
  event_type         VARCHAR(255)             NOT NULL,
  payload            JSON                     NOT NULL,
  created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
  attempt_count      INTEGER DEFAULT 0        NOT NULL,
  last_attempt_at    TIMESTAMP WITH TIME ZONE,
  next_attempt_at    TIMESTAMP WITH TIME ZONE,
  last_error         VARCHAR(1024),
  CONSTRAINT outbox_pendingPK PRIMARY KEY (event_id),
  CONSTRAINT outbox_pending_position_positive CHECK (aggregate_position > 0),
  CONSTRAINT outbox_pending_attempt_count_nonnegative CHECK (attempt_count >= 0)
);

-- changeset davidbelmezvicente:GH391-outbox-schema-2 splitStatements:true
CREATE UNIQUE INDEX outbox_pending_aggregate_position ON outbox_pending (aggregate_type, aggregate_id, aggregate_position);

-- changeset davidbelmezvicente:GH391-outbox-schema-3 splitStatements:true
CREATE TABLE outbox_sequence
(
  aggregate_type VARCHAR(255) NOT NULL,
  aggregate_id   VARCHAR(255) NOT NULL,
  last_position  BIGINT       NOT NULL,
  CONSTRAINT outbox_sequencePK PRIMARY KEY (aggregate_type, aggregate_id),
  CONSTRAINT outbox_sequence_positive CHECK (last_position > 0)
);

-- changeset davidbelmezvicente:GH391-outbox-schema-4 splitStatements:true
CREATE TABLE outbox_archive
(
  event_id           UUID                     NOT NULL,
  aggregate_id       VARCHAR(255)             NOT NULL,
  aggregate_type     VARCHAR(255)             NOT NULL,
  aggregate_position BIGINT                   NOT NULL,
  event_type         VARCHAR(255)             NOT NULL,
  payload            JSON                     NOT NULL,
  created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
  archived_at        TIMESTAMP WITH TIME ZONE NOT NULL,
  attempt_count      INTEGER                  NOT NULL,
  last_attempt_at    TIMESTAMP WITH TIME ZONE,
  last_error         VARCHAR(1024),
  CONSTRAINT outbox_archivePK PRIMARY KEY (event_id),
  CONSTRAINT outbox_archive_position_positive CHECK (aggregate_position > 0),
  CONSTRAINT outbox_archive_attempt_count_nonnegative CHECK (attempt_count >= 0)
);

-- changeset davidbelmezvicente:GH391-outbox-schema-5 splitStatements:true
CREATE UNIQUE INDEX outbox_archive_aggregate_position ON outbox_archive (aggregate_type, aggregate_id, aggregate_position);


-- changeset davidbelmezvicente:GH388-outbox-lock-1 splitStatements:true
CREATE TABLE outbox_lock
(
  name       VARCHAR(255)             NOT NULL,
  lock_until TIMESTAMP(3) WITH TIME ZONE NOT NULL,
  locked_at  TIMESTAMP(3) WITH TIME ZONE NOT NULL,
  locked_by  VARCHAR(255)             NOT NULL,
  CONSTRAINT outbox_lockPK PRIMARY KEY (name)
);
