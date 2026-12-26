ALTER TABLE billable_metrics
    ADD COLUMN type varchar(20) NOT NULL DEFAULT 'FIXED';

UPDATE billable_metrics bm
SET type = COALESCE(
        (SELECT c.charge_model
           FROM charges c
          WHERE c.billable_metric_id = bm.id
          ORDER BY c.created_at ASC
          LIMIT 1),
        'FIXED'
    );

ALTER TABLE billable_metrics
    ADD CONSTRAINT ck_billable_metrics_type
        CHECK (type IN ('FIXED', 'BINARY', 'VOLUME_BASED'));
