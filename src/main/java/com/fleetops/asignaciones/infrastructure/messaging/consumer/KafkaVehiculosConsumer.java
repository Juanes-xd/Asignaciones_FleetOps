package com.fleetops.asignaciones.infrastructure.messaging.consumer;

import com.fleetops.asignaciones.application.service.SagaOrchestrator;
import com.fleetops.asignaciones.infrastructure.messaging.dto.VehiculoConfirmadoMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaVehiculosConsumer {

    private final SagaOrchestrator sagaOrchestrator;

    /**
     * Driving adapter: escucha la respuesta de Vehículos tras solicitar un vehículo.
     * Si exitoso → confirma el vehículo en la SAGA.
     * Si fallido → ejecuta compensación.
     */
    @KafkaListener(
            topics = {
                "${asignaciones.kafka.topics.vehiculos-confirmado}",
                "${asignaciones.kafka.topics.vehiculos-fallido}"
            },
            groupId = "${asignaciones.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onVehiculoRespuesta(VehiculoConfirmadoMessage mensaje, Acknowledgment ack) {
        log.info("Respuesta de Vehiculos recibida. Saga: {} Exitoso: {}",
                mensaje.idSaga(), mensaje.exitoso());
        try {
            if (mensaje.exitoso()) {
                sagaOrchestrator.confirmarVehiculo(mensaje.idSaga(), mensaje.idVehiculo());
            } else {
                sagaOrchestrator.ejecutarCompensacion(mensaje.idSaga(), mensaje.motivoFallo());
            }
            ack.acknowledge();
        } catch (Exception ex) {
            log.error("Error procesando respuesta de Vehiculos para saga {}: {}",
                    mensaje.idSaga(), ex.getMessage());
        }
    }
}
