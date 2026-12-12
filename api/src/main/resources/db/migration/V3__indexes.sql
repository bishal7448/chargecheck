CREATE SPATIAL INDEX IX_stations_location
    ON stations(location)
    USING GEOGRAPHY_AUTO_GRID;

CREATE INDEX IX_chargers_station_id
    ON chargers(station_id);

CREATE INDEX IX_charger_events_charger_seq
    ON charger_events(charger_id, seq_num DESC);

CREATE INDEX IX_outbox_unpublished
    ON outbox_events(published_at, created_at)
    WHERE published_at IS NULL;
