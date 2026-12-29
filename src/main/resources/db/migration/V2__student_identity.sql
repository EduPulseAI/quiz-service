-- A student is the issuer and subject of their token. Email is kept for display and never identifies anyone,
-- so two students may share one.
ALTER TABLE students ADD COLUMN idp_issuer varchar(255);
ALTER TABLE students ADD COLUMN idp_subject varchar(255);
ALTER TABLE students ADD CONSTRAINT uc_students_identity UNIQUE (idp_issuer, idp_subject);

ALTER TABLE students DROP CONSTRAINT IF EXISTS uke2rndfrsx22acpq2ty1caeuyw;
ALTER TABLE students ALTER COLUMN email DROP NOT NULL;

-- Never used. Dropped with the other old columns in phase 4.
ALTER TABLE students ALTER COLUMN pwd_hash DROP NOT NULL;
