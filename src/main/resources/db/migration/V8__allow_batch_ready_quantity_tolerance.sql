CREATE OR REPLACE FUNCTION validate_batch_ready() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE expected numeric(18,3); expected_unit uuid;
BEGIN
    SELECT requested_quantity, unit_id INTO expected, expected_unit
    FROM supply_orders WHERE id = NEW.order_id;

    IF NEW.unit_id IS DISTINCT FROM expected_unit THEN
        RAISE EXCEPTION 'Batch unit differs from order' USING ERRCODE = '23514';
    END IF;

    IF NEW.status NOT IN ('PREPARING', 'CANCELLED')
       AND (NEW.prepared_quantity IS NULL
            OR expected IS NULL
            OR NEW.prepared_quantity < expected
            OR NEW.prepared_quantity > expected * 1.1) THEN
        RAISE EXCEPTION 'Prepared quantity must be between 100 and 110 percent of order quantity'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;
