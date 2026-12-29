CREATE TABLE strategies (
    id     uuid        PRIMARY KEY,
    name   varchar(60) NOT NULL UNIQUE,
    origin varchar(10) NOT NULL CHECK (origin IN ('HOUSE', 'PLAYER'))
);

CREATE TABLE strategy_versions (
    id             uuid    PRIMARY KEY,
    strategy_id    uuid    NOT NULL REFERENCES strategies,
    version_number integer NOT NULL CHECK (version_number >= 1),
    code           text    NOT NULL,
    UNIQUE (strategy_id, version_number)
);

CREATE FUNCTION reject_strategy_version_change() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'a strategy version is immutable';
END
$$;

CREATE TRIGGER strategy_versions_keep_rows
    BEFORE UPDATE OR DELETE ON strategy_versions
    FOR EACH ROW EXECUTE FUNCTION reject_strategy_version_change();

CREATE TRIGGER strategy_versions_keep_table
    BEFORE TRUNCATE ON strategy_versions
    FOR EACH STATEMENT EXECUTE FUNCTION reject_strategy_version_change();
