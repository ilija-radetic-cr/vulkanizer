-- Read-only integrity checks. Each result contains IDs only.
BEGIN TRANSACTION READ ONLY;

-- Each set may have at most one active reservation.
SELECT set_id, array_agg(id ORDER BY id) AS appointment_ids
FROM appointment
WHERE set_id IS NOT NULL AND status IN ('BOOKED', 'ARRIVED')
GROUP BY set_id HAVING count(*) > 1;

-- Stored sets must have their complete quantity allocated, including the primary location.
-- Sets outside storage must not have allocated locations.
SELECT s.id AS set_id
FROM tyre_set s
LEFT JOIN set_location sl ON sl.set_id = s.id
GROUP BY s.id
HAVING (s.state = 'STORED' AND
        (coalesce(sum(sl.quantity), 0) <> s.quantity OR
         count(*) FILTER (WHERE sl.location_id = s.location_id) = 0))
    OR (s.state = 'OUT' AND count(sl.location_id) > 0);

-- Location capacity is measured in tyres, not sets.
SELECT l.id AS location_id
FROM location l
JOIN set_location sl ON sl.location_id = l.id
GROUP BY l.id
HAVING sum(sl.quantity) > l.capacity;

-- Reversals must reference an original payment on the same order.
SELECT p.id AS payment_id
FROM payment p
LEFT JOIN payment original ON original.id = p.original_id
WHERE (p.kind IN ('VOID', 'REFUND') AND
       (original.id IS NULL OR original.kind <> 'PAYMENT' OR original.order_id <> p.order_id))
   OR (p.kind = 'PAYMENT' AND p.original_id IS NOT NULL);

-- Total reversals must not exceed the original payment.
SELECT original.id AS payment_id
FROM payment original
JOIN payment reversal ON reversal.original_id = original.id
WHERE original.kind = 'PAYMENT' AND reversal.kind IN ('VOID', 'REFUND')
GROUP BY original.id
HAVING sum(reversal.amount) > original.amount;

-- Find drafts without an assigned owner.
SELECT id AS draft_id FROM draft WHERE user_id IS NULL;

COMMIT;
