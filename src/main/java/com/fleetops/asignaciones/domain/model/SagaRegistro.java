package com.fleetops.asignaciones.domain.model;

import com.fleetops.asignaciones.domain.enums.AccionSaga;
import com.fleetops.asignaciones.domain.enums.EstadoSaga;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "saga_registros")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SagaRegistro {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asignacion_id")
    private Asignacion asignacion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoSaga estado;

    @Enumerated(EnumType.STRING)
    @Column(name = "siguiente_accion")
    private AccionSaga siguienteAccion;

    @Column(name = "vehiculo_id")
    private UUID vehiculoId;

    @Column(name = "intentos", nullable = false)
    private int intentos;

    @Column(name = "maximo_intentos", nullable = false)
    private int maximoIntentos;

    @Column(name = "motivo_fallo")
    private String motivoFallo;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    @Column(name = "actualizada_en")
    private LocalDateTime actualizadaEn;

    @PrePersist
    protected void onCreate() {
        this.creadaEn = LocalDateTime.now();
        this.actualizadaEn = LocalDateTime.now();
        this.intentos = 0;
    }

    @PreUpdate
    protected void onUpdate() {
        this.actualizadaEn = LocalDateTime.now();
    }

    public boolean puedeReintentar() {
        return intentos < maximoIntentos;
    }

    public void incrementarIntentos() {
        this.intentos++;
    }

    public void marcarFallida(String motivo) {
        this.estado = EstadoSaga.FALLIDO;
        this.siguienteAccion = AccionSaga.LIBERAR_VEHICULO;
        this.motivoFallo = motivo;
    }

    public void marcarCompletada() {
        this.estado = EstadoSaga.COMPLETADO;
        this.siguienteAccion = null;
    }
}
