package cl.rinconsur.observaciones.service;

import cl.rinconsur.observaciones.model.RegistroObservacion;
import cl.rinconsur.observaciones.repository.RegistroObservacionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

@Service
public class RegistroObservacionService {

    private final RegistroObservacionRepository repository;

    private final RestClient usuariosClient =
            RestClient.create("http://localhost:8082");
    private final RestClient accesosClient =
        RestClient.create("http://localhost:8083");

    public RegistroObservacionService(RegistroObservacionRepository repository) {
        this.repository = repository;
    }

    public RegistroObservacion guardar(RegistroObservacion registro) {
        validarTurno(registro);
        
        registro.setId(null);
        registro.setActivo(true);

        if ("Tránsito".equalsIgnoreCase(registro.getClasificacion()) ||
            "TRANSITO".equalsIgnoreCase(registro.getClasificacion())) {
            registro.setTieneComprasExternas(false);
        }

        return repository.save(registro);
    }

    public List<RegistroObservacion> listarTodos() {
        return repository.findByActivoTrueOrderByIdDesc();
    }

    public List<RegistroObservacion> listarPorUsuario(Long usuarioId) {
        return repository.findByUsuarioIdAndActivoTrueOrderByIdDesc(usuarioId);
    }

    public List<RegistroObservacion> filtrar(
            List<Long> usuarioIds,
            Long usuarioId,
            String fechaDesde,
            String fechaHasta,
            String fecha,
            List<String> accesos,
            String acceso
    ) {
        String fechaInicioTexto = limpiarTexto(fechaDesde);
        if (fechaInicioTexto == null) {
            fechaInicioTexto = limpiarTexto(fecha);
        }
        if (fechaInicioTexto == null) {
            return List.of();
        }

        LocalDate desde = parsearYValidarFecha(
                fechaInicioTexto,
                "La fecha de inicio no puede ser posterior al día de hoy"
        );

        String fechaFinTexto = limpiarTexto(fechaHasta);
        LocalDate hasta = (fechaFinTexto != null)
                ? parsearYValidarFecha(
                        fechaFinTexto,
                        "La fecha de término no puede ser posterior al día de hoy"
                )
                : desde;

        if (hasta.isBefore(desde)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La fecha de término no puede ser anterior a la fecha de inicio"
            );
        }

        java.util.LinkedHashSet<Long> idsSet = new java.util.LinkedHashSet<>();
        if (usuarioIds != null) {
            usuarioIds.stream().filter(java.util.Objects::nonNull).forEach(idsSet::add);
        }
        if (usuarioId != null) {
            idsSet.add(usuarioId);
        }

        java.util.LinkedHashSet<String> accesosSet = new java.util.LinkedHashSet<>();
        if (accesos != null) {
            accesos.stream()
                    .map(this::limpiarTexto)
                    .filter(java.util.Objects::nonNull)
                    .map(String::toLowerCase)
                    .forEach(accesosSet::add);
        }
        String accesoUnico = limpiarTexto(acceso);
        if (accesoUnico != null) {
            accesosSet.add(accesoUnico.toLowerCase());
        }

        boolean filtrarUsuarios = !idsSet.isEmpty();
        List<Long> idsParam = filtrarUsuarios ? List.copyOf(idsSet) : List.of(-1L);

        boolean filtrarAccesos = !accesosSet.isEmpty();
        List<String> accesosParam = filtrarAccesos ? List.copyOf(accesosSet) : List.of("__SIN_FILTRO__");

