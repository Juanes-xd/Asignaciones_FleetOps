package com.fleetops.asignaciones.infrastructure.messaging.dto;

import java.util.UUID;

/**
 * Mensaje de respuesta del microservicio de Vehículos.
 * Puede indicar confirmación o rechazo de la solicitud de vehículo.
 * topic: fleetops.asignaciones.vehiculo.confirmado
 *        fleetops.asignaciones.vehiculo.fallido
 */
public record VehiculoConfirmadoMessage(
        UUID idSaga,
        UUID idVehiculo,
        boolean exitoso,
        String motivoFallo
) {}
