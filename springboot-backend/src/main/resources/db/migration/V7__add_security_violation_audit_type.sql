-- Add SECURITY_VIOLATION to audit_event_type enum for Kafka security consumer
ALTER TYPE audit_event_type ADD VALUE IF NOT EXISTS 'SECURITY_VIOLATION';
