UPDATE billable_metrics
SET code = upper(code)
WHERE code <> upper(code);

UPDATE memberships
SET meta = COALESCE(
        (SELECT jsonb_object_agg(upper(entries.key), entries.value)
           FROM jsonb_each(memberships.meta) entries),
        '{}'::jsonb
    ),
    usage = COALESCE(
        (SELECT jsonb_object_agg(upper(entries.key), entries.value)
           FROM jsonb_each(memberships.usage) entries),
        '{}'::jsonb
    )
WHERE EXISTS (
        SELECT 1
          FROM jsonb_object_keys(memberships.meta) key
         WHERE key <> upper(key)
    )
   OR EXISTS (
        SELECT 1
          FROM jsonb_object_keys(memberships.usage) key
         WHERE key <> upper(key)
    );

ALTER TABLE usage_events DROP COLUMN IF EXISTS units_used;

ALTER TABLE billable_metrics
    ADD CONSTRAINT ck_billable_metrics_code_upper CHECK (code = upper(code));
