ALTER TABLE memberships
    ALTER COLUMN charge TYPE numeric(19, 6)
    USING charge::numeric(19, 6);
