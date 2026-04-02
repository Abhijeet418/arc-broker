-- Watchlists: user-curated lists of tickers to track

CREATE TABLE watchlists (
    watchlist_id    UUID            PRIMARY KEY,
    user_id         UUID            NOT NULL,
    name            VARCHAR(50)     NOT NULL,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, name)
);

CREATE TABLE watchlist_items (
    watchlist_id    UUID            NOT NULL REFERENCES watchlists(watchlist_id) ON DELETE CASCADE,
    ticker          VARCHAR(20)     NOT NULL,
    added_at        TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    PRIMARY KEY (watchlist_id, ticker)
);

CREATE INDEX idx_watchlists_user_id ON watchlists(user_id);
