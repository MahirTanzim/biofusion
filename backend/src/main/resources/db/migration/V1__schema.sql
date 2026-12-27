CREATE SCHEMA app;
CREATE SCHEMA bio;

CREATE TABLE app.app_user (
  id uuid PRIMARY KEY,
  username text NOT NULL,
  password_hash text NOT NULL,
  enabled boolean NOT NULL DEFAULT true,
  failed_logins int NOT NULL DEFAULT 0 CHECK (failed_logins >= 0),
  locked_until timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_user_name ON app.app_user (lower(username));
CREATE TABLE app.role (code text PRIMARY KEY);
CREATE TABLE app.permission (code text PRIMARY KEY);
CREATE TABLE app.role_permission (
  role_code text REFERENCES app.role,
  permission_code text REFERENCES app.permission,
  PRIMARY KEY (role_code, permission_code));
CREATE TABLE app.user_role (
  user_id uuid REFERENCES app.app_user,
  role_code text REFERENCES app.role,
  PRIMARY KEY (user_id, role_code));

CREATE TABLE app.person (
  id uuid PRIMARY KEY,
  external_ref varchar(64) NOT NULL UNIQUE,
  full_name varchar(200),
  date_of_birth date,
  status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  anonymized_at timestamptz,
  version int NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (full_name IS NOT NULL OR anonymized_at IS NOT NULL));
CREATE INDEX ix_person_name ON app.person (lower(full_name) text_pattern_ops);

CREATE TABLE app.legal_basis (
  id uuid PRIMARY KEY,
  person_id uuid NOT NULL REFERENCES app.person,
  basis_type text NOT NULL,
  evidence_ref varchar(200) NOT NULL,
  recorded_by uuid NOT NULL REFERENCES app.app_user,
  recorded_at timestamptz NOT NULL DEFAULT now(),
  withdrawn_at timestamptz,
  UNIQUE (id, person_id));

CREATE TABLE app.enrollment (
  id uuid PRIMARY KEY,
  person_id uuid NOT NULL REFERENCES app.person,
  legal_basis_id uuid NOT NULL,
  status text NOT NULL CHECK (status IN ('DRAFT','ACTIVE','REVOKED')),
  rejected_face int NOT NULL DEFAULT 0 CHECK (rejected_face BETWEEN 0 AND 5),
  rejected_finger int NOT NULL DEFAULT 0 CHECK (rejected_finger BETWEEN 0 AND 5),
  activated_at timestamptz,
  revoked_at timestamptz,
  revoke_reason varchar(500),
  deletion_requested_at timestamptz,
  deleted_at timestamptz,
  version int NOT NULL DEFAULT 0,
  UNIQUE (id, person_id),
  FOREIGN KEY (legal_basis_id, person_id) REFERENCES app.legal_basis (id, person_id),
  CHECK (status <> 'REVOKED' OR (revoked_at IS NOT NULL AND revoke_reason IS NOT NULL)));
CREATE UNIQUE INDEX uq_one_active_enrollment ON app.enrollment (person_id) WHERE status = 'ACTIVE';

CREATE TABLE app.modality (code text PRIMARY KEY);
INSERT INTO app.modality VALUES ('FACE'), ('FINGERPRINT');

CREATE TABLE app.matcher_registration (
  id uuid PRIMARY KEY,
  modality text NOT NULL REFERENCES app.modality,
  engine text NOT NULL,
  model_version text NOT NULL,
  template_format text NOT NULL,
  simulated boolean NOT NULL,
  registered_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (engine, model_version, template_format));

CREATE TABLE bio.biometric_template (
  id uuid PRIMARY KEY,
  enrollment_id uuid NOT NULL REFERENCES app.enrollment,
  modality text NOT NULL REFERENCES app.modality,
  finger_position smallint CHECK (finger_position BETWEEN 1 AND 10),
  matcher_id uuid NOT NULL REFERENCES app.matcher_registration,
  ciphertext bytea NOT NULL,
  nonce bytea NOT NULL CHECK (octet_length(nonce) = 12),
  key_id text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE NULLS NOT DISTINCT (enrollment_id, modality, finger_position),
  CHECK ((modality = 'FINGERPRINT') = (finger_position IS NOT NULL)));

CREATE TABLE bio.biometric_sample (
  id uuid PRIMARY KEY,
  template_id uuid NOT NULL REFERENCES bio.biometric_template ON DELETE RESTRICT,
  storage_key text NOT NULL UNIQUE,
  key_id text NOT NULL,
  content_type text NOT NULL,
  size_bytes int NOT NULL CHECK (size_bytes BETWEEN 1 AND 5242880),
  dpi int CHECK (dpi > 0));
CREATE INDEX ix_sample_template ON bio.biometric_sample (template_id);

CREATE TABLE app.fusion_policy (
  id uuid PRIMARY KEY,
  version int NOT NULL UNIQUE,
  status text NOT NULL CHECK (status IN ('DRAFT','ACTIVE','RETIRED')),
  calibrated boolean NOT NULL DEFAULT false,
  rules jsonb NOT NULL,
  validation_note text,
  activated_by uuid REFERENCES app.app_user,
  activated_at timestamptz,
  CHECK (status = 'DRAFT' OR (validation_note IS NOT NULL AND activated_at IS NOT NULL)));
CREATE UNIQUE INDEX uq_one_active_policy ON app.fusion_policy ((true)) WHERE status = 'ACTIVE';

CREATE TABLE app.verification_attempt (
  id uuid PRIMARY KEY,
  person_id uuid NOT NULL REFERENCES app.person,
  enrollment_id uuid NOT NULL,
  operator_id uuid NOT NULL REFERENCES app.app_user,
  policy_id uuid NOT NULL REFERENCES app.fusion_policy,
  mode text NOT NULL CHECK (mode IN ('FACE','FINGERPRINT','MULTIMODAL')),
  outcome text NOT NULL CHECK (outcome IN ('PENDING','MATCH','NO_MATCH','INCONCLUSIVE','ERROR')),
  simulated boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL DEFAULT now(),
  completed_at timestamptz,
  FOREIGN KEY (enrollment_id, person_id) REFERENCES app.enrollment (id, person_id),
  CHECK ((outcome = 'PENDING') = (completed_at IS NULL)));
CREATE INDEX ix_attempt_person ON app.verification_attempt (person_id, created_at DESC);
CREATE INDEX ix_attempt_operator ON app.verification_attempt (operator_id, created_at DESC);
CREATE INDEX ix_attempt_time ON app.verification_attempt (created_at DESC);

CREATE TABLE app.modality_result (
  attempt_id uuid REFERENCES app.verification_attempt ON DELETE CASCADE,
  modality text REFERENCES app.modality,
  matcher_id uuid REFERENCES app.matcher_registration,
  score double precision,
  decision text NOT NULL CHECK (decision IN ('MATCH','NO_MATCH','INCONCLUSIVE','ERROR')),
  reason_code text,
  sample_digest bytea,
  duration_ms int CHECK (duration_ms >= 0),
  PRIMARY KEY (attempt_id, modality),
  CHECK (decision <> 'NO_MATCH' OR score IS NOT NULL));
CREATE INDEX ix_result_digest ON app.modality_result (sample_digest);

CREATE TABLE app.idempotency_record (
  user_id uuid REFERENCES app.app_user,
  idem_key uuid,
  request_hash bytea NOT NULL,
  resource_id uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, idem_key));

CREATE TABLE app.audit_event (
  seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  occurred_at timestamptz NOT NULL,
  actor_id uuid,
  action text NOT NULL,
  target_type text,
  target_id uuid,
  result text NOT NULL CHECK (result IN ('SUCCESS','DENIED','FAILURE')),
  details jsonb NOT NULL DEFAULT '{}',
  prev_hash bytea NOT NULL UNIQUE,
  hash bytea NOT NULL UNIQUE);
CREATE INDEX ix_audit_time ON app.audit_event (occurred_at);
CREATE INDEX ix_audit_target ON app.audit_event (target_id, occurred_at);
CREATE INDEX ix_audit_actor ON app.audit_event (actor_id, occurred_at);

CREATE FUNCTION app.reject_change() RETURNS trigger LANGUAGE plpgsql AS
$$ BEGIN RAISE EXCEPTION 'audit events are append-only'; END $$;
CREATE TRIGGER audit_no_update BEFORE UPDATE ON app.audit_event
  FOR EACH ROW EXECUTE FUNCTION app.reject_change();