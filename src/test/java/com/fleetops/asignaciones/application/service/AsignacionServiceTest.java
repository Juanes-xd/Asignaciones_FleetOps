package com.fleetops.asignaciones.application.service;

import com.fleetops.asignaciones.application.port.in.ConsultarSagaUseCase;
import com.fleetops.asignaciones.application.port.in.CrearAsignacionUseCase;
import com.fleetops.asignaciones.application.port.out.AsignacionRepositoryPort;
import com.fleetops.asignaciones.application.port.out.ConductorRepositoryPort;
import com.fleetops.asignaciones.application.port.out.SagaRepositoryPort;
import com.fleetops.asignaciones.domain.enums.EstadoConductor;
import com.fleetops.asignaciones.domain.enums.EstadoSaga;
import com.fleetops.asignaciones.domain.model.Asignacion;
import com.fleetops.asignaciones.domain.model.Conductor;
import com.fleetops.asignaciones.domain.model.SagaRegistro;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AsignacionService")
class AsignacionServiceTest {

    @Mock ConductorRepositoryPort conductorRepository;
    @Mock AsignacionRepositoryPort asignacionRepository;
    @Mock SagaRepositoryPort sagaRepository;

    @InjectMocks AsignacionService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "maximoIntentos", 3);
    }

    // ── CrearAsignacionUseCase ────────────────────────────────────────────────

    @Test
    @DisplayName("ejecutar: dado conductor disponible, crea asignacion y saga con estado PENDIENTE")
    void ejecutar_dadoConductorDisponible_creaAsignacionYSaga() {
        // Arrange
        Conductor conductor = Conductor.builder()
                .id(UUID.randomUUID())
                .tipoVehiculo("CAMION")
                .estado(EstadoConductor.DISPONIBLE)
                .build();

        Asignacion asignacionGuardada = Asignacion.builder()
                .id(UUID.randomUUID())
                .conductor(conductor)
                .build();

        SagaRegistro sagaGuardada = SagaRegistro.builder()
                .id(UUID.randomUUID())
                .asignacion(asignacionGuardada)
                .estado(EstadoSaga.PENDIENTE_CONFIRMACION_VEHICULO)
                .build();

        when(conductorRepository.buscarDisponiblePorTipoVehiculo("CAMION"))
                .thenReturn(Optional.of(conductor));
        when(conductorRepository.guardar(any())).thenReturn(conductor);
        when(asignacionRepository.guardar(any())).thenReturn(asignacionGuardada);
        when(sagaRepository.guardar(any())).thenReturn(sagaGuardada);

        CrearAsignacionUseCase.Command command = new CrearAsignacionUseCase.Command(
                "CAMION",
                LocalDate.now().plusDays(1),
                LocalDate.now().plusDays(5),
                "test@fleetops.com"
        );

        // Act
        CrearAsignacionUseCase.Result result = service.ejecutar(command);

        // Assert
        assertThat(result.idSaga()).isEqualTo(sagaGuardada.getId());
        assertThat(result.idAsignacion()).isEqualTo(asignacionGuardada.getId());
        assertThat(conductor.getEstado()).isEqualTo(EstadoConductor.RESERVADO);

        verify(conductorRepository).guardar(conductor);
        verify(asignacionRepository).guardar(any(Asignacion.class));
        verify(sagaRepository).guardar(any(SagaRegistro.class));
    }

    @Test
    @DisplayName("ejecutar: dado ningún conductor disponible, lanza NoSuchElementException")
    void ejecutar_dadoNingunConductorDisponible_lanzaExcepcion() {
        // Arrange
        when(conductorRepository.buscarDisponiblePorTipoVehiculo("MOTO"))
                .thenReturn(Optional.empty());

        CrearAsignacionUseCase.Command command = new CrearAsignacionUseCase.Command(
                "MOTO",
                LocalDate.now().plusDays(1),
                LocalDate.now().plusDays(3),
                "test@fleetops.com"
        );

        // Act & Assert
        assertThatThrownBy(() -> service.ejecutar(command))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("MOTO");

        verify(asignacionRepository, never()).guardar(any());
        verify(sagaRepository, never()).guardar(any());
    }

    // ── ConsultarSagaUseCase ──────────────────────────────────────────────────

    @Test
    @DisplayName("consultar: dado idSaga existente, retorna estado de saga")
    void consultar_dadoIdSagaExistente_retornaEstado() {
        // Arrange
        UUID idSaga = UUID.randomUUID();
        Asignacion asignacion = Asignacion.builder().id(UUID.randomUUID()).build();
        SagaRegistro saga = SagaRegistro.builder()
                .id(idSaga)
                .asignacion(asignacion)
                .estado(EstadoSaga.COMPLETADO)
                .vehiculoId(UUID.randomUUID())
                .build();

        when(sagaRepository.buscarPorId(idSaga)).thenReturn(Optional.of(saga));

        // Act
        ConsultarSagaUseCase.Result result = service.consultar(idSaga);

        // Assert
        assertThat(result.idSaga()).isEqualTo(idSaga);
        assertThat(result.estado()).isEqualTo(EstadoSaga.COMPLETADO);
        assertThat(result.vehiculoId()).isEqualTo(saga.getVehiculoId());
    }

    @Test
    @DisplayName("consultar: dado idSaga inexistente, lanza NoSuchElementException")
    void consultar_dadoIdSagaInexistente_lanzaExcepcion() {
        // Arrange
        UUID idSaga = UUID.randomUUID();
        when(sagaRepository.buscarPorId(idSaga)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> service.consultar(idSaga))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining(idSaga.toString());
    }
}
