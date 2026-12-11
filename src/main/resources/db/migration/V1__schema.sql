CREATE EXTENSION IF NOT EXISTS btree_gist;
CREATE TABLE app_user (id bigserial PRIMARY KEY, username varchar(80) NOT NULL UNIQUE, display_name varchar(120) NOT NULL, password_hash text NOT NULL, role varchar(20) NOT NULL CHECK(role IN ('OWNER','RECEPTION','MECHANIC')), active boolean NOT NULL DEFAULT true, access_version bigint NOT NULL DEFAULT 0);
CREATE TABLE customer (id bigserial PRIMARY KEY, name varchar(150) NOT NULL, phone varchar(80) NOT NULL DEFAULT '', email varchar(150) NOT NULL DEFAULT '', note text NOT NULL DEFAULT '', active boolean NOT NULL DEFAULT true);
CREATE TABLE vehicle (id bigserial PRIMARY KEY, customer_id bigint REFERENCES customer, registration varchar(40) NOT NULL, description varchar(200) NOT NULL, active boolean NOT NULL DEFAULT true);
CREATE INDEX vehicle_registration ON vehicle(lower(registration));
CREATE INDEX customer_name ON customer(lower(name));
CREATE TABLE service (id bigserial PRIMARY KEY, name varchar(150) NOT NULL, unit varchar(30) NOT NULL, price numeric(12,2) NOT NULL CHECK(price>=0), minutes int NOT NULL CHECK(minutes>0), per_unit boolean NOT NULL DEFAULT false, bay_required boolean NOT NULL DEFAULT true, storage_tariff boolean NOT NULL DEFAULT false, active boolean NOT NULL DEFAULT true);
CREATE TABLE package (id bigserial PRIMARY KEY, name varchar(150) NOT NULL);
CREATE TABLE package_item (package_id bigint REFERENCES package, service_id bigint REFERENCES service, quantity numeric(8,2) NOT NULL CHECK(quantity>0), PRIMARY KEY(package_id,service_id));
CREATE TABLE bay (id bigserial PRIMARY KEY, name varchar(80) NOT NULL UNIQUE, active boolean NOT NULL DEFAULT true);
CREATE TABLE hours (weekday int PRIMARY KEY CHECK(weekday BETWEEN 1 AND 7), opens time NOT NULL, closes time NOT NULL, active boolean NOT NULL, CHECK(opens<closes));
CREATE TABLE appointment (id bigserial PRIMARY KEY, customer_id bigint NOT NULL REFERENCES customer, vehicle_id bigint REFERENCES vehicle, description text NOT NULL, channel varchar(40) NOT NULL, starts_at timestamptz NOT NULL, ends_at timestamptz NOT NULL, bay_id bigint REFERENCES bay, mechanic_id bigint NOT NULL REFERENCES app_user, status varchar(30) NOT NULL DEFAULT 'BOOKED' CHECK(status IN ('BOOKED','ARRIVED','COMPLETED','CANCELLED','NO_SHOW')), note text NOT NULL DEFAULT '', version int NOT NULL DEFAULT 0, prepared_at timestamptz, prepared_by text, prepared_set_version int, portal_booking_key uuid UNIQUE, portal_booking_input text, CONSTRAINT portal_booking_identity CHECK ((portal_booking_key IS NULL) = (portal_booking_input IS NULL)), CONSTRAINT appointment_id_customer_unique UNIQUE (id, customer_id), CHECK(starts_at<ends_at), EXCLUDE USING gist(bay_id WITH =, tstzrange(starts_at,ends_at,'[)') WITH &&) WHERE(status IN ('BOOKED','ARRIVED')), EXCLUDE USING gist(mechanic_id WITH =, tstzrange(starts_at,ends_at,'[)') WITH &&) WHERE(status IN ('BOOKED','ARRIVED')));
CREATE TABLE resource_block (id bigserial PRIMARY KEY, bay_id bigint REFERENCES bay, mechanic_id bigint REFERENCES app_user, starts_at timestamptz NOT NULL, ends_at timestamptz NOT NULL, reason text NOT NULL, CHECK(starts_at<ends_at), CHECK(bay_id IS NOT NULL OR mechanic_id IS NOT NULL));
CREATE TABLE work_order (id bigserial PRIMARY KEY, request_key uuid NOT NULL UNIQUE, appointment_id bigint UNIQUE REFERENCES appointment, customer_id bigint REFERENCES customer, vehicle_id bigint REFERENCES vehicle, related_id bigint REFERENCES work_order, subject varchar(300) NOT NULL, contact varchar(400) NOT NULL DEFAULT '', status varchar(20) NOT NULL DEFAULT 'WAITING' CHECK(status IN ('WAITING','WORKING','PAUSED','READY','HANDED','CANCELLED')), note text NOT NULL DEFAULT '', priority int NOT NULL DEFAULT 0, bay_id bigint REFERENCES bay, mechanic_id bigint REFERENCES app_user, occupies_bay boolean NOT NULL DEFAULT false, arrived_at timestamptz NOT NULL DEFAULT now(), handed_at timestamptz, version int NOT NULL DEFAULT 0, bill_needs_revision boolean NOT NULL DEFAULT false, request_input text, has_contact boolean NOT NULL DEFAULT false, storage_only boolean NOT NULL DEFAULT false, dispatched boolean NOT NULL DEFAULT false);
CREATE UNIQUE INDEX one_actual_bay ON work_order(bay_id) WHERE occupies_bay;
CREATE UNIQUE INDEX one_actual_mechanic ON work_order(mechanic_id) WHERE status='WORKING';
CREATE INDEX work_order_status ON work_order(status,arrived_at);
CREATE TABLE stock_product (
    id bigserial PRIMARY KEY,
    sku varchar(40) NOT NULL UNIQUE,
    name varchar(140) NOT NULL,
    price numeric(12,2) NOT NULL CHECK (price >= 0),
    minimum integer NOT NULL DEFAULT 0 CHECK (minimum >= 0),
    version integer NOT NULL DEFAULT 0
);

