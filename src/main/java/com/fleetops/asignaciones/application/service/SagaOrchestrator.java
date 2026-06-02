package com.fleetops.asignaciones.application.service;

import com.fleetops.asignaciones.application.port.out.AsignacionRepositoryPort;
import com.fleetops.asignaciones.application.port.out.ConductorRepositoryPort;
import com.fleetops.asignaciones.application.port.out.EventPublisherPort;
import com.fleetops.asignaciones.application.port.out.SagaRepositoryPort;
import com.fleetops.asignaciones.domain.enums.EstadoSaga;
import com.fleetops.asignaciones.domain.event.AsignacionCompletadaEvent;
import com.fleetops.asignaciones.domain.event.AsignacionFallidaEvent;
import com.fleetops.asignaciones.domain.model.Asignacion;
import com.fleetops.asignaciones.domain.model.Conductor;
import com.fleetops.asignaciones.domain.model.SagaRegistro;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SagaOrchestrator {

    private final SagaRepositoryPort sagaRepository;
    private final AsignacionRepositoryPort asignacionRepository;
    private final ConductorRepositoryPort conductorRepository;
    private final EventPublisherPort eventPublisher;

    @Value("${asignaciones.kafka.topics.asignacion-completada}")
    private String topicCompletada;

    @Value("${asignaciones.kafka.topics.asignacion-fallida}")
    private String topicFallida;

    @Transactional
    public void confirmarVehiculo(UUID idSaga, UUID idVehiculo) {
        SagaRegistro saga = obtenerSaga(idSaga);

        if (!EstadoSaga.PENDIENTE_CONFIRMACION_VEHICULO.equals(saga.getEstado())) {
            log.warn("Confirmacion ignorada. Saga {} ya en estado {}", idSaga, saga.getEstado());
            return;
        }

        Asignacion asignacion = obtenerAsignacion(saga);
        asignacion.asignarVehiculo(idVehiculo);
        asignacionRepository.guardar(asignacion);

        saga.setVehiculoId(idVehiculo);
        saga.marcarCompletada();
        sagaRepository.guardar(saga);

        eventPublisher.publicar(topicCompletada, new AsignacionCompletadaEvent(
                saga.getId(),
                asignacion.getId(),
                idVehiculo,
                asignacion.getConductor().getId()
        ));

        log.info("Saga {} completada. Vehiculo {} asignado.", idSaga, idVehiculo);
    }

    @Transactional
    public void ejecutarCompensacion(UUID idSaga, String motivo) {
        SagaRegistro saga = obtenerSaga(idSaga);

        Conductor conductor = saga.getAsignacion().getConductor();
        conductor.liberar();
        conductorRepository.guardar(conductor);

        saga.marcarFallida(motivo);
        sagaRepository.guardar(saga);

        eventPublisher.publicar(topicFallida, new AsignacionFallidaEvent(
                saga.getId(),
                saga.getAsignacion().getId(),
                motivo
        ));

        log.warn("Saga {} fallida. Motivo: {}. Compensacion ejecutada.", idSaga, motivo);
    }

    private SagaRegistro obtenerSaga(UUID idSaga) {
        return sagaRepository.buscarPorId(idSaga)
                .orElseThrow(() -> new NoSuchElementException("Saga no encontrada: " + idSaga));
    }

    private Asignacion obtenerAsignacion(SagaRegistro saga) {
        return asignacionRepository.buscarPorId(saga.getAsignacion().getId())
                .orElseThrow(() -> new NoSuchElementException(
                        "Asignacion no encontrada para saga: " + saga.getId()));
    }
}
