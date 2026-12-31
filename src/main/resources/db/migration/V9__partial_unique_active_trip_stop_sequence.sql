ALTER TABLE trip_stops
    DROP CONSTRAINT trip_stops_uq_trip_id_sequence_number;

CREATE UNIQUE INDEX trip_stops_uq_active_sequence
    ON trip_stops (trip_id, sequence_number)
    WHERE status <> 'CANCELLED';
