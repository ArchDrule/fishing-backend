-- Расширяем справочник без изменения V1 и без удаления пользовательских данных.
ALTER TABLE water_bodies
    ADD COLUMN area_km2 double precision CHECK (area_km2 > 0),
    ADD COLUMN mean_depth_m double precision CHECK (mean_depth_m > 0),
    ADD COLUMN max_depth_m double precision CHECK (max_depth_m > 0),
    ADD COLUMN altitude_m double precision,
    ADD COLUMN bottom text,
    ADD COLUMN shoreline text,
    ADD COLUMN data_note text,
    ADD CONSTRAINT ck_water_bodies_depths CHECK (mean_depth_m <= max_depth_m);

-- Публичные ссылки отдельно от внутреннего data_source.
CREATE TABLE water_body_sources (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    water_body_id bigint NOT NULL REFERENCES water_bodies(id) ON DELETE CASCADE,
    url text NOT NULL CHECK (url ~ '^https?://[^[:space:]]+$'),
    label text NOT NULL CHECK (length(trim(label)) > 0),
    sort_order integer NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
    UNIQUE (water_body_id, url)
);
CREATE INDEX ix_water_body_sources_order ON water_body_sources(water_body_id, sort_order, id);
