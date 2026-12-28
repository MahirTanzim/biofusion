INSERT INTO app.fusion_policy
  (id, version, status, calibrated, rules, validation_note, activated_at)
VALUES (
  gen_random_uuid(),
  1,
  'ACTIVE',
  false,
  '{"face":{"reject":0.45,"accept":0.70},"fingerprint":{"reject":10.0,"accept":30.0},"fusion":"STRICT_TWO_MATCH"}'::jsonb,
  'Development-only policy; thresholds are uncalibrated',
  now()
);
