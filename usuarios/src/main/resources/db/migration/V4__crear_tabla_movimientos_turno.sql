CREATE TABLE movimientos_turno (
    id_movimiento BIGINT AUTO_INCREMENT PRIMARY KEY,
    turno_id BIGINT NOT NULL,
    tipo VARCHAR(40) NOT NULL,
    valor_anterior VARCHAR(255),
    valor_nuevo VARCHAR(255),
    fecha_hora DATETIME NOT NULL,

    CONSTRAINT fk_movimiento_turno
        FOREIGN KEY (turno_id)
        REFERENCES turnos_observador(id_turno)
);

CREATE INDEX idx_movimientos_turno
ON movimientos_turno(turno_id, fecha_hora);