CREATE TABLE order_item (id bigserial PRIMARY KEY, order_id bigint NOT NULL REFERENCES work_order, service_id bigint REFERENCES service, description varchar(200) NOT NULL, unit varchar(30) NOT NULL, quantity numeric(8,2) NOT NULL CHECK(quantity>0), price numeric(12,2) NOT NULL CHECK(price>=0), approval varchar(20) NOT NULL CHECK(approval IN ('APPROVED','PENDING','REJECTED')), done boolean NOT NULL DEFAULT false, product_id bigint REFERENCES stock_product, CHECK(NOT done OR approval='APPROVED'), CONSTRAINT stock_item_quantity CHECK (product_id IS NULL OR (service_id IS NULL AND quantity = trunc(quantity) AND unit='kom')));
CREATE TABLE work_interval (id bigserial PRIMARY KEY, order_id bigint NOT NULL REFERENCES work_order, mechanic_id bigint NOT NULL REFERENCES app_user, started_at timestamptz NOT NULL DEFAULT now(), ended_at timestamptz);
CREATE TABLE location (id bigserial PRIMARY KEY, name varchar(80) NOT NULL UNIQUE, capacity int NOT NULL CHECK(capacity>0), active boolean NOT NULL DEFAULT true);
CREATE TABLE tyre_set (id bigserial PRIMARY KEY, customer_id bigint NOT NULL REFERENCES customer, vehicle_id bigint REFERENCES vehicle, label varchar(80) NOT NULL UNIQUE, quantity int NOT NULL CHECK(quantity>0), season varchar(30) NOT NULL, rims boolean NOT NULL, details text NOT NULL, state varchar(20) NOT NULL DEFAULT 'OUT' CHECK(state IN ('STORED','OUT')), location_id bigint REFERENCES location, version int NOT NULL DEFAULT 0, active boolean NOT NULL DEFAULT true, CHECK((state='STORED' AND location_id IS NOT NULL) OR (state='OUT' AND location_id IS NULL)));
CREATE TABLE tyre_detail (id bigserial PRIMARY KEY, set_id bigint NOT NULL REFERENCES tyre_set, position int NOT NULL, brand text NOT NULL DEFAULT '', dimension text NOT NULL DEFAULT '', dot varchar(20) NOT NULL DEFAULT '', tread numeric(5,2) CHECK(tread>=0), damage text NOT NULL DEFAULT '', UNIQUE(set_id,position));
CREATE TABLE storage_period (id bigserial PRIMARY KEY, set_id bigint NOT NULL REFERENCES tyre_set, received_at timestamptz NOT NULL DEFAULT now(), due_date date NOT NULL, ended_at timestamptz, condition text NOT NULL, price numeric(12,2) NOT NULL CHECK(price>=0), order_id bigint NOT NULL REFERENCES work_order, item_id bigint UNIQUE REFERENCES order_item);
CREATE UNIQUE INDEX one_open_period ON storage_period(set_id) WHERE ended_at IS NULL;
CREATE TABLE movement (id bigserial PRIMARY KEY, request_key uuid NOT NULL UNIQUE, set_id bigint NOT NULL REFERENCES tyre_set, order_id bigint NOT NULL REFERENCES work_order, kind varchar(20) NOT NULL CHECK(kind IN ('RECEIVE','MOVE','ISSUE','RENEW')), from_location bigint REFERENCES location, to_location bigint REFERENCES location, note text NOT NULL, actor varchar(80) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), snapshot text NOT NULL, request_input text, locations text NOT NULL DEFAULT '');
ALTER TABLE appointment ADD COLUMN set_id bigint REFERENCES tyre_set;
CREATE TABLE bill (id bigserial PRIMARY KEY, order_id bigint NOT NULL REFERENCES work_order, revision int NOT NULL, subtotal numeric(12,2) NOT NULL CHECK(subtotal>=0), discount numeric(12,2) NOT NULL CHECK(discount>=0), total numeric(12,2) NOT NULL CHECK(total>=0), reason text NOT NULL, actor varchar(80) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), snapshot text NOT NULL, UNIQUE(order_id,revision), CHECK(total=subtotal-discount));
CREATE TABLE payment (id bigserial PRIMARY KEY, request_key uuid NOT NULL UNIQUE, order_id bigint NOT NULL REFERENCES work_order, original_id bigint REFERENCES payment, kind varchar(20) NOT NULL CHECK(kind IN ('PAYMENT','VOID','REFUND')), amount numeric(12,2) NOT NULL CHECK(amount>0), method varchar(20) NOT NULL CHECK(method IN ('CASH','CARD','TRANSFER')), reason text NOT NULL, actor varchar(80) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), CONSTRAINT payment_original_required CHECK ((kind='PAYMENT' AND original_id IS NULL) OR (kind IN ('VOID','REFUND') AND original_id IS NOT NULL)));
CREATE TABLE audit (id bigserial PRIMARY KEY, entity varchar(40) NOT NULL, entity_id bigint NOT NULL, action varchar(80) NOT NULL, detail text NOT NULL, actor varchar(80) NOT NULL, created_at timestamptz NOT NULL DEFAULT now());
CREATE INDEX audit_entity ON audit(entity,entity_id,id);
CREATE TABLE draft (id bigserial PRIMARY KEY, username varchar(80) NOT NULL, kind varchar(40) NOT NULL, body text NOT NULL, updated_at timestamptz NOT NULL DEFAULT now(), user_id bigint REFERENCES app_user);
CREATE VIEW latest_bill AS SELECT DISTINCT ON(order_id) * FROM bill ORDER BY order_id,revision DESC;
CREATE VIEW balance AS SELECT w.id order_id,coalesce(b.total,0) total, coalesce(p.paid,0) paid,coalesce(b.total,0)-coalesce(p.paid,0) due,b.id bill_id FROM work_order w LEFT JOIN latest_bill b ON b.order_id=w.id LEFT JOIN (SELECT order_id,sum(CASE WHEN kind='PAYMENT' THEN amount ELSE -amount END) paid FROM payment GROUP BY order_id) p ON p.order_id=w.id;
INSERT INTO hours VALUES (1,'08:00','17:00',true),(2,'08:00','17:00',true),(3,'08:00','17:00',true),(4,'08:00','17:00',true),(5,'08:00','17:00',true),(6,'08:00','14:00',true),(7,'08:00','14:00',false);
INSERT INTO bay(name) VALUES ('Radno mesto 1'),('Radno mesto 2');
INSERT INTO location(name,capacity) VALUES ('A-01',4),('A-02',4),('B-01',6),('Priprema 1',6),('Radionica 1',6);
INSERT INTO service(name,unit,price,minutes,per_unit,bay_required,storage_tariff) VALUES ('Zamena kompleta točkova','komplet',2400,30,false,true,false),('Demontaža i montaža gume','komad',800,10,true,true,false),('Balansiranje','komad',500,10,true,true,false),('Popravka gume','komad',1200,25,true,true,false),('Ventil sa zamenom','komad',250,5,true,true,false),('Čuvanje guma','period',3000,10,false,false,true);
INSERT INTO package(name) VALUES ('Sezonska zamena sa balansiranjem');
INSERT INTO package_item VALUES (1,1,1),(1,3,4);

