package com.fleetops.asignaciones.application.service;

import com.fleetops.asignaciones.application.port.in.ProcesarFallaMecanicaUseCase;
import com.fleetops.asignaciones.application.port.out.AsignacionRepositoryPort;
import com.fleetops.asignaciones.application.port.out.ConductorRepositoryPort;
import com.fleetops.asignaciones.application.port.out.SagaRepositoryPort;
import com.fleetops.asignaciones.domain.enums.AccionSaga;
import com.fleetops.asignaciones.domain.enums.EstadoSaga;
import com.fleetops.asignaciones.domain.event.FallaMecanicaRecibidaEvent;
import com.fleetops.asignaciones.domain.model.Asignacion;
import com.fleetops.asignaciones.domain.model.Conductor;
import com.fleetops.asignaciones.domain.model.SagaRegistro;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReasignacionService implements ProcesarFallaMecanicaUseCase {

    private final AsignacionRepositoryPort asignacionRepository;
    private final ConductorRepositoryPort conductorRepository;
    private final SagaRepositoryPort sagaRepository;

    @Value("${asignaciones.saga.maximo-intentos:3}")
    private int maximoIntentos;

    @Override
    @Transactional
    public void procesar(FallaMecanicaRecibidaEvent evento) {
        log.info("Procesando falla mecanica para asignacion {}", evento.idAsignacion());

        Asignacion asignacion = asignacionRepository
                .buscarPorId(evento.idAsignacion())
                .orElseThrow(() -> new NoSuchElementException(
                        "Asignacion no encontrada: " + evento.idAsignacion()));

        Conductor conductor = asignacion.getConductor();
        conductor.liberar();
        conductorRepository.guardar(conductor);

        SagaRegistro saga = SagaRegistro.builder()
                .asignacion(asignacion)
                .estado(EstadoSaga.PENDIENTE_CONFIRMACION_VEHICULO)
                .siguienteAccion(AccionSaga.LIBERAR_VEHICULO)
                .vehiculoId(evento.idVehiculo())
                .maximoIntentos(maximoIntentos)
                .build();
        sagaRepository.guardar(saga);

        log.info("SAGA de reasignacion iniciada {} para incidente {}",
                saga.getId(), evento.idIncidente());
    }
}
