# Rincón Sur - Microservicios

Backend de la aplicación móvil **Rincón Sur**, desarrollado en Java y Spring Boot. Permite gestionar usuarios, observaciones, puntos de acceso y horarios laborales mediante APIs REST, utilizando una arquitectura de microservicios.

## Tecnologías utilizadas

- Java 21 y Spring Boot
- Spring Cloud, Eureka Server y API Gateway
- Spring Data JPA e Hibernate
- MySQL y Flyway
- Maven
- JUnit 5, Mockito y JaCoCo
- Swagger / OpenAPI
- Git y GitHub

## Arquitectura y funcionalidades

| Servicio | Puerto | Funcionalidad |
|---|---|---|
| Eureka Server | 8761 | Registro y descubrimiento de servicios |
| API Gateway | 8080 | Centralización y enrutamiento de solicitudes |
| Usuarios | 8082 | Gestión de usuarios, autenticación, recuperación de contraseñas y horarios laborales |
| Observaciones | 8081 | Registro, consulta, filtrado y anulación de observaciones |
| Accesos | 8083 | Registro, consulta y actualización del estado de accesos |

## Funcionalidades principales

- Autenticación y recuperación de contraseñas.
- Gestión de usuarios, perfiles y roles.
- Administración de puntos de acceso.
- Registro, consulta, filtrado y anulación de observaciones.
- Gestión de horarios habituales y modificaciones temporales de jornadas.
- Validación de horarios laborales mediante la fecha y hora del servidor.
- Validación de accesos asignados a los observadores.
- Conservación del historial de registros y modificaciones.
- Validación de datos y manejo de errores.
- Persistencia de información en bases de datos independientes.

## Principales endpoints

Las solicitudes de Android se centralizan mediante el API Gateway (`http://localhost:8080`).

| Método | Endpoint | Descripción |
|---|---|---|
| GET | `/api/usuarios` | Listar usuarios |
| POST | `/api/usuarios` | Registrar usuario |
| POST | `/api/usuarios/login` | Autenticación |
| PUT | `/api/usuarios/{id}/contacto` | Actualizar contacto |
| PUT | `/api/usuarios/{id}/cambiar-contrasena` | Cambiar contraseña |
| POST | `/api/usuarios/turnos` | Asignar horario laboral |
| GET | `/api/usuarios/turnos/activos` | Consultar turnos activos |
| GET | `/api/usuarios/turnos/observadores/{observadorId}/hoy` | Consultar jornada actual |
| POST | `/api/observaciones` | Registrar observación |
| GET | `/api/observaciones` | Listar observaciones |
| GET | `/api/observaciones/usuario/{usuarioId}` | Consultar por usuario |
| PUT | `/api/observaciones/{id}/anular` | Anular observación |
| GET | `/api/accesos` | Listar accesos |
| GET | `/api/accesos/activos` | Consultar accesos activos |
| POST | `/api/accesos` | Registrar acceso |
| PUT | `/api/accesos/{id}/estado` | Actualizar estado |

La documentación completa de los endpoints se encuentra disponible mediante Swagger UI:

- Observaciones: http://localhost:8081/swagger-ui/index.html
- Usuarios: http://localhost:8082/swagger-ui/index.html
- Accesos: http://localhost:8083/swagger-ui/index.html

## Instalación y ejecución

### 1. Clonar el repositorio

```bash
git clone https://github.com/VicenteRen/Microservicios-RS.git
```

### 2. Configurar MySQL

Iniciar MySQL en el puerto `3306` y verificar las credenciales de conexión.

Las bases de datos utilizadas son:

- `rinconsur_usuarios`
- `rinconsur_observaciones`
- `rinconsur_accesos`

Se utiliza `createDatabaseIfNotExist=true` para permitir su creación automática y **Flyway** para gestionar la estructura de las bases de datos mediante migraciones.

### 3. Configurar el servicio de correo

Para habilitar la recuperación de contraseña mediante correo electrónico, crear un archivo `.env` dentro del módulo `usuarios`:

```properties
MAIL_USERNAME=correo@gmail.com
MAIL_PASSWORD=contrasena_de_aplicacion
```

Las credenciales deben mantenerse protegidas y el archivo `.env` no debe publicarse.

### 4. Ejecutar los servicios

Se requiere JDK 21. Abrir una terminal independiente para cada módulo e iniciarlos en el siguiente orden:

1. `eureka-server`
2. `usuarios`
3. `accesos`
4. `observaciones`
5. `api-gateway`

Desde la carpeta de cada módulo ejecutar:

```bat
mvnw.cmd spring-boot:run
```

## Pruebas unitarias y cobertura

Se implementaron pruebas unitarias con **JUnit 5 y Mockito**, utilizando **JaCoCo** para medir la cobertura del código.

| Microservicio | Cobertura de instrucciones | Cobertura de ramas |
|---|---:|---:|
| Usuarios | 93 % | 76 % |
| Observaciones | 88 % | 81 % |
| Accesos | 86 % | 76 % |

Los tres microservicios superan el **80 % de cobertura de instrucciones**.

Para ejecutar las pruebas y generar los informes de cobertura, utilizar el siguiente comando desde cada módulo:

```bat
mvnw.cmd clean verify
```

Los resultados se consultan en:

`target/site/jacoco/index.html`

## Aplicación móvil

El backend se integra con la aplicación Android Rincón Sur, desarrollada en Kotlin con Jetpack Compose, arquitectura MVVM y Retrofit.

**Repositorio Android:**

https://github.com/VicenteRen/RinconSurApp

### Conexión con Android

La aplicación utiliza Retrofit para comunicarse con el API Gateway mediante `http://127.0.0.1:8080/`.

Para permitir la conexión desde un emulador o dispositivo Android al backend local, ejecutar:

```bat
adb reverse tcp:8080 tcp:8080
```

También es posible utilizar el reenvío de puertos de Visual Studio Code para demostraciones académicas remotas, configurando la URL generada en el cliente Retrofit de Android.

Se recomienda utilizar datos de prueba y evitar la exposición permanente de los servicios.

## Control de versiones

El desarrollo se administra mediante Git y GitHub, utilizando commits, ramas de trabajo y Pull Requests para organizar el desarrollo colaborativo.

## 👥 Autores

- **Emilia Gallardo**
- **Vicente Ponce**
- **Vicente Céspedes**
