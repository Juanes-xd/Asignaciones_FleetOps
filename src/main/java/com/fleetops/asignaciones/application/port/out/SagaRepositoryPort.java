package com.fleetops.asignaciones.application.port.out;

import com.fleetops.asignaciones.domain.enums.AccionSaga;
import com.fleetops.asignaciones.domain.model.SagaRegistro;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SagaRepositoryPort {
    SagaRegistro guardar(SagaRegistro saga);
    Optional<SagaRegistro> buscarPorId(UUID id);
    List<SagaRegistro> buscarPendientesPorAccion(AccionSaga accion);
}
