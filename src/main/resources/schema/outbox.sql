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

