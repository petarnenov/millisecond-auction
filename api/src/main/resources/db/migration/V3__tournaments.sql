CREATE TABLE tournaments (
    id               uuid   PRIMARY KEY,
    -- The fixed order in which tournaments are rated.
    number           bigint GENERATED ALWAYS AS IDENTITY UNIQUE,
    seed             bigint NOT NULL,
    fee_credits      bigint NOT NULL,
    fee_instructions bigint NOT NULL
);

CREATE TABLE tournament_participants (
    tournament_id       uuid    NOT NULL REFERENCES tournaments,
    place               integer NOT NULL,
    strategy_version_id uuid    NOT NULL REFERENCES strategy_versions,
    PRIMARY KEY (tournament_id, place),
    UNIQUE (tournament_id, strategy_version_id)
);

CREATE TABLE tournament_matches (
    tournament_id uuid    NOT NULL REFERENCES tournaments,
    position      integer NOT NULL,
    match_id      uuid    NOT NULL UNIQUE REFERENCES matches,
    PRIMARY KEY (tournament_id, position)
);
