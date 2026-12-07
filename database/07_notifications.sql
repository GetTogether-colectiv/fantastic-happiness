CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    type       VARCHAR(30) NOT NULL CHECK (type IN ('NEW_EVENT', 'RATE_EVENT', 'FRIEND_REQUEST')),
    payload    JSONB       NOT NULL,
    created_at TIMESTAMPTZ DEFAULT now(),
    read_at    TIMESTAMPTZ
);

CREATE INDEX idx_notifications_user_read ON notifications (user_id, read_at);

-- A user is told about the same event (or friend request) only once, even if a listener or the hourly job runs twice.
CREATE UNIQUE INDEX uq_notifications_event ON notifications (user_id, type, (payload ->> 'eventId'))
    WHERE type IN ('NEW_EVENT', 'RATE_EVENT');
CREATE UNIQUE INDEX uq_notifications_friend_request ON notifications (user_id, (payload ->> 'requestId'))
    WHERE type = 'FRIEND_REQUEST';

-- >>> GENERATED DEMO DATA (database/tools/generate_seed.py) >>>
SET timezone = 'Europe/Bucharest';

-- Notifications for user 1
INSERT INTO notifications (user_id, type, payload, created_at, read_at)
VALUES (1, 'NEW_EVENT', '{"eventId": 71, "eventTitle": "Open Air Folk Festival - Cluj-Napoca", "category": "MUSIC"}'::jsonb, date_trunc('day', now()) + INTERVAL '-22 days 15 hours 5 minutes', LEAST(now(), date_trunc('day', now()) + INTERVAL '-22 days 15 hours 5 minutes' + INTERVAL '6 hours')),
       (1, 'NEW_EVENT', '{"eventId": 77, "eventTitle": "Vinyl Listening Party - Cluj-Napoca Vol. 2", "category": "MUSIC"}'::jsonb, date_trunc('day', now()) + INTERVAL '-2 days 9 hours 5 minutes', NULL),
       (1, 'NEW_EVENT', '{"eventId": 101, "eventTitle": "Game Dev Jam - Cluj-Napoca Vol. 2", "category": "TECH"}'::jsonb, date_trunc('day', now()) + INTERVAL '-24 days 16 hours 5 minutes', LEAST(now(), date_trunc('day', now()) + INTERVAL '-24 days 16 hours 5 minutes' + INTERVAL '6 hours')),
       (1, 'NEW_EVENT', '{"eventId": 111, "eventTitle": "AI Workshop - Cluj-Napoca", "category": "TECH"}'::jsonb, date_trunc('day', now()) + INTERVAL '-36 days 17 hours 5 minutes', NULL),
       (1, 'NEW_EVENT', '{"eventId": 128, "eventTitle": "Startup Pitch Night - Cluj-Napoca", "category": "TECH"}'::jsonb, date_trunc('day', now()) + INTERVAL '-43 days 10 hours 5 minutes', LEAST(now(), date_trunc('day', now()) + INTERVAL '-43 days 10 hours 5 minutes' + INTERVAL '6 hours')),
       (1, 'NEW_EVENT', '{"eventId": 139, "eventTitle": "JavaScript Meetup - Cluj-Napoca", "category": "TECH"}'::jsonb, date_trunc('day', now()) + INTERVAL '-13 days 9 hours 5 minutes', NULL),
       (1, 'NEW_EVENT', '{"eventId": 180, "eventTitle": "Vinyl Listening Party - Cluj-Napoca", "category": "MUSIC"}'::jsonb, date_trunc('day', now()) + INTERVAL '-2 days 19 hours 5 minutes', LEAST(now(), date_trunc('day', now()) + INTERVAL '-2 days 19 hours 5 minutes' + INTERVAL '6 hours')),
       (1, 'NEW_EVENT', '{"eventId": 191, "eventTitle": "Chocolate Workshop - Cluj-Napoca", "category": "FOOD"}'::jsonb, date_trunc('day', now()) + INTERVAL '-33 days 11 hours 5 minutes', NULL),
       (1, 'RATE_EVENT', '{"eventId": 265, "eventTitle": "Farmers Market Brunch - Cluj-Napoca Vol. 3"}'::jsonb, LEAST(now() - INTERVAL '1 minute', date_trunc('day', now()) + INTERVAL '-11 days 17 hours 0 minutes' + INTERVAL '2 hours' + INTERVAL '1 hours'), NULL),
       (1, 'RATE_EVENT', '{"eventId": 256, "eventTitle": "Trail Running Group - Bucharest Vol. 2"}'::jsonb, LEAST(now() - INTERVAL '1 minute', date_trunc('day', now()) + INTERVAL '-16 days 9 hours 0 minutes' + INTERVAL '7 hours' + INTERVAL '1 hours'), NULL),
       (1, 'RATE_EVENT', '{"eventId": 61, "eventTitle": "Wine Tasting Evening - Oradea Vol. 2"}'::jsonb, LEAST(now() - INTERVAL '1 minute', date_trunc('day', now()) + INTERVAL '-18 days 13 hours 0 minutes' + INTERVAL '4 hours' + INTERVAL '1 hours'), LEAST(now(), LEAST(now() - INTERVAL '1 minute', date_trunc('day', now()) + INTERVAL '-18 days 13 hours 0 minutes' + INTERVAL '4 hours' + INTERVAL '1 hours') + INTERVAL '3 hours')),
       (1, 'FRIEND_REQUEST', '{"requestId": 4, "requesterId": 5, "requesterName": "Diana Printesa", "addresseeId": 1}'::jsonb, date_trunc('day', now()) + INTERVAL '-1 days 10 hours 0 minutes', NULL),
       (1, 'FRIEND_REQUEST', '{"requestId": 323, "requesterId": 24, "requesterName": "Radu Stoica", "addresseeId": 1}'::jsonb, date_trunc('day', now()) + INTERVAL '-2 days 11 hours 0 minutes', LEAST(now(), date_trunc('day', now()) + INTERVAL '-2 days 11 hours 0 minutes' + INTERVAL '2 hours')),
       (1, 'FRIEND_REQUEST', '{"requestId": 324, "requesterId": 39, "requesterName": "Matei Ciobanu", "addresseeId": 1}'::jsonb, date_trunc('day', now()) + INTERVAL '-3 days 12 hours 0 minutes', LEAST(now(), date_trunc('day', now()) + INTERVAL '-3 days 12 hours 0 minutes' + INTERVAL '2 hours')),
       (1, 'FRIEND_REQUEST', '{"requestId": 325, "requesterId": 28, "requesterName": "Marius Marin", "addresseeId": 1}'::jsonb, date_trunc('day', now()) + INTERVAL '-4 days 13 hours 0 minutes', LEAST(now(), date_trunc('day', now()) + INTERVAL '-4 days 13 hours 0 minutes' + INTERVAL '2 hours'));