CREATE VIEW bill_activity AS
SELECT order_id, revision, created_at,
       total - lag(total, 1, 0) OVER (PARTITION BY order_id ORDER BY revision) AS change_amount
FROM bill;

CREATE INDEX movement_set_transfers ON movement(set_id, id DESC) WHERE kind IN ('RECEIVE', 'ISSUE');

CREATE FUNCTION advance_access_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.access_version := OLD.access_version + 1;
    RETURN NEW;
END;
$$;
CREATE TRIGGER invalidate_old_logins BEFORE UPDATE ON app_user
FOR EACH ROW WHEN ((NEW.username, NEW.password_hash, NEW.role, NEW.active)
    IS DISTINCT FROM (OLD.username, OLD.password_hash, OLD.role, OLD.active))
EXECUTE FUNCTION advance_access_version();

CREATE INDEX appointment_planned_set ON appointment(set_id)
    WHERE set_id IS NOT NULL AND status IN ('BOOKED', 'ARRIVED');

-- Keep the promise to the customer through check-in, including pauses and billing.
CREATE VIEW active_set_reservation AS
SELECT a.id AS appointment_id, a.set_id, w.id AS order_id
FROM appointment a LEFT JOIN work_order w ON w.appointment_id = a.id
WHERE a.set_id IS NOT NULL
  AND (a.status = 'BOOKED' OR (a.status = 'ARRIVED' AND w.status NOT IN ('HANDED', 'CANCELLED')));

