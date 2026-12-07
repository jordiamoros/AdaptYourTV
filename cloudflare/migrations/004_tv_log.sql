CREATE TABLE IF NOT EXISTS tv_log (
 id TEXT NOT NULL, at INTEGER NOT NULL, kind TEXT NOT NULL, direction TEXT NOT NULL,
 detail TEXT NOT NULL, uniq TEXT NOT NULL, PRIMARY KEY(id,uniq)
);
CREATE INDEX IF NOT EXISTS tv_log_device_at ON tv_log(id,at);
CREATE INDEX IF NOT EXISTS tv_log_at ON tv_log(at);
