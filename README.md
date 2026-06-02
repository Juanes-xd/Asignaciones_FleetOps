# FleetOps — Microservicio de Asignaciones

Microservicio responsable de coordinar la asignación de vehículos y conductores
dentro de la plataforma FleetOps. Implementado con **Arquitectura Hexagonal**,
**patrón SAGA orquestado** y comunicación asíncrona mediante **Apache Kafka**.

---

## Prerrequisitos

| Herramienta     | Versión mínima |
|-----------------|----------------|
| Docker          | 26.x           |
| Docker Compose  | v2.x (plugin)  |
| Java (local)    | 21 LTS         |
| Maven (local)   | 3.9.x          |

---

## Quick Start

```bash
# 1. Clonar el repositorio
git clone https://github.com/fleetops/asignaciones.git
cd asignaciones

# 2. Configurar variables de entorno
cp .env.example .env
# Editar .env con valores reales antes de continuar

# 3. Levantar todos los servicios
docker compose up --build
```

La API estará disponible en: `http://localhost:8080`
Swagger UI: `http://localhost:8080/swagger-ui.html`

---

## Flujo de ejemplo

### Crear una asignación

```bash
curl -X POST http://localhost:8080/asignaciones \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{
    "tipoVehiculo": "CAMION",
    "fechaInicio": "2026-07-01",
    "fechaFin": "2026-07-10",
    "emailContacto": "admin@fleetops.com"
  }'
```

Respuesta `202 Accepted`:
```json
{
  "idSaga": "uuid-de-la-saga",
  "idAsignacion": "uuid-de-la-asignacion",
  "mensaje": "Asignación en proceso. Consulte el estado con el id de saga."
}
```

### Consultar estado de la SAGA

```bash
curl http://localhost:8080/asignaciones/saga/{idSaga} \
  -H "Authorization: Bearer <token>"
```

---

## Tests unitarios (sin Docker)

```bash
# Ejecutar todos los tests
mvn test

# Ejecutar solo los tests de application layer
mvn test -pl . -Dtest="**/application/**/*Test"
```

---

## Cobertura de código

```bash
# Generar reporte de cobertura JaCoCo
mvn verify

# Ver reporte HTML
open target/site/jacoco/index.html
```

JaCoCo está configurado para exigir **100% de cobertura de líneas** en los paquetes
`domain` y `application`. El build falla si no se cumple.

---

## Estructura del proyecto

```
src/main/java/com/fleetops/asignaciones/
├── domain/              # Núcleo: entidades, enums, domain events (sin dependencias)
├── application/         # Puertos (in/out) + servicios que los implementan
└── infrastructure/      # Adapters: persistence, messaging (Kafka), web (REST), config
```

Ver el DAS (Documento de Arquitectura de Software) para el detalle completo.

---

## Topics Kafka

| Topic | Productor | Consumidor |
|-------|-----------|------------|
| `fleetops.vehiculos.solicitar` | Asignaciones | Vehículos |
| `fleetops.vehiculos.liberar` | Asignaciones | Vehículos |
| `fleetops.asignaciones.vehiculo.confirmado` | Vehículos | Asignaciones |
| `fleetops.asignaciones.vehiculo.fallido` | Vehículos | Asignaciones |
| `fleetops.incidentes.falla.mecanica` | Incidentes | Asignaciones |
| `fleetops.asignaciones.completada` | Asignaciones | (otros MS) |
| `fleetops.asignaciones.fallida` | Asignaciones | (otros MS) |

---

## Decisiones arquitectónicas clave

- **Arquitectura Hexagonal:** el dominio no tiene dependencias externas. Toda la
  infraestructura (Kafka, JPA, REST) se conecta al dominio a través de puertos.
- **SAGA Orquestado:** Asignaciones es el orquestador. Persiste el estado de la
  SAGA en PostgreSQL y coordina los pasos mediante el OutboxWorker.
- **Outbox Pattern:** garantiza que un evento Kafka se publique si y solo si el
  COMMIT local fue exitoso, eliminando inconsistencias ante caídas del servicio.
- **Comunicación asíncrona:** toda comunicación entre microservicios es via Kafka,
  eliminando el acoplamiento temporal del REST síncrono original.

---

## Limitaciones conocidas y próximos pasos

- **Vista de despliegue AWS EC2** no cubierta — el DAS tiene esa sección pendiente.
- **Integración con Incidentes** está completa en el consumer; el contrato exacto
  del mensaje depende del equipo de Incidentes.
- **Dead Letter Queue (DLQ):** se recomienda configurar un topic DLQ en Kafka para
  mensajes que fallen todos los reintentos del consumer.
- **Schema Registry:** para producción se recomienda Confluent Schema Registry con
  Avro en lugar de JSON puro, para evolución segura de contratos de mensajes.
- **Autenticación entre microservicios:** los consumers Kafka no validan JWT; en
  producción considerar mTLS o SASL para seguridad del broker.