        return repository.filtrarObservaciones(
                desde,
                hasta,
                filtrarUsuarios,
                idsParam,
                filtrarAccesos,
                accesosParam
        );
    }

    @Transactional
    public void anular(
            Long idRegistro,
            String rut,
            String contrasena,
            String motivo
    ) {
        if (rut == null || rut.isBlank() ||
            contrasena == null || contrasena.isBlank() ||
            motivo == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "RUT, contraseña y motivo son obligatorios"
            );
        }

        String motivoValidado = motivo.trim();

        if (motivoValidado.length() < 10 ||
            motivoValidado.length() > 255 ||
            motivoValidado.chars().noneMatch(Character::isLetter) ||
            motivoValidado.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El motivo debe tener entre 10 y 255 caracteres, incluir letras y no contener caracteres de control"
            );
        }

        Map<?, ?> usuario;

        try {
            usuario = usuariosClient.post()
                    .uri("/api/usuarios/login")
                    .body(Map.of(
                            "rut", rut.trim(),
                            "contrasena", contrasena
                    ))
                    .retrieve()
                    .body(Map.class);

        } catch (RestClientResponseException e) {
            if (e.getStatusCode().is4xxClientError()) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Contraseña o identidad incorrecta"
                );
            }

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo verificar la identidad"
            );

        } catch (Exception e) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo conectar con Usuarios"
            );
        }

        if (usuario == null ||
            !(usuario.get("id") instanceof Number) ||
            !(usuario.get("rolId") instanceof Number) ||
            !Boolean.TRUE.equals(usuario.get("activo"))) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Usuario no autorizado"
            );
        }

        long idUsuario = ((Number) usuario.get("id")).longValue();
        long rolId = ((Number) usuario.get("rolId")).longValue();

        if (rolId != 1L && rolId != 2L) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Rol no autorizado"
            );
        }

        RegistroObservacion registro = repository.findById(idRegistro)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Observación no encontrada"
                ));

        if (!Boolean.TRUE.equals(registro.getActivo())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Esta observación ya está anulada"
            );
        }

        boolean esAdministrador = rolId == 2L;
        boolean esPropietario = registro.getUsuarioId().equals(idUsuario);

        if (!esAdministrador && !esPropietario) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No puede anular observaciones ajenas"
            );
        }

        registro.setActivo(false);
        registro.setAnuladoPor(idUsuario);
        registro.setMotivoAnulacion(motivoValidado);
        registro.setFechaAnulacion(LocalDateTime.now());

        repository.save(registro);
    }

    private String limpiarTexto(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }

    private LocalDate parsearYValidarFecha(String fecha, String mensajeFechaFutura) {
        DateTimeFormatter formatoDdMmYyyy = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        LocalDate fechaParseada;

        try {
            if (fecha.matches("\\d{4}-\\d{2}-\\d{2}")) {
                fechaParseada = LocalDate.parse(fecha);
            } else {
                fechaParseada = LocalDate.parse(fecha, formatoDdMmYyyy);
            }
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La fecha ingresada no tiene un formato válido"
            );
        }

        if (fechaParseada.isAfter(LocalDate.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    mensajeFechaFutura
            );
        }

        return fechaParseada;
    }

    private record EstadoTurnoApi(
            boolean permitido,
            String estado,
            Long accesoId
    ) {}

    private record AccesoApi(
            Long id,
            String codigo,
            String nombre
    ) {}

    private void validarTurno(RegistroObservacion registro) {

        try {
            EstadoTurnoApi turno = usuariosClient.get()
                    .uri("/api/usuarios/turnos/observadores/{id}/hoy",
                            registro.getUsuarioId())
                    .retrieve()
                    .body(EstadoTurnoApi.class);

            if (turno == null || !turno.permitido()) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "No tienes un turno activo. Contacta al administrador"
                );
            }

            AccesoApi[] accesos = accesosClient.get()
                    .uri("/api/accesos/activos")
                    .retrieve()
                    .body(AccesoApi[].class);

            if (accesos != null) {
                for (AccesoApi acceso : accesos) {
                    if (acceso.id().equals(turno.accesoId())) {
                        String etiqueta = acceso.codigo() + " - " + acceso.nombre();

                        if (!etiqueta.equals(registro.getAccesoDestino())) {
                            throw new ResponseStatusException(
                                    HttpStatus.FORBIDDEN,
                                    "Solo puedes registrar en tu acceso asignado"
                            );
                        }

                        return;
                    }
                }
            }

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "El acceso asignado no está habilitado"
            );

        } catch (RestClientResponseException e) {
            if (e.getStatusCode().is4xxClientError()) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "No fue posible autorizar al observador"
                );
            }

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible verificar el turno"
            );

        } catch (RestClientException e) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible verificar el turno"
            );
        }
    }
}