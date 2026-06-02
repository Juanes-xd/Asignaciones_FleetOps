package com.fleetops.asignaciones.application.service;

import com.fleetops.asignaciones.application.port.out.EventPublisherPort;
import com.fleetops.asignaciones.application.port.out.SagaRepositoryPort;
import com.fleetops.asignaciones.domain.enums.AccionSaga;
import com.fleetops.asignaciones.domain.event.VehiculoLiberadoEvent;
import com.fleetops.asignaciones.domain.event.VehiculoSolicitadoEvent;
import com.fleetops.asignaciones.domain.model.SagaRegistro;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxWorker {

    private final SagaRepositoryPort sagaRepository;
    private final EventPublisherPort eventPublisher;

    @Value("${asignaciones.kafka.topics.vehiculos-solicitar}")
    private String topicSolicitarVehiculo;

    @Value("${asignaciones.kafka.topics.vehiculos-liberar}")
    private String topicLiberarVehiculo;

    @Scheduled(fixedDelayString = "${asignaciones.outbox.polling-ms:10000}")
    @Transactional
    public void procesarPendientes() {
        procesarAccion(AccionSaga.SOLICITAR_VEHICULO);
        procesarAccion(AccionSaga.LIBERAR_VEHICULO);
    }

    void procesarAccion(AccionSaga accion) {
        List<SagaRegistro> pendientes = sagaRepository.buscarPendientesPorAccion(accion);

        for (SagaRegistro saga : pendientes) {
            try {
                publicarEventoParaAccion(saga, accion);
                saga.incrementarIntentos();
                sagaRepository.guardar(saga);
                log.info("Evento publicado para saga {} accion {}", saga.getId(), accion);
            } catch (Exception ex) {
                log.error("Error publicando evento saga {} accion {}: {}",
                        saga.getId(), accion, ex.getMessage());
            }
        }
    }

    private void publicarEventoParaAccion(SagaRegistro saga, AccionSaga accion) {
        switch (accion) {
            case SOLICITAR_VEHICULO -> {
                var asignacion = saga.getAsignacion();
                eventPublisher.publicar(topicSolicitarVehiculo, new VehiculoSolicitadoEvent(
                        saga.getId(),
                        asignacion.getId(),
                        asignacion.getTipoVehiculo(),
                        asignacion.getFechaInicio(),
                        asignacion.getFechaFin()
                ));
            }
            case LIBERAR_VEHICULO -> eventPublisher.publicar(topicLiberarVehiculo,
                    new VehiculoLiberadoEvent(saga.getId(), saga.getVehiculoId()));
        }
    }
}
