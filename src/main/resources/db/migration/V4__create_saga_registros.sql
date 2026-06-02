CREATE TABLE saga_registros (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    asignacion_id    UUID        REFERENCES asignaciones(id),
    estado           VARCHAR(60) NOT NULL,
    siguiente_accion VARCHAR(60),
    vehiculo_id      UUID,
    intentos         INT         NOT NULL DEFAULT 0,
    maximo_intentos  INT         NOT NULL DEFAULT 3,
    motivo_fallo     TEXT,
    creada_en        TIMESTAMP   NOT NULL DEFAULT NOW(),
    actualizada_en   TIMESTAMP   NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_saga_accion ON saga_registros (siguiente_accion)
    WHERE siguiente_accion IS NOT NULL;