ALTER TABLE work_order ADD COLUMN handed_issue_id bigint REFERENCES movement;

CREATE VIEW planned_issue AS
SELECT order_id, set_id, label, issue_movement_id IS NOT NULL AS issued, issue_movement_id
FROM (
    SELECT w.id AS order_id, s.id AS set_id, s.label,
           CASE WHEN w.status = 'HANDED' THEN w.handed_issue_id
                WHEN s.state = 'OUT' AND m.kind = 'ISSUE' AND m.order_id = w.id THEN m.id
           END AS issue_movement_id
    FROM work_order w JOIN appointment a ON a.id = w.appointment_id
    JOIN tyre_set s ON s.id = a.set_id
    LEFT JOIN LATERAL (
        SELECT id, kind, order_id FROM movement
        WHERE set_id = s.id AND kind IN ('RECEIVE', 'ISSUE')
        ORDER BY id DESC LIMIT 1
    ) m ON w.status <> 'HANDED'
) issues;

CREATE INDEX draft_owner_updated ON draft(user_id, updated_at DESC);
CREATE UNIQUE INDEX one_storage_tariff ON service(storage_tariff) WHERE storage_tariff;

CREATE TABLE seasonal_contact (
    id bigserial PRIMARY KEY,
    period_id bigint NOT NULL REFERENCES storage_period,
    actor text NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
    note text NOT NULL DEFAULT '', next_call date,
    appointment_id bigint UNIQUE REFERENCES appointment,
    renewal_order_id bigint UNIQUE REFERENCES work_order,
    CHECK (num_nonnulls(next_call, appointment_id, renewal_order_id) = 1)
);
CREATE INDEX seasonal_contact_period ON seasonal_contact(period_id, id DESC);

