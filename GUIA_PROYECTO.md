# Guía completa del proyecto — FleetOps Asignaciones

Esta guía explica desde cero cómo correr el proyecto, cómo probarlo y qué hace cada archivo. No asume conocimiento previo del código.

---

## Tabla de contenido

1. [¿Qué hace este microservicio?](#1-qué-hace-este-microservicio)
2. [¿Qué necesitas instalar?](#2-qué-necesitas-instalar)
3. [Configuración inicial](#3-configuración-inicial)
4. [Cómo correr el proyecto](#4-cómo-correr-el-proyecto)
5. [Cómo probar que funciona](#5-cómo-probar-que-funciona)
6. [Cómo correr los tests](#6-cómo-correr-los-tests)
7. [Flujo completo de la aplicación](#7-flujo-completo-de-la-aplicación)
8. [Qué hace cada carpeta](#8-qué-hace-cada-carpeta)
9. [Qué hace cada archivo](#9-qué-hace-cada-archivo)
10. [Preguntas frecuentes](#10-preguntas-frecuentes)

---

## 1. ¿Qué hace este microservicio?

Este microservicio gestiona la **asignación de vehículos y conductores** dentro de la plataforma FleetOps. Cuando alguien solicita un vehículo, el microservicio:

1. Busca un conductor disponible del tipo correcto.
2. Lo reserva temporalmente.
3. Le pide un vehículo al microservicio de Vehículos enviando un **evento Kafka**.
4. Espera la respuesta. Si todo sale bien, confirma la asignación. Si algo falla, revierte todo (libera el conductor y el vehículo).

También escucha eventos del microservicio de Incidentes. Si un vehículo tiene una falla mecánica, inicia automáticamente un proceso de reasignación.

El proceso de coordinación entre servicios se maneja con el **patrón SAGA**, que garantiza que aunque falle algo en el camino, el sistema queda en un estado consistente.

---

## 2. ¿Qué necesitas instalar?

| Herramienta | Versión mínima | Para qué se usa |
|-------------|----------------|-----------------|
| [Docker Desktop](https://www.docker.com/products/docker-desktop/) | 26.x | Correr la base de datos y Kafka en contenedores |
| [Docker Compose](https://docs.docker.com/compose/) | v2.x | Orquestar todos los servicios juntos |
| [Java JDK](https://adoptium.net/) | 21 LTS | Compilar y correr el código (solo si corres sin Docker) |
| [Maven](https://maven.apache.org/download.cgi) | 3.9.x | Gestionar dependencias y compilar (solo si corres sin Docker) |

Para verificar que los tienes instalados:

```bash
docker --version
docker compose version
java --version
mvn --version
```

---

## 3. Configuración inicial

### Paso 1 — Clonar el repositorio

```bash
git clone https://github.com/fleetops/asignaciones.git
cd asignaciones
```

### Paso 2 — Crear el archivo de variables de entorno

El proyecto no tiene ninguna contraseña o configuración escrita en el código. Todo se lee desde un archivo `.env`. Hay un archivo de ejemplo llamado `.env.example` que muestra qué variables necesitas:

```bash
cp .env.example .env
```

### Paso 3 — Editar el archivo `.env`

Abre el archivo `.env` con cualquier editor de texto y completa los valores:

```env
# Base de datos
DB_NAME=fleetops_asignaciones
DB_USERNAME=fleetops_user
DB_PASSWORD=una_contrasena_segura_aqui

# Puerto del servidor
SERVER_PORT=8080

# Seguridad JWT (mínimo 32 caracteres)
JWT_SECRET=mi_secreto_super_seguro_de_32_caracteres_minimo

# Kafka
KAFKA_EXTERNAL_PORT=9092
KAFKA_CONSUMER_GROUP_ID=asignaciones-group

# Topics de Kafka (puedes dejar los valores por defecto)
KAFKA_TOPIC_VEHICULOS_SOLICITAR=fleetops.vehiculos.solicitar
KAFKA_TOPIC_VEHICULOS_LIBERAR=fleetops.vehiculos.liberar
KAFKA_TOPIC_VEHICULOS_CONFIRMADO=fleetops.asignaciones.vehiculo.confirmado
KAFKA_TOPIC_VEHICULOS_FALLIDO=fleetops.asignaciones.vehiculo.fallido
KAFKA_TOPIC_INCIDENTES_FALLA=fleetops.incidentes.falla.mecanica
KAFKA_TOPIC_ASIGNACION_COMPLETADA=fleetops.asignaciones.completada
KAFKA_TOPIC_ASIGNACION_FALLIDA=fleetops.asignaciones.fallida

# Configuración SAGA
SAGA_MAX_INTENTOS=3
OUTBOX_POLLING_MS=10000
```

> **Importante:** el archivo `.env` está en el `.gitignore`, nunca se sube al repositorio. Solo el `.env.example` (sin contraseñas reales) se versiona.

---

## 4. Cómo correr el proyecto

### Opción A — Con Docker (recomendado)

Este comando levanta todo: PostgreSQL, Zookeeper, Kafka y el microservicio.

```bash
docker compose up --build
```

La primera vez tarda más porque descarga las imágenes y compila el código. Las siguientes veces es más rápido.

Para detener todo:

```bash
docker compose down
```

Para detener y borrar los datos de la base de datos:

```bash
docker compose down -v
```

Para ver los logs de un servicio específico:

```bash
docker compose logs -f asignaciones
docker compose logs -f kafka
docker compose logs -f postgres
```

### Opción B — Solo la infraestructura en Docker y el código local

Útil cuando estás desarrollando y quieres hacer cambios rápido sin recompilar el contenedor.

```bash
# Levantar solo PostgreSQL, Zookeeper y Kafka
docker compose up postgres zookeeper kafka

# En otra terminal, correr el microservicio con Maven
mvn spring-boot:run
```

### Verificar que está corriendo

Una vez levantado, abre en el navegador:

- **Swagger UI (documentación interactiva de la API):** http://localhost:8080/swagger-ui.html
- **Health check:** http://localhost:8080/actuator/health
- **Métricas:** http://localhost:8080/actuator/metrics

---

## 5. Cómo probar que funciona

### Obtener un token JWT

Los endpoints están protegidos con JWT. Para pruebas, puedes generar un token en [jwt.io](https://jwt.io) usando el mismo `JWT_SECRET` que pusiste en el `.env`.

### Crear una asignación

```bash
curl -X POST http://localhost:8080/asignaciones \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer TU_TOKEN_JWT_AQUI" \
  -d '{
    "tipoVehiculo": "CAMION",
    "fechaInicio": "2026-07-01",
    "fechaFin": "2026-07-10",
    "emailContacto": "coordinador@fleetops.com"
  }'
```

**Respuesta esperada (202 Accepted):**

```json
{
  "idSaga": "550e8400-e29b-41d4-a716-446655440000",
  "idAsignacion": "6ba7b810-9dad-11d1-80b4-00c04fd430c8",
  "mensaje": "Asignación en proceso. Consulte el estado con el id de saga."
}
```

El `202 Accepted` significa que la solicitud fue recibida y el proceso continúa de forma asíncrona. Guarda el `idSaga` para consultar el resultado.

### Consultar el estado de la SAGA

```bash
curl http://localhost:8080/asignaciones/saga/550e8400-e29b-41d4-a716-446655440000 \
  -H "Authorization: Bearer TU_TOKEN_JWT_AQUI"
```

**Respuesta si todo salió bien:**

```json
{
  "idSaga": "550e8400-e29b-41d4-a716-446655440000",
  "estado": "COMPLETADO",
  "vehiculoId": "uuid-del-vehiculo-asignado",
  "motivoFallo": null
}
```

**Respuesta si algo falló:**

```json
{
  "idSaga": "550e8400-e29b-41d4-a716-446655440000",
  "estado": "FALLIDO",
  "vehiculoId": null,
  "motivoFallo": "No hay vehículo disponible del tipo solicitado"
}
```

### Probar manualmente los eventos Kafka

Puedes enviar eventos directamente a Kafka usando las herramientas de línea de comandos incluidas en el contenedor:

```bash
# Entrar al contenedor de Kafka
docker exec -it fleetops-kafka bash

# Publicar un evento de confirmación de vehículo
kafka-console-producer \
  --bootstrap-server localhost:29092 \
  --topic fleetops.asignaciones.vehiculo.confirmado

# Escribe este JSON y presiona Enter:
{"idSaga":"uuid-de-tu-saga","idVehiculo":"uuid-del-vehiculo","exitoso":true,"motivoFallo":null}

# Ver todos los mensajes en un topic
kafka-console-consumer \
  --bootstrap-server localhost:29092 \
  --topic fleetops.vehiculos.solicitar \
  --from-beginning
```

---

## 6. Cómo correr los tests

### Correr todos los tests

```bash
mvn test
```

### Correr un test específico

```bash
mvn test -Dtest=AsignacionServiceTest
mvn test -Dtest=SagaOrchestratorTest
```

### Generar el reporte de cobertura

```bash
mvn verify
```

Esto corre los tests y genera un reporte HTML de cobertura de código. Al terminar ábrelo en el navegador:

```bash
# En Mac
open target/site/jacoco/index.html

# En Linux
xdg-open target/site/jacoco/index.html

# En Windows
start target/site/jacoco/index.html
```

El reporte muestra qué líneas de código están cubiertas por los tests. El proyecto está configurado para **fallar si la cobertura en `domain` y `application` es menor al 100%.**

---

## 7. Flujo completo de la aplicación

### Flujo 1 — Crear una asignación (camino feliz)

```
[Admin] POST /asignaciones
    │
    ▼
[AsignacionController]          ← Driving adapter: recibe el request HTTP
    │ llama al puerto de entrada
    ▼
[CrearAsignacionUseCase]        ← Puerto: interface que define el contrato
    │ implementado por
    ▼
[AsignacionService]             ← Servicio de aplicación: orquesta la lógica
    │ 1. Busca conductor disponible
    │ 2. conductor.reservar()   ← Lógica de negocio en el dominio
    │ 3. Guarda Asignacion
    │ 4. Crea SagaRegistro con estado PENDIENTE_CONFIRMACION_VEHICULO
    │    y siguienteAccion = SOLICITAR_VEHICULO
    │
    ▼
[PostgreSQL]                    ← Todo en una sola transacción ACID

[Cliente recibe] → 202 Accepted + idSaga

    ↓ (10 segundos después, el OutboxWorker se activa)

[OutboxWorker] @Scheduled       ← Driving adapter: despertado por Spring scheduler
    │ Busca sagas con siguienteAccion = SOLICITAR_VEHICULO
    │ llama al puerto de salida
    ▼
[EventPublisherPort]            ← Puerto: interface de salida
    │ implementado por
    ▼
[KafkaEventPublisherAdapter]    ← Driven adapter: publica en Kafka
    │
    ▼
[Kafka topic: fleetops.vehiculos.solicitar]

    ↓ (Vehículos procesa y responde)

[Kafka topic: fleetops.asignaciones.vehiculo.confirmado]
    │
    ▼
[KafkaVehiculosConsumer]        ← Driving adapter: escucha respuesta de Vehículos
    │
    ▼
[SagaOrchestrator.confirmarVehiculo()]
    │ 1. Actualiza asignacion.vehiculoId
    │ 2. saga.marcarCompletada()
    │ 3. Publica AsignacionCompletadaEvent
    ▼
[Kafka topic: fleetops.asignaciones.completada]

[Admin consulta] GET /asignaciones/saga/{id} → estado: COMPLETADO
```

### Flujo 2 — Falla durante la asignación (compensación)

```
[SagaOrchestrator] recibe respuesta de Vehículos con exitoso=false
    │
    ▼
[SagaOrchestrator.ejecutarCompensacion()]
    │ 1. conductor.liberar()    ← El conductor vuelve a DISPONIBLE
    │ 2. saga.marcarFallida()   ← siguienteAccion = LIBERAR_VEHICULO
    │ 3. Guarda en DB
    │ 4. Publica AsignacionFallidaEvent
    ▼
[OutboxWorker] detecta siguienteAccion = LIBERAR_VEHICULO
    │
    ▼
[Kafka topic: fleetops.vehiculos.liberar]   ← Vehículos libera el vehículo

[Admin consulta] GET /asignaciones/saga/{id} → estado: FALLIDO
```

### Flujo 3 — Falla mecánica desde Incidentes

```
[Kafka topic: fleetops.incidentes.falla.mecanica]
    │
    ▼
[KafkaIncidentesConsumer]       ← Driving adapter: escucha a Incidentes
    │ convierte el mensaje al domain event
    ▼
[ProcesarFallaMecanicaUseCase]  ← Puerto de entrada
    │ implementado por
    ▼
[ReasignacionService]
    │ 1. Libera el conductor actual
    │ 2. Crea nueva SAGA con siguienteAccion = LIBERAR_VEHICULO
    ▼
[OutboxWorker] retoma el flujo de liberación y reasignación
```

---

## 8. Qué hace cada carpeta

```
fleetops-asignaciones/
│
├── src/main/java/com/fleetops/asignaciones/
│   │
│   ├── domain/          El núcleo del negocio. No sabe nada de Spring,
│   │                    Kafka ni bases de datos. Solo lógica pura.
│   │
│   ├── application/     Coordina el flujo entre el dominio y el mundo
│   │                    exterior. Define qué se puede hacer (puertos)
│   │                    y cómo se hace (servicios).
│   │
│   └── infrastructure/  Todo lo concreto: cómo se guarda en Postgres,
│                        cómo se envía por Kafka, cómo se expone por HTTP.
│
├── src/main/resources/
│   ├── application.yml              Configuración de la app (usa vars de entorno)
│   └── db/migration/                Scripts SQL que Flyway ejecuta al arrancar
│
├── src/test/             Tests unitarios. No tocan la base de datos real.
│
├── docker-compose.yml    Define y conecta todos los contenedores
├── Dockerfile            Cómo construir la imagen del microservicio
├── .env.example          Plantilla de variables de entorno
└── pom.xml               Dependencias y configuración de Maven
```

---

## 9. Qué hace cada archivo

### Raíz del proyecto

| Archivo | Qué hace |
|---------|----------|
| `pom.xml` | Define todas las librerías que usa el proyecto (Spring Boot, Kafka, JPA, Flyway, etc.) y cómo compilarlo. Es el equivalente del `package.json` en Node. |
| `docker-compose.yml` | Describe los cuatro servicios que corren juntos: Zookeeper (necesario para Kafka), Kafka (el broker de mensajes), PostgreSQL (la base de datos) y el microservicio de Asignaciones. |
| `Dockerfile` | Instrucciones para construir la imagen Docker del microservicio. Usa dos etapas: una para compilar con Maven y otra más liviana solo para correr el JAR. El proceso corre como usuario no-root por seguridad. |
| `.env.example` | Plantilla con todas las variables que necesita el proyecto. Cópialo a `.env` y completa los valores reales. |
| `.gitignore` | Lista de archivos que Git ignora, principalmente `.env` y la carpeta `target/` con los compilados. |

### `src/main/java/com/fleetops/asignaciones/`

#### Archivo de arranque

| Archivo | Qué hace |
|---------|----------|
| `AsignacionesApplication.java` | Es el punto de entrada de la aplicación. Tiene el método `main()` que arranca Spring Boot. La anotación `@EnableScheduling` activa el `OutboxWorker` para que se ejecute periódicamente. |

---

#### `domain/` — El núcleo del negocio

Esta carpeta no puede importar nada de Spring, Kafka ni JPA. Es código Java puro.

##### `domain/model/`

| Archivo | Qué hace |
|---------|----------|
| `Conductor.java` | Representa a un conductor. Tiene los métodos `reservar()` (cambia su estado a RESERVADO y valida que esté disponible) y `liberar()` (lo devuelve a DISPONIBLE). La lógica de negocio vive aquí, no en el servicio. |
| `Asignacion.java` | Representa una asignación entre un conductor y un vehículo. Tiene el método `asignarVehiculo(UUID)` que valida que el ID no sea nulo. Tiene las fechas, el tipo de vehículo y el email de contacto. |
| `SagaRegistro.java` | Representa el estado del proceso SAGA. Guarda en qué paso va (`siguienteAccion`), cuántos intentos lleva, cuál es el máximo, y si falló, el motivo. Tiene métodos `marcarCompletada()`, `marcarFallida()`, `puedeReintentar()` e `incrementarIntentos()`. |
| `Licencia.java` | Representa la licencia de conducción de un conductor. Tiene el método `estaVigente()` que compara la fecha de vencimiento con hoy. |

##### `domain/enums/`

| Archivo | Qué hace |
|---------|----------|
| `EstadoConductor.java` | Los tres estados posibles de un conductor: `DISPONIBLE`, `RESERVADO`, `INACTIVO`. |
| `EstadoSaga.java` | Los estados del proceso SAGA: `PENDIENTE_CONFIRMACION_VEHICULO`, `PENDIENTE_LIBERAR_VEHICULO`, `COMPLETADO`, `FALLIDO`. |
| `AccionSaga.java` | Las acciones pendientes que el OutboxWorker debe ejecutar: `SOLICITAR_VEHICULO` o `LIBERAR_VEHICULO`. |

##### `domain/event/`

Son POJOs puros (Java records) que representan algo que ocurrió en el dominio. No saben cómo se van a publicar.

| Archivo | Qué hace |
|---------|----------|
| `VehiculoSolicitadoEvent.java` | Se genera cuando el OutboxWorker va a pedirle un vehículo al microservicio de Vehículos. Contiene el `idSaga`, `idAsignacion`, `tipoVehiculo` y las fechas. |
| `VehiculoLiberadoEvent.java` | Se genera cuando hay que liberar un vehículo por compensación. Contiene el `idSaga` y el `idVehiculo`. |
| `AsignacionCompletadaEvent.java` | Se publica cuando la asignación termina exitosamente. Contiene los IDs de la saga, asignación, vehículo y conductor. |
| `AsignacionFallidaEvent.java` | Se publica cuando la asignación falla después de todos los reintentos. Contiene el motivo del fallo. |
| `FallaMecanicaRecibidaEvent.java` | Representa una falla mecánica reportada por el microservicio de Incidentes. Contiene el `idIncidente`, `idVehiculo`, `idAsignacion` y la descripción. |

---

#### `application/` — La capa de coordinación

##### `application/port/in/` — Qué se puede hacer (contratos de entrada)

Estas son interfaces Java. Definen qué operaciones ofrece el microservicio. Los adaptadores de entrada (como los controllers HTTP y los consumers de Kafka) llaman a estas interfaces. Al ser interfaces, el código de infraestructura no depende de la implementación concreta.

| Archivo | Qué hace |
|---------|----------|
| `CrearAsignacionUseCase.java` | Define la operación de crear una asignación. Incluye el `Command` (datos de entrada: tipo de vehículo, fechas, email) y el `Result` (datos de salida: idSaga, idAsignacion). |
| `ConsultarSagaUseCase.java` | Define la operación de consultar el estado de una SAGA. Recibe un `UUID` y devuelve un `Result` con el estado, vehiculoId y motivoFallo. |
| `ProcesarFallaMecanicaUseCase.java` | Define la operación que se activa cuando llega un evento de falla mecánica desde Incidentes. Recibe un `FallaMecanicaRecibidaEvent`. |

##### `application/port/out/` — Qué se necesita del exterior (contratos de salida)

Estas interfaces definen lo que el dominio necesita pero no sabe cómo hacer: guardar datos, publicar eventos. La implementación concreta vive en `infrastructure/`.

| Archivo | Qué hace |
|---------|----------|
| `AsignacionRepositoryPort.java` | Contrato para guardar y buscar asignaciones. Tiene `guardar(Asignacion)` y `buscarPorId(UUID)`. |
| `ConductorRepositoryPort.java` | Contrato para operar sobre conductores. Incluye `buscarDisponiblePorTipoVehiculo(String)` que es la consulta clave de negocio. |
| `SagaRepositoryPort.java` | Contrato para gestionar las SAGAs. Incluye `buscarPendientesPorAccion(AccionSaga)` que usa el OutboxWorker. |
| `EventPublisherPort.java` | Contrato para publicar eventos. Solo tiene `publicar(topic, evento)`. No sabe si es Kafka, RabbitMQ u otra cosa. |

##### `application/service/` — Cómo se hace (implementaciones)

| Archivo | Qué hace |
|---------|----------|
| `AsignacionService.java` | Implementa únicamente `CrearAsignacionUseCase`. En el método `ejecutar()`: busca conductor, lo reserva, crea la `Asignacion`, crea el `SagaRegistro` con estado pendiente y retorna los IDs. Todo en una transacción ACID. **Separado de ConsultarSagaService** para evitar ambigüedad de tipos `Result` entre las dos interfaces. |
| `ConsultarSagaService.java` | Implementa únicamente `ConsultarSagaUseCase`. Solo busca el `SagaRegistro` por ID y retorna su estado actual. Es de solo lectura (`@Transactional(readOnly = true)`). |
| `SagaOrchestrator.java` | Maneja las respuestas de Vehículos. `confirmarVehiculo()` completa la asignación cuando Vehículos confirma. `ejecutarCompensacion()` libera el conductor y marca la SAGA como fallida cuando algo sale mal. |
| `OutboxWorker.java` | Se ejecuta cada 10 segundos (configurable). Busca SAGAs con acciones pendientes y publica los eventos correspondientes a Kafka. Implementa el patrón Transactional Outbox: garantiza que si la app se cae después del COMMIT pero antes de publicar, el evento se publicará en el próximo ciclo. |
| `ReasignacionService.java` | Implementa `ProcesarFallaMecanicaUseCase`. Se activa cuando llega una falla mecánica desde Incidentes. Libera el conductor actual y crea una nueva SAGA para liberar el vehículo. |

---

#### `infrastructure/` — El mundo exterior

##### `infrastructure/persistence/`

Los adaptadores de persistencia implementan los puertos de salida usando JPA y PostgreSQL.

| Archivo | Qué hace |
|---------|----------|
| `AsignacionPersistenceAdapter.java` | Implementa `AsignacionRepositoryPort`. Delega en `AsignacionJpaRepository` (Spring Data JPA). |
| `ConductorPersistenceAdapter.java` | Implementa `ConductorRepositoryPort`. La consulta `buscarDisponiblePorTipoVehiculo()` llama a `findFirstByTipoVehiculoAndEstado()` en el repositorio JPA. |
| `SagaPersistenceAdapter.java` | Implementa `SagaRepositoryPort`. La consulta `buscarPendientesPorAccion()` usa una query JPQL que filtra por `siguienteAccion` y donde `intentos < maximoIntentos`. |
| `jpa/AsignacionJpaRepository.java` | Interface de Spring Data JPA. Solo extiende `JpaRepository` y Spring genera automáticamente el SQL de las operaciones básicas. |
| `jpa/ConductorJpaRepository.java` | Extiende `JpaRepository` y añade `findFirstByTipoVehiculoAndEstado()`, que Spring traduce automáticamente a un `SELECT ... WHERE tipo_vehiculo = ? AND estado = ? LIMIT 1`. |
| `jpa/SagaJpaRepository.java` | Extiende `JpaRepository` y añade la consulta JPQL `findPendientesPorAccion()` con `@Query`. |

##### `infrastructure/messaging/`

| Archivo | Qué hace |
|---------|----------|
| `publisher/KafkaEventPublisherAdapter.java` | Implementa `EventPublisherPort`. Usa `KafkaTemplate` de Spring para enviar el evento al topic indicado. Si Kafka falla, lanza una excepción para que el OutboxWorker lo reintente en el próximo ciclo. |
| `consumer/KafkaIncidentesConsumer.java` | Driving adapter. Escucha el topic `fleetops.incidentes.falla.mecanica`. Cuando llega un mensaje, convierte el `FallaMecanicaMessage` (DTO de Kafka) al `FallaMecanicaRecibidaEvent` (domain event) y llama a `ProcesarFallaMecanicaUseCase`. Usa ACK manual: solo confirma el offset si el procesamiento fue exitoso. |
| `consumer/KafkaVehiculosConsumer.java` | Driving adapter. Escucha los topics de confirmación y rechazo de Vehículos. Llama a `SagaOrchestrator.confirmarVehiculo()` o `ejecutarCompensacion()` según el resultado. |
| `dto/FallaMecanicaMessage.java` | Forma del mensaje que llega desde el microservicio de Incidentes por Kafka. Es distinto al domain event para proteger el dominio de cambios en el contrato externo. |
| `dto/VehiculoConfirmadoMessage.java` | Forma del mensaje que responde el microservicio de Vehículos. Tiene un campo `exitoso` que indica si logró asignar el vehículo. |
| `config/KafkaConfig.java` | Configura el producer y consumer de Kafka. El producer usa `acks=all` e idempotencia activada para no duplicar mensajes. El consumer usa `enable.auto.commit=false` (ACK manual). |

##### `infrastructure/web/`

| Archivo | Qué hace |
|---------|----------|
| `controller/AsignacionController.java` | Driving adapter REST. Expone `POST /asignaciones`. Valida el request con Bean Validation, convierte el DTO al `Command` del use case, llama a `CrearAsignacionUseCase` y retorna `202 Accepted`. |
| `controller/SagaController.java` | Driving adapter REST. Expone `GET /asignaciones/saga/{idSaga}`. Llama a `ConsultarSagaUseCase` y retorna el estado actual. |
| `dto/CrearAsignacionRequest.java` | DTO de entrada HTTP. Tiene validaciones con anotaciones (`@NotBlank`, `@Future`, `@Email`). Es distinto al `Command` del use case para no mezclar responsabilidades. |
| `dto/AsignacionResponse.java` | DTO de salida para `POST /asignaciones`. Devuelve `idSaga`, `idAsignacion` y un mensaje. |
| `dto/SagaEstadoResponse.java` | DTO de salida para `GET /asignaciones/saga/{id}`. Devuelve el estado de la SAGA. |

##### `infrastructure/config/`

| Archivo | Qué hace |
|---------|----------|
| `SecurityConfig.java` | Configura Spring Security. Protege los endpoints de negocio con JWT, deja públicos Swagger y Actuator. Las sesiones son stateless (sin cookies ni sesión en servidor). |
| `SwaggerConfig.java` | Configura el título, descripción y versión que aparece en la UI de Swagger. |

---

#### `src/main/resources/`

| Archivo | Qué hace |
|---------|----------|
| `application.yml` | Toda la configuración de la aplicación. Usa `${NOMBRE_VARIABLE}` para leer desde el `.env`. Configura la base de datos, Kafka, seguridad, Swagger, Actuator y los topics. |
| `db/migration/V1__create_conductores.sql` | Crea la tabla `conductores` en la base de datos. Flyway lo ejecuta automáticamente al arrancar si aún no fue aplicado. |
| `db/migration/V2__create_asignaciones.sql` | Crea la tabla `asignaciones` con clave foránea a `conductores`. |
| `db/migration/V3__create_licencias.sql` | Crea la tabla `licencias` con clave foránea a `conductores`. |
| `db/migration/V4__create_saga_registros.sql` | Crea la tabla `saga_registros` e incluye un índice sobre `siguiente_accion` para que el OutboxWorker consulte rápido. |

---

#### `src/test/` — Los tests

Todos los tests usan Mockito para simular (mockear) las dependencias. Nunca conectan a una base de datos real ni a Kafka real.

| Archivo | Qué prueba |
|---------|------------|
| `AsignacionServiceTest.java` | Verifica que `ejecutar()` reserva el conductor, crea la asignación y la SAGA correctamente. También verifica que lanza excepción si no hay conductor disponible. |
| `ConsultarSagaServiceTest.java` | Verifica que `consultar()` retorna el estado correcto, y que lanza excepción si el ID no existe. Prueba los estados COMPLETADO y FALLIDO. |
| `SagaOrchestratorTest.java` | Verifica el flujo de confirmación (vehículo asignado) y de compensación (conductor liberado, evento publicado). También verifica que ignora confirmaciones de SAGAs ya completadas. |
| `OutboxWorkerTest.java` | Verifica que el worker publica el evento correcto para cada acción, incrementa el contador de intentos, y no rompe si Kafka falla (solo loguea el error y sigue). |
| `AsignacionControllerTest.java` | Verifica los endpoints HTTP con MockMvc: que un request válido retorna 202, y que un email inválido retorna 400. |

---

## 10. Preguntas frecuentes

**¿Por qué el endpoint de crear asignación retorna 202 y no 200 o 201?**

Porque el proceso no termina cuando el controller responde. La asignación real del vehículo ocurre de forma asíncrona via Kafka. El 202 Accepted significa "recibí tu pedido y lo estoy procesando". Para saber el resultado final hay que consultar `/asignaciones/saga/{id}`.

**¿Por qué hay dos servicios separados (`AsignacionService` y `ConsultarSagaService`) en vez de uno?**

Porque ambos use cases definen un tipo interno llamado `Result`. Si un solo servicio implementa las dos interfaces, Java no sabe a cuál `Result` te refieres cuando escribes `return new Result(...)`. Separándolos en dos clases, cada una tiene clara su propia `Result`. Además, cada servicio tiene una sola responsabilidad, lo cual es mejor diseño.

**¿Para qué sirve el OutboxWorker si ya tengo Kafka?**

Kafka no garantiza que el evento se publique si la app se cae justo después de guardar en la base de datos pero antes de publicar. El OutboxWorker resuelve esto: primero guarda la intención en la base de datos (en la misma transacción del negocio), y luego el worker la publica. Si la app cae, cuando vuelva a subir el worker retoma desde donde quedó.

**¿Qué pasa si Kafka no está disponible cuando el OutboxWorker intenta publicar?**

El worker captura la excepción, la loguea y sigue. En el próximo ciclo (10 segundos después por defecto) lo intentará de nuevo. Cada SAGA tiene un `maximoIntentos` (por defecto 3). Si se agotan, la SAGA queda en estado FALLIDO y el conductor es liberado.

**¿Cómo se conecta con el microservicio de Vehículos?**

Ya no se hace por REST (como decía el SAD original). Ahora es todo por Kafka. El OutboxWorker publica en `fleetops.vehiculos.solicitar` y Vehículos consume ese topic. Cuando Vehículos termina, publica en `fleetops.asignaciones.vehiculo.confirmado` o en `fleetops.asignaciones.vehiculo.fallido`, y el `KafkaVehiculosConsumer` de Asignaciones los consume.
