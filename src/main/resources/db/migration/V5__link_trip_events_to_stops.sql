-- Structured stop scope for private transport timelines; preserve existing migrations.
ALTER TABLE trip_events ADD COLUMN stop_id uuid;
ALTER TABLE trip_events ADD CONSTRAINT trip_events_fk_stop_trip
    FOREIGN KEY (stop_id, trip_id) REFERENCES trip_stops(id, trip_id) ON DELETE RESTRICT;
ALTER TABLE trip_events ADD CONSTRAINT trip_events_ck_stop_type
    CHECK (stop_id IS NULL OR event_type = 'STOP_ARRIVED');

-- Backfill only recognized historic arrivals. Unknown legacy stop arrivals stay hidden in scoped reads.
UPDATE trip_events e SET stop_id = s.id
FROM trip_stops s
WHERE e.trip_id = s.trip_id AND e.event_type = 'STOP_ARRIVED'
  AND e.description = 'Arrived at stop ' || s.id::text;
