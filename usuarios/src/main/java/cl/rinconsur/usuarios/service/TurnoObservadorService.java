package cl.rinconsur.usuarios.service;

import cl.rinconsur.usuarios.model.Usuario;
import cl.rinconsur.usuarios.model.TurnoObservador;
import cl.rinconsur.usuarios.model.ExcepcionTurno;
import cl.rinconsur.usuarios.repository.UsuarioRepository;
import cl.rinconsur.usuarios.repository.TurnoObservadorRepository;
import cl.rinconsur.usuarios.repository.ExcepcionTurnoRepository;
import cl.rinconsur.usuarios.model.MovimientoTurno;
import cl.rinconsur.usuarios.repository.MovimientoTurnoRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TurnoObservadorService {

    private static final ZoneId ZONA =
            ZoneId.of("America/Santiago");

    private static final LocalTime APERTURA =
            LocalTime.of(8, 0);

    private static final LocalTime CIERRE =
            LocalTime.of(22, 0);

    private final UsuarioRepository usuarios;
    private final TurnoObservadorRepository turnos;
    private final ExcepcionTurnoRepository excepciones;
    private final MovimientoTurnoRepository movimientos;
    private final RestClient clienteAccesos;

    public TurnoObservadorService(
                UsuarioRepository usuarios,
                TurnoObservadorRepository turnos,
                ExcepcionTurnoRepository excepciones,
                MovimientoTurnoRepository movimientos
     ) {
        this.usuarios = usuarios;
        this.turnos = turnos;
        this.excepciones = excepciones;
        this.movimientos = movimientos;
        this.clienteAccesos = RestClient.create("http://localhost:8083");
     }

     public record SolicitudTurno(
            Long observadorId,
            Long accesoId,
            String diasSemana,
            LocalTime horaInicio,
            LocalTime horaFin
    ) {}


    public record EstadoTurno(
            boolean permitido,
            String estado,
            Long turnoId,
            Long accesoId,
            LocalDate fecha,
            LocalTime horaInicio,
            LocalTime horaFin
    ) {}


    private record AccesoApi(
            Long id,
            String codigo,
            String nombre,
            Boolean activo
    ) {}


    private void validarHorario(
            LocalTime inicio,
            LocalTime fin
    ) {
        if (inicio == null || fin == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debes indicar inicio y término del turno"
            );
        }

        if (inicio.isBefore(APERTURA)
                || fin.isAfter(CIERRE)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El horario permitido es de 08:00 a 22:00"
            );
        }

        if (!inicio.isBefore(fin)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El término debe ser posterior al inicio"
            );
        }

        Duration duracion = Duration.between(inicio, fin);

        if (duracion.compareTo(Duration.ofHours(10)) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El turno no puede superar 10 horas"
            );
        }
    }

    private String validarDias(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debes seleccionar al menos un día"
            );
        }

        try {
            List<Integer> dias = Arrays.stream(
                    texto.split(",", -1)
            ).map(String::trim)
             .map(Integer::parseInt)
             .toList();

            if (dias.stream().anyMatch(
                    d -> d < 1 || d > 7
            )) {
                throw new IllegalArgumentException();
            }

            Set<Integer> unicos = Set.copyOf(dias);

            if (unicos.size() != dias.size()) {
                throw new IllegalArgumentException();
            }

            return unicos.stream()
                    .sorted()
                    .map(String::valueOf)
                    .collect(Collectors.joining(","));

        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Selecciona días válidos del 1 al 7, sin repetir"
            );
        }
    }


    private void validarObservador(Long id) {
        if (id == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debes seleccionar un observador"
            );
        }

        Usuario usuario = usuarios.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Observador no encontrado"
                        )
                );

        if (!Boolean.TRUE.equals(usuario.getActivo())
                || !Long.valueOf(1L).equals(usuario.getRolId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El usuario debe ser un observador activo"
            );
        }
    }

    private void validarAcceso(Long id) {
        if (id == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debes seleccionar un acceso"
            );
        }

        try {
            AccesoApi[] accesos = clienteAccesos.get()
                    .uri("/api/accesos/activos")
                    .retrieve()
                    .body(AccesoApi[].class);

            boolean existe = accesos != null
                    && Arrays.stream(accesos)
                    .anyMatch(a -> id.equals(a.id()));

            if (!existe) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El acceso no existe o está deshabilitado"
                );
            }

        } catch (RestClientException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No fue posible consultar los accesos"
            );
        }
    }

    @Transactional
    public TurnoObservador asignarHabitual(
            SolicitudTurno solicitud
    ) {
        if (solicitud == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debes enviar los datos del turno"
            );
        }

        validarObservador(solicitud.observadorId());
        validarAcceso(solicitud.accesoId());

        String dias = validarDias(
                solicitud.diasSemana()
        );

        validarHorario(
                solicitud.horaInicio(),
                solicitud.horaFin()
        );

        ZonedDateTime momento = ZonedDateTime.now(ZONA);
        LocalDate hoy = momento.toLocalDate();
        LocalTime ahora = momento.toLocalTime();

        Optional<TurnoObservador> anterior =
                turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(
                        solicitud.observadorId()
                );
        ExcepcionTurno jornadaConservada = null;

        if (anterior.isPresent()) {
            TurnoObservador viejo = anterior.get();
            EstadoTurno estado = consultarHoy(solicitud.observadorId());

            ExcepcionTurno ajuste = excepciones
                    .findByTurnoIdAndFecha(viejo.getId(), hoy)
                    .orElse(null);

            LocalTime inicioEfectivo = ajuste != null && ajuste.getHoraInicioAjustada() != null
                    ? ajuste.getHoraInicioAjustada() : viejo.getHoraInicio();
            LocalTime finEfectivo = ajuste != null && ajuste.getHoraFinAjustada() != null
                    ? ajuste.getHoraFinAjustada() : viejo.getHoraFin();
            Long accesoEfectivo = ajuste != null && ajuste.getAccesoIdAjustado() != null
                    ? ajuste.getAccesoIdAjustado() : viejo.getAccesoId();

            boolean trabajaHoy = Arrays.asList(viejo.getDiasSemana().split(","))
                    .contains(String.valueOf(hoy.getDayOfWeek().getValue()));
            boolean finalizadoManualmente = ajuste != null && ajuste.getFinalizadoEn() != null;
            boolean jornadaTerminada = finalizadoManualmente ||
                    ((trabajaHoy || ajuste != null) && !ahora.isBefore(finEfectivo));

            if (estado.permitido() || (ajuste != null && !jornadaTerminada)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "No puedes modificar el horario habitual mientras la jornada de hoy no haya terminado"
                );
            }

            if (jornadaTerminada) {
                jornadaConservada = new ExcepcionTurno();
                jornadaConservada.setFecha(hoy);
                jornadaConservada.setAccesoIdAjustado(accesoEfectivo);
                jornadaConservada.setHoraInicioAjustada(inicioEfectivo);
                jornadaConservada.setHoraFinAjustada(finEfectivo);

                if (finalizadoManualmente) {
                    jornadaConservada.setFinalizadoEn(ajuste.getFinalizadoEn());
                }
            }

            viejo.setActivo(false);
            turnos.saveAndFlush(viejo);
        }

        TurnoObservador nuevo = new TurnoObservador();
        nuevo.setObservadorId(solicitud.observadorId());
        nuevo.setAccesoId(solicitud.accesoId());
        nuevo.setDiasSemana(dias);
        nuevo.setHoraInicio(solicitud.horaInicio());
        nuevo.setHoraFin(solicitud.horaFin());
        nuevo.setActivo(true);

        TurnoObservador guardado = turnos.save(nuevo);

        if (jornadaConservada != null) {
            jornadaConservada.setTurnoId(guardado.getId());
            excepciones.save(jornadaConservada);
        }

        registrarMovimiento(
                guardado.getId(),
                anterior.isPresent() ? "CAMBIO_HABITUAL" : "ASIGNACION_HABITUAL",
                anterior.map(this::resumenTurno).orElse(null),
                resumenTurno(guardado)
        );

        return guardado;
    }

    private String resumenTurno(TurnoObservador turno) {
        return "Acceso: " + turno.getAccesoId()
                + " | Días: " + turno.getDiasSemana()
                + " | Horario: " + turno.getHoraInicio()
                + " - " + turno.getHoraFin();
    }

    @Transactional(readOnly = true)
    public EstadoTurno consultarHoy(Long observadorId) {

        validarObservador(observadorId);

        ZonedDateTime momento = ZonedDateTime.now(ZONA);
        LocalDate hoy = momento.toLocalDate();
        LocalTime ahora = momento.toLocalTime();

        Optional<TurnoObservador> encontrado =
                turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(
                        observadorId
                );

        if (encontrado.isEmpty()) {
            return new EstadoTurno(
                    false, "SIN_TURNO",
                    null, null, hoy, null, null
            );
        }

        TurnoObservador turno = encontrado.get();

        int diaActual = hoy.getDayOfWeek().getValue();

        boolean trabajaHoy = Arrays.asList(
                turno.getDiasSemana().split(",")
        ).contains(String.valueOf(diaActual));

        Optional<ExcepcionTurno> excepcion = excepciones.findByTurnoIdAndFecha(turno.getId(), hoy);

        if (!trabajaHoy && excepcion.isEmpty()) {
            return new EstadoTurno(
                    false, "DIA_LIBRE",
                    turno.getId(), turno.getAccesoId(),
                    hoy, turno.getHoraInicio(), turno.getHoraFin()
            );
        }

        LocalTime inicio = turno.getHoraInicio();
        LocalTime fin = turno.getHoraFin();
        Long accesoId = turno.getAccesoId();

        if (excepcion.isPresent()) {
            ExcepcionTurno cambio = excepcion.get();

            if (cambio.getAccesoIdAjustado() != null) {
                accesoId = cambio.getAccesoIdAjustado();
            }

            if (cambio.getHoraInicioAjustada() != null) {
                inicio = cambio.getHoraInicioAjustada();
            }

            if (cambio.getHoraFinAjustada() != null) {
                fin = cambio.getHoraFinAjustada();
            }

            if (cambio.getFinalizadoEn() != null) {
                return new EstadoTurno(
                        false, "FINALIZADO_HOY",
                        turno.getId(), accesoId,
                        hoy, inicio, fin
                );
            }
        }

        boolean dentroHorario =
                !ahora.isBefore(inicio) && ahora.isBefore(fin);

        return new EstadoTurno(
                dentroHorario,
                dentroHorario ? "EN_TURNO" : "FUERA_HORARIO",
                turno.getId(),
                accesoId,
                hoy,
                inicio,
                fin
        );
    }

    private TurnoObservador obtenerTurnoHabitual(Long observadorId) {
        validarObservador(observadorId);

        return turnos
                .findFirstByObservadorIdAndActivoTrueOrderByIdDesc(observadorId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El observador no tiene un turno asignado"
                ));
    }

    private ExcepcionTurno obtenerExcepcion(
            TurnoObservador turno,
            LocalDate fecha
    ) {
        return excepciones.findByTurnoIdAndFecha(turno.getId(), fecha)
                .orElseGet(() -> {
                    ExcepcionTurno nueva = new ExcepcionTurno();
                    nueva.setTurnoId(turno.getId());
                    nueva.setFecha(fecha);
                    return nueva;
                });
    }

    private void validarJornadaModificable(
            TurnoObservador turno,
            ExcepcionTurno excepcion,
            LocalDate hoy,
            LocalTime ahora
    ) {
        String dia = String.valueOf(hoy.getDayOfWeek().getValue());

        if (!Arrays.asList(turno.getDiasSemana().split(",")).contains(dia)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El observador no trabaja hoy"
            );
        }

        if (excepcion.getFinalizadoEn() != null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La jornada de hoy ya fue finalizada"
            );
        }

        LocalTime fin = excepcion.getHoraFinAjustada() != null
                ? excepcion.getHoraFinAjustada()
                : turno.getHoraFin();

        if (!ahora.isBefore(fin)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El turno de hoy ya terminó"
            );
        }
    }

    @Transactional
    public ExcepcionTurno cambiarAccesoHoy(
        Long observadorId,
        Long nuevoAccesoId
    ) {
        TurnoObservador turno = obtenerTurnoHabitual(observadorId);

        ZonedDateTime momento = ZonedDateTime.now(ZONA);
        LocalDate hoy = momento.toLocalDate();
        LocalTime ahora = momento.toLocalTime();

        ExcepcionTurno excepcion = obtenerExcepcion(turno, hoy);

        validarJornadaModificable(turno, excepcion, hoy, ahora);
        validarAcceso(nuevoAccesoId);

        Long accesoAnterior = excepcion.getAccesoIdAjustado() != null
                ? excepcion.getAccesoIdAjustado()
                : turno.getAccesoId();

        if (accesoAnterior.equals(nuevoAccesoId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El observador ya tiene asignado ese acceso"
                );
        }

        excepcion.setAccesoIdAjustado(nuevoAccesoId);

        registrarMovimiento(
                turno.getId(),
                "CAMBIO_ACCESO",
                accesoAnterior.toString(),
                nuevoAccesoId.toString()
        );

        return excepciones.save(excepcion);
    }

    @Transactional
    public ExcepcionTurno cambiarTerminoHoy(
        Long observadorId,
        LocalTime nuevoTermino
    ) {
        TurnoObservador turno = obtenerTurnoHabitual(observadorId);

        ZonedDateTime momento = ZonedDateTime.now(ZONA);
        LocalDate hoy = momento.toLocalDate();
        LocalTime ahora = momento.toLocalTime();

        ExcepcionTurno excepcion = obtenerExcepcion(turno, hoy);

        validarJornadaModificable(turno, excepcion, hoy, ahora);

        LocalTime inicio = excepcion.getHoraInicioAjustada() != null
                ? excepcion.getHoraInicioAjustada()
                : turno.getHoraInicio();

        validarHorario(inicio, nuevoTermino);

        if (!nuevoTermino.isAfter(ahora)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La nueva hora de término debe ser futura"
                );
        }

        LocalTime terminoAnterior = excepcion.getHoraFinAjustada() != null
                ? excepcion.getHoraFinAjustada()
                : turno.getHoraFin();

        if (nuevoTermino.equals(terminoAnterior)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La hora de término no ha cambiado"
                );
        }

        String tipo = nuevoTermino.isAfter(terminoAnterior)
                ? "EXTENSION_HORARIO"
                : "REDUCCION_HORARIO";

        excepcion.setHoraFinAjustada(nuevoTermino);

        registrarMovimiento(
                turno.getId(),
                tipo,
                terminoAnterior.toString(),
                nuevoTermino.toString()
        );

        return excepciones.save(excepcion);
    }

    @Transactional
    public ExcepcionTurno finalizarTurnoAhora(Long observadorId) {
        TurnoObservador turno = obtenerTurnoHabitual(observadorId);

        ZonedDateTime momento = ZonedDateTime.now(ZONA);
        LocalDate hoy = momento.toLocalDate();
        LocalTime ahora = momento.toLocalTime();

        ExcepcionTurno excepcion = obtenerExcepcion(turno, hoy);

        validarJornadaModificable(turno, excepcion, hoy, ahora);

        LocalTime inicio = excepcion.getHoraInicioAjustada() != null
                ? excepcion.getHoraInicioAjustada()
                : turno.getHoraInicio();

        if (ahora.isBefore(inicio)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El turno todavía no comienza"
                );
        }

        LocalTime terminoAnterior = excepcion.getHoraFinAjustada() != null
                ? excepcion.getHoraFinAjustada()
                : turno.getHoraFin();

        excepcion.setFinalizadoEn(momento.toLocalDateTime());

        registrarMovimiento(
                turno.getId(),
                "FINALIZACION_ANTICIPADA",
                terminoAnterior.toString(),
                ahora.toString()
        );

        return excepciones.save(excepcion);
    }


    @Transactional(readOnly = true)
    public List<TurnoObservador> listarAsignacionesActivas() {
        return turnos.findByActivoTrue();
    }

    @Transactional(readOnly = true)
    public List<TurnoObservador> historialAsignaciones(Long observadorId) {
        validarObservador(observadorId);

        return turnos.findByObservadorIdOrderByIdDesc(observadorId);
    }

    @Transactional(readOnly = true)
    public List<ExcepcionTurno> listarExcepciones(Long turnoId) {
        if (!turnos.existsById(turnoId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Turno no encontrado"
            );
        }

        return excepciones.findByTurnoIdOrderByFechaDesc(turnoId);
    }

    private void registrarMovimiento(
        Long turnoId,
        String tipo,
        String valorAnterior,
        String valorNuevo
     ) {
        MovimientoTurno movimiento = new MovimientoTurno();

        movimiento.setTurnoId(turnoId);
        movimiento.setTipo(tipo);
        movimiento.setValorAnterior(valorAnterior);
        movimiento.setValorNuevo(valorNuevo);
        movimiento.setFechaHora(LocalDateTime.now(ZONA));

        movimientos.save(movimiento);
     }

    @Transactional(readOnly = true)
    public List<MovimientoTurno> listarMovimientos(Long turnoId) {
        if (!turnos.existsById(turnoId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Turno no encontrado");
        }
        return movimientos.findByTurnoIdOrderByFechaHoraDesc(turnoId);
    }
}