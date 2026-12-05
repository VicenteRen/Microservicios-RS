ALTER TABLE registros_observacion
    ADD COLUMN fecha_observacion DATE NULL;

UPDATE registros_observacion
SET fecha_observacion = CASE
    WHEN fecha_hora LIKE '__/__/____%' THEN STR_TO_DATE(SUBSTRING(fecha_hora, 1, 10), '%d/%m/%Y')
    WHEN fecha_hora LIKE '____-__-__%' THEN STR_TO_DATE(SUBSTRING(fecha_hora, 1, 10), '%Y-%m-%d')
    ELSE CURDATE()
END
WHERE fecha_observacion IS NULL;

ALTER TABLE registros_observacion
    MODIFY COLUMN fecha_observacion DATE NOT NULL;

CREATE INDEX idx_registros_observacion_activo_fecha
    ON registros_observacion (activo, fecha_observacion);