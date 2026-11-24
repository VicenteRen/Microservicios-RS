package cl.rinconsur.observaciones.service;

import cl.rinconsur.observaciones.model.RegistroObservacion;
import cl.rinconsur.observaciones.repository.RegistroObservacionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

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

    public RegistroObservacionService(RegistroObservacionRepository repository) {
        this.repository = repository;
    }

    public RegistroObservacion guardar(RegistroObservacion registro) {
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
            Long usuarioId,
            String fecha,
            String acceso,
            String nombreObservador
    ) {
        String fechaNormalizada = validarYNormalizarFecha(fecha);
        if (fechaNormalizada == null) {
            return List.of();
        }

        String accesoLimpio = limpiarTexto(acceso);
        String nombreLimpio = limpiarTexto(nombreObservador);

        String fechaPrefijo = fechaNormalizada + "%";
        String accesoPatron = (accesoLimpio != null) ? "%" + accesoLimpio.toLowerCase() + "%" : null;
        String nombrePatron = (nombreLimpio != null) ? "%" + nombreLimpio.toLowerCase() + "%" : null;

        return repository.filtrarObservaciones(
                usuarioId,
                fechaPrefijo,
                accesoPatron,
                nombrePatron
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

    private String validarYNormalizarFecha(String fecha) {
        String limpia = limpiarTexto(fecha);
        if (limpia == null) {
            return null;
        }

        DateTimeFormatter formatoDestino = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        LocalDate fechaParseada;

        try {
            if (limpia.matches("\\d{4}-\\d{2}-\\d{2}")) {
                fechaParseada = LocalDate.parse(limpia);
            } else {
                fechaParseada = LocalDate.parse(limpia, formatoDestino);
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
                    "La fecha no puede ser posterior al día de hoy"
            );
        }

        return fechaParseada.format(formatoDestino);
    }
}