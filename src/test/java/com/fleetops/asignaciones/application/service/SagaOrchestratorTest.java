package com.fleetops.asignaciones.application.service;

import com.fleetops.asignaciones.application.port.out.AsignacionRepositoryPort;
import com.fleetops.asignaciones.application.port.out.ConductorRepositoryPort;
import com.fleetops.asignaciones.application.port.out.EventPublisherPort;
import com.fleetops.asignaciones.application.port.out.SagaRepositoryPort;
import com.fleetops.asignaciones.domain.enums.EstadoConductor;
import com.fleetops.asignaciones.domain.enums.EstadoSaga;
import com.fleetops.asignaciones.domain.event.AsignacionCompletadaEvent;
import com.fleetops.asignaciones.domain.event.AsignacionFallidaEvent;
import com.fleetops.asignaciones.domain.model.Asignacion;
import com.fleetops.asignaciones.domain.model.Conductor;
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

import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SagaOrchestrator")
class SagaOrchestratorTest {

    @Mock SagaRepositoryPort sagaRepository;
    @Mock AsignacionRepositoryPort asignacionRepository;
    @Mock ConductorRepositoryPort conductorRepository;
    @Mock EventPublisherPort eventPublisher;

    @InjectMocks SagaOrchestrator orchestrator;

    private static final String TOPIC_COMPLETADA = "fleetops.asignaciones.completada";
    private static final String TOPIC_FALLIDA    = "fleetops.asignaciones.fallida";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(orchestrator, "topicCompletada", TOPIC_COMPLETADA);
        ReflectionTestUtils.setField(orchestrator, "topicFallida", TOPIC_FALLIDA);
    }

    @Test
    @DisplayName("confirmarVehiculo: dado saga pendiente, completa asignacion y publica evento")
    void confirmarVehiculo_dadoSagaPendiente_completaYPublicaEvento() {
        // Arrange
        UUID idSaga     = UUID.randomUUID();
        UUID idVehiculo = UUID.randomUUID();

        Conductor conductor = Conductor.builder().id(UUID.randomUUID()).build();
        Asignacion asignacion = Asignacion.builder()
                .id(UUID.randomUUID())
                .conductor(conductor)
                .build();
        SagaRegistro saga = SagaRegistro.builder()
                .id(idSaga)
                .asignacion(asignacion)
                .estado(EstadoSaga.PENDIENTE_CONFIRMACION_VEHICULO)
                .build();

        when(sagaRepository.buscarPorId(idSaga)).thenReturn(Optional.of(saga));
        when(asignacionRepository.buscarPorId(asignacion.getId()))
                .thenReturn(Optional.of(asignacion));
        when(asignacionRepository.guardar(any())).thenReturn(asignacion);
        when(sagaRepository.guardar(any())).thenReturn(saga);

        // Act
        orchestrator.confirmarVehiculo(idSaga, idVehiculo);

        // Assert
        assertThat(saga.getEstado()).isEqualTo(EstadoSaga.COMPLETADO);
        assertThat(saga.getSiguienteAccion()).isNull();
        assertThat(asignacion.getVehiculoId()).isEqualTo(idVehiculo);

        ArgumentCaptor<Object> eventoCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publicar(eq(TOPIC_COMPLETADA), eventoCaptor.capture());
        assertThat(eventoCaptor.getValue()).isInstanceOf(AsignacionCompletadaEvent.class);
    }

    @Test
    @DisplayName("confirmarVehiculo: dado saga ya completada, ignora la confirmacion")
    void confirmarVehiculo_dadoSagaYaCompletada_ignoraConfirmacion() {
        // Arrange
        UUID idSaga = UUID.randomUUID();
        SagaRegistro saga = SagaRegistro.builder()
                .id(idSaga)
                .estado(EstadoSaga.COMPLETADO)
                .build();
        when(sagaRepository.buscarPorId(idSaga)).thenReturn(Optional.of(saga));

        // Act
        orchestrator.confirmarVehiculo(idSaga, UUID.randomUUID());

        // Assert — no se modifica ni se publica nada
        verify(asignacionRepository, never()).guardar(any());
        verify(eventPublisher, never()).publicar(any(), any());
    }

    @Test
    @DisplayName("ejecutarCompensacion: libera conductor y publica evento AsignacionFallida")
    void ejecutarCompensacion_liberaConductorYPublicaEvento() {
        // Arrange
        UUID idSaga = UUID.randomUUID();
        Conductor conductor = Conductor.builder()
                .id(UUID.randomUUID())
                .estado(EstadoConductor.RESERVADO)
                .build();
        Asignacion asignacion = Asignacion.builder()
                .id(UUID.randomUUID())
                .conductor(conductor)
                .build();
        SagaRegistro saga = SagaRegistro.builder()
                .id(idSaga)
                .asignacion(asignacion)
                .estado(EstadoSaga.PENDIENTE_CONFIRMACION_VEHICULO)
                .maximoIntentos(3)
                .build();

        when(sagaRepository.buscarPorId(idSaga)).thenReturn(Optional.of(saga));
        when(conductorRepository.guardar(any())).thenReturn(conductor);
        when(sagaRepository.guardar(any())).thenReturn(saga);

        // Act
        orchestrator.ejecutarCompensacion(idSaga, "Vehiculo no disponible");

        // Assert
        assertThat(conductor.getEstado()).isEqualTo(EstadoConductor.DISPONIBLE);
        assertThat(saga.getEstado()).isEqualTo(EstadoSaga.FALLIDO);
        assertThat(saga.getMotivoFallo()).isEqualTo("Vehiculo no disponible");

        ArgumentCaptor<Object> eventoCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publicar(eq(TOPIC_FALLIDA), eventoCaptor.capture());
        assertThat(eventoCaptor.getValue()).isInstanceOf(AsignacionFallidaEvent.class);
    }

    @Test
    @DisplayName("confirmarVehiculo: dado saga inexistente, lanza NoSuchElementException")
    void confirmarVehiculo_dadoSagaInexistente_lanzaExcepcion() {
        // Arrange
        UUID idSaga = UUID.randomUUID();
        when(sagaRepository.buscarPorId(idSaga)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> orchestrator.confirmarVehiculo(idSaga, UUID.randomUUID()))
                .isInstanceOf(NoSuchElementException.class);
    }
}
