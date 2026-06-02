package com.fleetops.asignaciones.application.service;

import com.fleetops.asignaciones.application.port.out.EventPublisherPort;
import com.fleetops.asignaciones.application.port.out.SagaRepositoryPort;
import com.fleetops.asignaciones.domain.enums.AccionSaga;
import com.fleetops.asignaciones.domain.model.Asignacion;
import com.fleetops.asignaciones.domain.model.SagaRegistro;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxWorker")
class OutboxWorkerTest {

    @Mock SagaRepositoryPort sagaRepository;
    @Mock EventPublisherPort eventPublisher;

    @InjectMocks OutboxWorker worker;

    private static final String TOPIC_SOLICITAR = "fleetops.vehiculos.solicitar";
    private static final String TOPIC_LIBERAR   = "fleetops.vehiculos.liberar";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(worker, "topicSolicitarVehiculo", TOPIC_SOLICITAR);
        ReflectionTestUtils.setField(worker, "topicLiberarVehiculo", TOPIC_LIBERAR);
    }

    @Test
    @DisplayName("procesarAccion: dado saga con SOLICITAR_VEHICULO pendiente, publica evento y guarda intento")
    void procesarAccion_dadoSagaSolicitarVehiculo_publicaEventoEIncrementa() {
        // Arrange
        Asignacion asignacion = Asignacion.builder()
                .id(UUID.randomUUID())
                .tipoVehiculo("CAMION")
                .fechaInicio(LocalDate.now().plusDays(1))
                .fechaFin(LocalDate.now().plusDays(5))
                .build();

        SagaRegistro saga = SagaRegistro.builder()
                .id(UUID.randomUUID())
                .asignacion(asignacion)
                .siguienteAccion(AccionSaga.SOLICITAR_VEHICULO)
                .intentos(0)
                .maximoIntentos(3)
                .build();

        when(sagaRepository.buscarPendientesPorAccion(AccionSaga.SOLICITAR_VEHICULO))
                .thenReturn(List.of(saga));
        when(sagaRepository.guardar(any())).thenReturn(saga);

        // Act
        worker.procesarAccion(AccionSaga.SOLICITAR_VEHICULO);

        // Assert
        verify(eventPublisher).publicar(eq(TOPIC_SOLICITAR), any());
        verify(sagaRepository).guardar(saga);
        assertThat(saga.getIntentos()).isEqualTo(1);
    }

    @Test
    @DisplayName("procesarAccion: dado saga con LIBERAR_VEHICULO pendiente, publica evento de liberacion")
    void procesarAccion_dadoSagaLiberarVehiculo_publicaEventoLiberacion() {
        // Arrange
        UUID idVehiculo = UUID.randomUUID();
        SagaRegistro saga = SagaRegistro.builder()
                .id(UUID.randomUUID())
                .asignacion(Asignacion.builder().id(UUID.randomUUID()).build())
                .siguienteAccion(AccionSaga.LIBERAR_VEHICULO)
                .vehiculoId(idVehiculo)
                .intentos(0)
                .maximoIntentos(3)
                .build();

        when(sagaRepository.buscarPendientesPorAccion(AccionSaga.LIBERAR_VEHICULO))
                .thenReturn(List.of(saga));
        when(sagaRepository.guardar(any())).thenReturn(saga);

        // Act
        worker.procesarAccion(AccionSaga.LIBERAR_VEHICULO);

        // Assert
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publicar(eq(TOPIC_LIBERAR), captor.capture());
        assertThat(captor.getValue().toString()).contains(idVehiculo.toString());
    }

    @Test
    @DisplayName("procesarAccion: dado falla en publicar, continua con siguiente saga sin lanzar excepcion")
    void procesarAccion_dadoFallaAlPublicar_continuaSinLanzarExcepcion() {
        // Arrange
        SagaRegistro saga = SagaRegistro.builder()
                .id(UUID.randomUUID())
                .asignacion(Asignacion.builder()
                        .id(UUID.randomUUID())
                        .tipoVehiculo("CAMION")
                        .fechaInicio(LocalDate.now().plusDays(1))
                        .fechaFin(LocalDate.now().plusDays(5))
                        .build())
                .siguienteAccion(AccionSaga.SOLICITAR_VEHICULO)
                .intentos(0)
                .maximoIntentos(3)
                .build();

        when(sagaRepository.buscarPendientesPorAccion(AccionSaga.SOLICITAR_VEHICULO))
                .thenReturn(List.of(saga));
        doThrow(new RuntimeException("Kafka no disponible"))
                .when(eventPublisher).publicar(any(), any());

        // Act — no debe lanzar excepcion
        worker.procesarAccion(AccionSaga.SOLICITAR_VEHICULO);

        // Assert — no guarda si falló la publicación
        verify(sagaRepository, never()).guardar(any());
    }

    @Test
    @DisplayName("procesarPendientes: procesa ambas acciones en cada ciclo")
    void procesarPendientes_procesaAmbosAcciones() {
        // Arrange
        when(sagaRepository.buscarPendientesPorAccion(any())).thenReturn(List.of());

        // Act
        worker.procesarPendientes();

        // Assert
        verify(sagaRepository).buscarPendientesPorAccion(AccionSaga.SOLICITAR_VEHICULO);
        verify(sagaRepository).buscarPendientesPorAccion(AccionSaga.LIBERAR_VEHICULO);
    }
}
