-- Keep only GPS ordering/dwell metadata, never a raw coordinate history.
-- Updated under the same Trip row lock and transaction as processed_events/province events.
CREATE TABLE trip_telemetry_state (
    trip_id uuid PRIMARY KEY REFERENCES trips(id) ON DELETE RESTRICT,
    confirmed_area_code varchar(20),
    candidate_area_code varchar(20),
    candidate_count integer NOT NULL CHECK (candidate_count BETWEEN 0 AND 1),
    last_occurred_at_millis bigint NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT trip_telemetry_state_ck_candidate CHECK (
        (candidate_area_code IS NULL AND candidate_count = 0) OR
        (candidate_area_code IS NOT NULL AND candidate_count = 1)
    )
);
COMMENT ON TABLE trip_telemetry_state IS 'Single durable GPS watermark and province dwell state per trip; raw positions remain in Redis.';
