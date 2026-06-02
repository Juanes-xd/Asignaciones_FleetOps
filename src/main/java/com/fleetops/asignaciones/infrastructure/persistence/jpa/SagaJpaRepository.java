package com.fleetops.asignaciones.infrastructure.persistence.jpa;

import com.fleetops.asignaciones.domain.enums.AccionSaga;
import com.fleetops.asignaciones.domain.model.SagaRegistro;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.UUID;

public interface SagaJpaRepository extends JpaRepository<SagaRegistro, UUID> {

    @Query("""
        SELECT s FROM SagaRegistro s
        WHERE s.siguienteAccion = :accion
          AND s.intentos < s.maximoIntentos
        """)
    List<SagaRegistro> findPendientesPorAccion(@Param("accion") AccionSaga accion);
}
