
CREATE TABLE turnos_observador (
    id_turno BIGINT AUTO_INCREMENT PRIMARY KEY,

    observador_id BIGINT NOT NULL,
    acceso_id BIGINT NOT NULL,

    dias_semana VARCHAR(20) NOT NULL,
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,

    activo BOOLEAN NOT NULL DEFAULT TRUE,

    CONSTRAINT fk_turno_observador
        FOREIGN KEY (observador_id)
        REFERENCES usuarios(id_usuario),

    CONSTRAINT chk_horario_turno
        CHECK (hora_inicio < hora_fin)
);

CREATE INDEX idx_turnos_observador
ON turnos_observador(observador_id, activo);


-- Excepciones que afectan solo a un día
CREATE TABLE excepciones_turno (
    id_excepcion BIGINT AUTO_INCREMENT PRIMARY KEY,

    turno_id BIGINT NOT NULL,
    fecha DATE NOT NULL,

    acceso_id_ajustado BIGINT NULL,
    hora_inicio_ajustada TIME NULL,
    hora_fin_ajustada TIME NULL,

    finalizado_en DATETIME NULL,

    CONSTRAINT fk_excepcion_turno
        FOREIGN KEY (turno_id)
        REFERENCES turnos_observador(id_turno),

    CONSTRAINT uq_excepcion_turno_fecha
        UNIQUE (turno_id, fecha)
);

CREATE INDEX idx_excepciones_fecha
ON excepciones_turno(fecha);
