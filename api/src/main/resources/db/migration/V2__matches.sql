CREATE TABLE matches (
    id                       uuid        PRIMARY KEY,
    status                   varchar(10) NOT NULL CHECK (status IN ('RUNNING', 'FINISHED', 'VOID')),
    engine_version           integer     NOT NULL,
    seed                     bigint      NOT NULL,
    fee_credits              bigint      NOT NULL,
    fee_instructions         bigint      NOT NULL,
    cores                    integer     NOT NULL,
    rounds                   integer     NOT NULL,
    virtual_millis_per_slice integer     NOT NULL,
    starting_credits         bigint      NOT NULL,
    reserve_price            bigint      NOT NULL,
    rounds_between_jobs      integer     NOT NULL,
    size_min                 integer     NOT NULL,
    size_max                 integer     NOT NULL,
    slack_min                integer     NOT NULL,
    slack_max                integer     NOT NULL,
    reward_min               integer     NOT NULL,
    reward_max               integer     NOT NULL
);

CREATE TABLE match_seats (
    match_id            uuid    NOT NULL REFERENCES matches,
    seat                integer NOT NULL CHECK (seat BETWEEN 1 AND 8),
    strategy_version_id uuid    NOT NULL REFERENCES strategy_versions,
    credits             bigint,
    bankrupt            boolean,
    PRIMARY KEY (match_id, seat),
    CHECK ((credits IS NULL) = (bankrupt IS NULL))
);

CREATE TABLE match_events (
    match_id uuid   NOT NULL REFERENCES matches,
    sequence bigint NOT NULL CHECK (sequence >= 1),
    previous bigint GENERATED ALWAYS AS (NULLIF(sequence - 1, 0)) STORED,
    line     text   NOT NULL,
    PRIMARY KEY (match_id, sequence),
    -- Every event needs its predecessor, so the log of a match has no gap.
    FOREIGN KEY (match_id, previous) REFERENCES match_events (match_id, sequence)
);

CREATE FUNCTION reject_match_event_change() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'an event log is append-only';
END
$$;

CREATE TRIGGER match_events_keep_rows
    BEFORE UPDATE OR DELETE ON match_events
    FOR EACH ROW EXECUTE FUNCTION reject_match_event_change();

CREATE TRIGGER match_events_keep_table
    BEFORE TRUNCATE ON match_events
    FOR EACH STATEMENT EXECUTE FUNCTION reject_match_event_change();