CREATE INDEX tyre_set_location ON tyre_set(location_id) WHERE location_id IS NOT NULL;

CREATE TABLE set_location (
    set_id bigint NOT NULL REFERENCES tyre_set(id),
    location_id bigint NOT NULL REFERENCES location(id),
    quantity integer NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (set_id, location_id)
);
CREATE INDEX set_location_by_location ON set_location(location_id);

CREATE VIEW set_location_summary AS
SELECT sl.set_id, string_agg(l.name || ' (' || sl.quantity || ' kom)', ', ' ORDER BY l.name) AS locations
FROM set_location sl JOIN location l ON l.id=sl.location_id GROUP BY sl.set_id;

CREATE TABLE customer_account (
    customer_id bigint PRIMARY KEY REFERENCES customer(id),
    username varchar(80) NOT NULL UNIQUE,
    password_hash text NOT NULL,
    active boolean NOT NULL DEFAULT true,
    access_version bigint NOT NULL DEFAULT 0
);

CREATE TABLE customer_booking_request (
    id bigserial PRIMARY KEY,
    request_key uuid NOT NULL UNIQUE,
    customer_id bigint NOT NULL REFERENCES customer(id),
    vehicle_id bigint REFERENCES vehicle(id),
    set_id bigint REFERENCES tyre_set(id),
    preferred_start timestamp NOT NULL,
    description varchar(250) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED')),
    note text NOT NULL DEFAULT '',
    appointment_id bigint UNIQUE REFERENCES appointment(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    resolved_at timestamptz,
    CHECK ((status = 'PENDING' AND resolved_at IS NULL AND appointment_id IS NULL)
        OR (status = 'ACCEPTED' AND resolved_at IS NOT NULL AND appointment_id IS NOT NULL)
        OR (status IN ('DECLINED', 'CANCELLED') AND resolved_at IS NOT NULL AND appointment_id IS NULL))
);
CREATE INDEX customer_booking_request_customer ON customer_booking_request(customer_id, id DESC);
CREATE INDEX customer_booking_request_pending ON customer_booking_request(id) WHERE status='PENDING';

CREATE TABLE seasonal_contact_opt_out (
    period_id bigint PRIMARY KEY REFERENCES storage_period(id),
    actor varchar(80) NOT NULL,
    reason text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE VIEW call_candidate AS
SELECT p.id AS period_id, p.due_date, s.id AS set_id, s.label, s.customer_id, s.vehicle_id,
       c.name, c.phone, c.email, v.registration, last_call.actor, last_call.created_at,
       last_call.note, last_call.next_call, coalesce(last_call.id, 0) AS last_id
FROM storage_period p JOIN tyre_set s ON s.id=p.set_id JOIN customer c ON c.id=s.customer_id
LEFT JOIN vehicle v ON v.id=s.vehicle_id
LEFT JOIN LATERAL (SELECT * FROM seasonal_contact WHERE period_id=p.id ORDER BY id DESC LIMIT 1) last_call ON true
WHERE p.ended_at IS NULL AND s.state='STORED' AND c.active
  AND p.due_date <= (now() AT TIME ZONE 'Europe/Belgrade')::date + 14
  AND NOT EXISTS (SELECT 1 FROM active_set_reservation r WHERE r.set_id=s.id)
  AND NOT EXISTS (SELECT 1 FROM seasonal_contact_opt_out opt WHERE opt.period_id=p.id);

CREATE UNIQUE INDEX one_active_set_reservation ON appointment(set_id)
    WHERE set_id IS NOT NULL AND status IN ('BOOKED', 'ARRIVED');

CREATE INDEX order_item_order_id ON order_item(order_id, id);
CREATE INDEX payment_order_id ON payment(order_id, id);
CREATE INDEX payment_original_id ON payment(original_id) WHERE original_id IS NOT NULL;

CREATE FUNCTION validate_payment_ledger() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    original payment%ROWTYPE;
    reversed numeric;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        RAISE EXCEPTION 'Finansijski događaji se ne menjaju niti brišu' USING ERRCODE='23514';
    END IF;
    IF NEW.original_id IS NOT NULL THEN
        SELECT * INTO original FROM payment WHERE id=NEW.original_id FOR UPDATE;
        IF NOT FOUND OR original.kind <> 'PAYMENT' OR original.order_id <> NEW.order_id THEN
            RAISE EXCEPTION 'Neispravna originalna uplata' USING ERRCODE='23514';
        END IF;
        SELECT coalesce(sum(amount),0) INTO reversed FROM payment WHERE original_id=NEW.original_id;
        IF reversed + NEW.amount > original.amount THEN
            RAISE EXCEPTION 'Povraćaj premašuje originalnu uplatu' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER payment_ledger_guard BEFORE INSERT OR UPDATE OR DELETE ON payment
    FOR EACH ROW EXECUTE FUNCTION validate_payment_ledger();

-- Serialize changes to each location before checking capacity at transaction end.
CREATE FUNCTION lock_placement_locations() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='UPDATE' THEN
        PERFORM id FROM tyre_set WHERE id IN (OLD.set_id,NEW.set_id) ORDER BY id FOR UPDATE;
        PERFORM id FROM location WHERE id IN (OLD.location_id,NEW.location_id) ORDER BY id FOR UPDATE;
    ELSIF TG_OP='INSERT' THEN
        PERFORM id FROM tyre_set WHERE id=NEW.set_id FOR UPDATE;
        PERFORM id FROM location WHERE id=NEW.location_id FOR UPDATE;
    ELSE
        PERFORM id FROM tyre_set WHERE id=OLD.set_id FOR UPDATE;
        PERFORM id FROM location WHERE id=OLD.location_id FOR UPDATE;
    END IF;
    IF TG_OP='DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER placement_lock BEFORE INSERT OR UPDATE OR DELETE ON set_location
    FOR EACH ROW EXECUTE FUNCTION lock_placement_locations();

CREATE FUNCTION verify_storage_integrity() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    set_to_check bigint;
    location_to_check bigint;
    invalid boolean;
BEGIN
    IF TG_TABLE_NAME='tyre_set' THEN
        set_to_check := NEW.id;
    ELSIF TG_TABLE_NAME='set_location' THEN
        IF TG_OP='UPDATE' AND OLD.set_id<>NEW.set_id THEN
            RAISE EXCEPTION 'Promena kompleta na raspodeli nije podržana' USING ERRCODE='23514';
        END IF;
        set_to_check := CASE WHEN TG_OP='DELETE' THEN OLD.set_id ELSE NEW.set_id END;
    END IF;
    IF set_to_check IS NOT NULL THEN
        SELECT (s.state='STORED' AND (coalesce(sum(sl.quantity),0)<>s.quantity
                    OR count(*) FILTER (WHERE sl.location_id=s.location_id)=0))
               OR (s.state='OUT' AND count(sl.location_id)>0)
        INTO invalid FROM tyre_set s LEFT JOIN set_location sl ON sl.set_id=s.id
        WHERE s.id=set_to_check GROUP BY s.id;
        IF coalesce(invalid,false) THEN
            RAISE EXCEPTION 'Raspodela kompleta nije ispravna' USING ERRCODE='23514';
        END IF;
    END IF;
    IF TG_TABLE_NAME='location' THEN
        location_to_check := NEW.id;
    ELSIF TG_TABLE_NAME='set_location' AND TG_OP<>'DELETE' THEN
        location_to_check := NEW.location_id;
    END IF;
    IF location_to_check IS NOT NULL AND EXISTS (
        SELECT 1 FROM location l JOIN set_location sl ON sl.location_id=l.id
        WHERE l.id=location_to_check GROUP BY l.id HAVING sum(sl.quantity)>l.capacity
    ) THEN
        RAISE EXCEPTION 'Prekoračen kapacitet lokacije' USING ERRCODE='23514';
    END IF;
    RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER storage_set_check AFTER INSERT OR UPDATE ON tyre_set
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verify_storage_integrity();
CREATE CONSTRAINT TRIGGER storage_placement_check AFTER INSERT OR UPDATE OR DELETE ON set_location
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verify_storage_integrity();
CREATE CONSTRAINT TRIGGER storage_capacity_check AFTER UPDATE ON location
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verify_storage_integrity();

ALTER TABLE customer_booking_request ADD CONSTRAINT request_appointment_customer_fk
    FOREIGN KEY (appointment_id, customer_id) REFERENCES appointment(id, customer_id);

CREATE INDEX stock_open_items ON order_item(product_id, order_id)
    WHERE product_id IS NOT NULL AND approval='APPROVED' AND NOT done;
CREATE TABLE stock_purchase (
    id bigserial PRIMARY KEY, product_id bigint NOT NULL REFERENCES stock_product,
    request_key uuid NOT NULL UNIQUE, supplier varchar(120) NOT NULL,
    reference varchar(120) NOT NULL, expected date NOT NULL,
    quantity integer NOT NULL CHECK (quantity>0), closed boolean NOT NULL DEFAULT false,
    actor varchar(80) NOT NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX stock_purchase_product ON stock_purchase(product_id,id);
CREATE TABLE stock_movement (
    id bigserial PRIMARY KEY,
    product_id bigint NOT NULL REFERENCES stock_product,
    item_id bigint REFERENCES order_item,
    purchase_id bigint REFERENCES stock_purchase,
    request_key uuid UNIQUE,
    kind text NOT NULL CHECK (kind IN ('RECEIPT','ADJUST','ISSUE','RETURN')),
    quantity integer NOT NULL CHECK (quantity <> 0),
    reason varchar(250) NOT NULL,
    actor varchar(80) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (item_id,kind),
    CHECK (purchase_id IS NULL OR kind='RECEIPT'),
    CHECK ((kind IN ('RECEIPT','ADJUST') AND request_key IS NOT NULL AND item_id IS NULL)
        OR (kind IN ('ISSUE','RETURN') AND request_key IS NULL AND item_id IS NOT NULL)),
    CHECK (kind='ADJUST' OR (kind='ISSUE' AND quantity<0) OR (kind IN ('RECEIPT','RETURN') AND quantity>0))
);
CREATE INDEX stock_movement_product ON stock_movement(product_id,id);
CREATE INDEX stock_movement_purchase ON stock_movement(purchase_id) WHERE purchase_id IS NOT NULL;
CREATE VIEW outstanding_purchase AS
SELECT p.*,p.quantity-coalesce(m.received,0) AS remaining FROM stock_purchase p
LEFT JOIN (SELECT purchase_id,sum(quantity) AS received FROM stock_movement
           WHERE purchase_id IS NOT NULL GROUP BY purchase_id) m ON m.purchase_id=p.id
WHERE NOT p.closed AND p.quantity>coalesce(m.received,0);
CREATE VIEW stock_balance AS
SELECT p.*, coalesce(o.incoming,0) AS incoming, coalesce(m.on_hand,0) AS on_hand, coalesce(r.reserved,0) AS reserved,
       coalesce(m.on_hand,0)-coalesce(r.reserved,0) AS available
FROM stock_product p
LEFT JOIN (SELECT product_id,sum(remaining) AS incoming FROM outstanding_purchase GROUP BY product_id) o ON o.product_id=p.id
LEFT JOIN (SELECT product_id,sum(quantity) AS on_hand FROM stock_movement GROUP BY product_id) m ON m.product_id=p.id
LEFT JOIN (SELECT i.product_id,sum(i.quantity)::bigint AS reserved FROM order_item i
           JOIN work_order w ON w.id=i.order_id
           WHERE i.product_id IS NOT NULL AND i.approval='APPROVED' AND NOT i.done
             AND w.status NOT IN ('CANCELLED','HANDED')
           GROUP BY i.product_id) r ON r.product_id=p.id;

CREATE INDEX appointment_active_vehicle ON appointment(vehicle_id,starts_at)
    WHERE vehicle_id IS NOT NULL AND status IN ('BOOKED','ARRIVED');
