package com.fleetops.asignaciones.application.service;

import com.fleetops.asignaciones.application.port.in.CrearAsignacionUseCase;
import com.fleetops.asignaciones.application.port.out.AsignacionRepositoryPort;
import com.fleetops.asignaciones.application.port.out.ConductorRepositoryPort;
import com.fleetops.asignaciones.application.port.out.SagaRepositoryPort;
import com.fleetops.asignaciones.domain.enums.AccionSaga;
import com.fleetops.asignaciones.domain.enums.EstadoSaga;
import com.fleetops.asignaciones.domain.model.Asignacion;
import com.fleetops.asignaciones.domain.model.Conductor;
import com.fleetops.asignaciones.domain.model.SagaRegistro;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

/**
 * Implementa únicamente CrearAsignacionUseCase.
 * Separado de ConsultarSagaService para evitar ambigüedad en tipos Result
 * y respetar el principio de responsabilidad única (SRP).
 */
@Service
@RequiredArgsConstructor
public class AsignacionService implements CrearAsignacionUseCase {

    private final ConductorRepositoryPort conductorRepository;
    private final AsignacionRepositoryPort asignacionRepository;
    private final SagaRepositoryPort sagaRepository;

    @Value("${asignaciones.saga.maximo-intentos:3}")
    private int maximoIntentos;

    @Override
    @Transactional
    public CrearAsignacionUseCase.Result ejecutar(CrearAsignacionUseCase.Command command) {
        Conductor conductor = conductorRepository
                .buscarDisponiblePorTipoVehiculo(command.tipoVehiculo())
                .orElseThrow(() -> new NoSuchElementException(
                        "No hay conductor disponible para tipo: " + command.tipoVehiculo()));

        conductor.reservar();
        conductorRepository.guardar(conductor);

        Asignacion asignacion = Asignacion.builder()
                .conductor(conductor)
                .tipoVehiculo(command.tipoVehiculo())
                .fechaInicio(command.fechaInicio())
                .fechaFin(command.fechaFin())
                .emailContacto(command.emailContacto())
                .build();
        asignacion = asignacionRepository.guardar(asignacion);

        SagaRegistro saga = SagaRegistro.builder()
                .asignacion(asignacion)
                .estado(EstadoSaga.PENDIENTE_CONFIRMACION_VEHICULO)
                .siguienteAccion(AccionSaga.SOLICITAR_VEHICULO)
                .maximoIntentos(maximoIntentos)
                .build();
        saga = sagaRepository.guardar(saga);

        return new CrearAsignacionUseCase.Result(saga.getId(), asignacion.getId());
    }
}