-- Per-email cooldown for `POST /ott/generate`: at most one magic link per address
-- per `app.ott.cooldown` window. The claim is atomic (conditional UPDATE plus
-- INSERT IGNORE), so concurrent requests for the same address cannot both pass.
CREATE TABLE ott_generation_cooldown (
    username          VARCHAR(255) NOT NULL PRIMARY KEY,
    last_generated_at DATETIME(6)  NOT NULL
);
