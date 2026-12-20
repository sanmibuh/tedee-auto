-- liquibase formatted sql

-- changeset davidbelmezvicente:1797786744149-1 splitStatements:false
CREATE TABLE outbox_pending
(
  event_id       UUID         NOT NULL,
  aggregate_id   VARCHAR(255) NOT NULL,
  aggregate_type VARCHAR(255) NOT NULL,
  event_type     VARCHAR(255) NOT NULL,
  payload        JSON         NOT NULL,
  CONSTRAINT outbox_pendingPK PRIMARY KEY (event_id)
);

-- changeset davidbelmezvicente:GH391-outbox-sequence-1 splitStatements:false
CREATE TABLE outbox_sequence
(
  aggregate_type VARCHAR(255) NOT NULL,
  aggregate_id   VARCHAR(255) NOT NULL,
  last_position  BIGINT       NOT NULL,
  CONSTRAINT outbox_sequencePK PRIMARY KEY (aggregate_type, aggregate_id),
  CONSTRAINT outbox_sequence_positive CHECK (last_position > 0)
);

-- changeset davidbelmezvicente:GH391-outbox-position-1 splitStatements:false
ALTER TABLE outbox_pending
  ADD aggregate_position BIGINT NOT NULL;

-- changeset davidbelmezvicente:GH391-outbox-position-2 splitStatements:false
ALTER TABLE outbox_pending
  ADD CONSTRAINT outbox_pending_position_positive CHECK (aggregate_position > 0);

-- changeset davidbelmezvicente:GH391-outbox-position-3 splitStatements:false
CREATE UNIQUE INDEX outbox_pending_aggregate_position ON outbox_pending (aggregate_type, aggregate_id, aggregate_position);

-- changeset davidbelmezvicente:GH391-outbox-archive-1 splitStatements:false
CREATE TABLE outbox_archive
(
  event_id           UUID         NOT NULL,
  aggregate_id       VARCHAR(255) NOT NULL,
  aggregate_type     VARCHAR(255) NOT NULL,
  aggregate_position BIGINT       NOT NULL,
  event_type         VARCHAR(255) NOT NULL,
  payload            JSON         NOT NULL,
  CONSTRAINT outbox_archivePK PRIMARY KEY (event_id),
  CONSTRAINT outbox_archive_position_positive CHECK (aggregate_position > 0)
);

-- changeset davidbelmezvicente:GH391-outbox-archive-2 splitStatements:false
CREATE UNIQUE INDEX outbox_archive_aggregate_position ON outbox_archive (aggregate_type, aggregate_id, aggregate_position);

