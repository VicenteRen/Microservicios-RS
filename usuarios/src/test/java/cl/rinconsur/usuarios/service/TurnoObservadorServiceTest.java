package cl.rinconsur.usuarios.service;

import cl.rinconsur.usuarios.model.ExcepcionTurno;
import cl.rinconsur.usuarios.model.MovimientoTurno;
import cl.rinconsur.usuarios.model.TurnoObservador;
import cl.rinconsur.usuarios.model.Usuario;
import cl.rinconsur.usuarios.repository.ExcepcionTurnoRepository;
import cl.rinconsur.usuarios.repository.MovimientoTurnoRepository;
import cl.rinconsur.usuarios.repository.TurnoObservadorRepository;
import cl.rinconsur.usuarios.repository.UsuarioRepository;
import cl.rinconsur.usuarios.service.TurnoObservadorService.EstadoTurno;
import cl.rinconsur.usuarios.service.TurnoObservadorService.SolicitudTurno;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TurnoObservadorServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Santiago");

    @Mock
    private UsuarioRepository usuarios;
    @Mock
    private TurnoObservadorRepository turnos;
    @Mock
    private ExcepcionTurnoRepository excepciones;
    @Mock
    private MovimientoTurnoRepository movimientos;

    private RestClient clienteAccesos;
    private TurnoObservadorService service;
    private LocalDate hoy;
    private LocalTime ahora;
    private String diaHoy;
    private String diaLibre;

    @BeforeEach
    void setUp() {
        clienteAccesos = mock(RestClient.class);
        service = new TurnoObservadorService(usuarios, turnos, excepciones, movimientos);
        ReflectionTestUtils.setField(service, "clienteAccesos", clienteAccesos);

        ZonedDateTime momento = ZonedDateTime.now(ZONA);
        hoy = momento.toLocalDate();
        ahora = momento.toLocalTime();
        diaHoy = String.valueOf(hoy.getDayOfWeek().getValue());
        diaLibre = String.valueOf(hoy.plusDays(1).getDayOfWeek().getValue());
    }

    private Usuario crearObservador(Long id, boolean activo, Long rolId) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setActivo(activo);
        u.setRolId(rolId);
        return u;
    }

    private TurnoObservador crearTurno(
            Long id, Long observadorId, Long accesoId,
            String dias, LocalTime inicio, LocalTime fin
    ) {
        TurnoObservador t = new TurnoObservador();
        t.setId(id);
        t.setObservadorId(observadorId);
        t.setAccesoId(accesoId);
        t.setDiasSemana(dias);
        t.setHoraInicio(inicio);
        t.setHoraFin(fin);
        t.setActivo(true);
        return t;
    }

    private Object crearArregloAccesos(Long... ids) {
        try {
            Class<?> clase = Class.forName(
                    "cl.rinconsur.usuarios.service.TurnoObservadorService$AccesoApi"
            );
            Constructor<?> ctor = clase.getDeclaredConstructor(
                    Long.class, String.class, String.class, Boolean.class
            );
            ctor.setAccessible(true);
            Object arreglo = Array.newInstance(clase, ids.length);
            for (int i = 0; i < ids.length; i++) {
                Object item = ctor.newInstance(ids[i], "A" + (i + 1), "Acceso " + (i + 1), true);
                Array.set(arreglo, i, item);
            }
            return arreglo;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private void mockearAccesosActivos(Long... ids) {
        RestClient.RequestHeadersUriSpec<?> getSpec = mock(RestClient.RequestHeadersUriSpec.class);
        RestClient.RequestHeadersSpec<?> headersSpec = mock(RestClient.RequestHeadersSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        doReturn(getSpec).when(clienteAccesos).get();
        doReturn(headersSpec).when(getSpec).uri("/api/accesos/activos");
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        doReturn(crearArregloAccesos(ids)).when(responseSpec).body(any(Class.class));
    }

    @SuppressWarnings("unchecked")
    private void mockearErrorAccesos() {
        RestClient.RequestHeadersUriSpec<?> getSpec = mock(RestClient.RequestHeadersUriSpec.class);
        RestClient.RequestHeadersSpec<?> headersSpec = mock(RestClient.RequestHeadersSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        doReturn(getSpec).when(clienteAccesos).get();
        doReturn(headersSpec).when(getSpec).uri("/api/accesos/activos");
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        doThrow(new ResourceAccessException("Sin conexión")).when(responseSpec).body(any(Class.class));
    }

    @Test
    void asignarHabitual_solicitudNula_lanzaBadRequest() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.asignarHabitual(null)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void asignarHabitual_validacionesObservadorYAcceso() {
        SolicitudTurno sinObs = new SolicitudTurno(null, 1L, "1,2", LocalTime.of(9, 0), LocalTime.of(17, 0));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.asignarHabitual(sinObs)).getStatusCode());

        when(usuarios.findById(99L)).thenReturn(Optional.empty());
        SolicitudTurno noExiste = new SolicitudTurno(99L, 1L, "1,2", LocalTime.of(9, 0), LocalTime.of(17, 0));
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.asignarHabitual(noExiste)).getStatusCode());

        when(usuarios.findById(2L)).thenReturn(Optional.of(crearObservador(2L, true, 2L)));
        SolicitudTurno esAdmin = new SolicitudTurno(2L, 1L, "1,2", LocalTime.of(9, 0), LocalTime.of(17, 0));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.asignarHabitual(esAdmin)).getStatusCode());

        when(usuarios.findById(3L)).thenReturn(Optional.of(crearObservador(3L, false, 1L)));
        SolicitudTurno inactivo = new SolicitudTurno(3L, 1L, "1,2", LocalTime.of(9, 0), LocalTime.of(17, 0));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.asignarHabitual(inactivo)).getStatusCode());

        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));
        SolicitudTurno sinAcceso = new SolicitudTurno(1L, null, "1,2", LocalTime.of(9, 0), LocalTime.of(17, 0));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.asignarHabitual(sinAcceso)).getStatusCode());

        mockearAccesosActivos(10L);
        SolicitudTurno accesoInvalido = new SolicitudTurno(1L, 99L, "1,2", LocalTime.of(9, 0), LocalTime.of(17, 0));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.asignarHabitual(accesoInvalido)).getStatusCode());

        mockearErrorAccesos();
        SolicitudTurno accesoCaido = new SolicitudTurno(1L, 10L, "1,2", LocalTime.of(9, 0), LocalTime.of(17, 0));
        assertEquals(HttpStatus.BAD_GATEWAY,
                assertThrows(ResponseStatusException.class, () -> service.asignarHabitual(accesoCaido)).getStatusCode());
    }

    @Test
    void asignarHabitual_validacionesDiasYHorario() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));
        mockearAccesosActivos(10L);

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, " ", LocalTime.of(9, 0), LocalTime.of(17, 0)))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,8", LocalTime.of(9, 0), LocalTime.of(17, 0)))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,1", LocalTime.of(9, 0), LocalTime.of(17, 0)))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,x", LocalTime.of(9, 0), LocalTime.of(17, 0)))).getStatusCode());

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,2", null, LocalTime.of(17, 0)))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,2", LocalTime.of(7, 30), LocalTime.of(15, 0)))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,2", LocalTime.of(15, 0), LocalTime.of(22, 30)))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,2", LocalTime.of(16, 0), LocalTime.of(15, 0)))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,2", LocalTime.of(8, 0), LocalTime.of(19, 0)))).getStatusCode());
    }

    @Test
    void asignarHabitual_primeraAsignacion_normalizaDiasYRegistraMovimiento() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));
        mockearAccesosActivos(10L);
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.empty());
        when(turnos.save(any(TurnoObservador.class))).thenAnswer(inv -> {
            TurnoObservador t = inv.getArgument(0);
            t.setId(50L);
            return t;
        });

        TurnoObservador guardado = service.asignarHabitual(
                new SolicitudTurno(1L, 10L, " 5, 1 , 3 ", LocalTime.of(9, 0), LocalTime.of(18, 0))
        );

        assertEquals(50L, guardado.getId());
        assertEquals("1,3,5", guardado.getDiasSemana());
        assertTrue(guardado.getActivo());

        ArgumentCaptor<MovimientoTurno> captor = ArgumentCaptor.forClass(MovimientoTurno.class);
        verify(movimientos).save(captor.capture());
        assertEquals("ASIGNACION_HABITUAL", captor.getValue().getTipo());
        assertNull(captor.getValue().getValorAnterior());
    }

    @Test
    void asignarHabitual_conJornadaEnCurso_lanzaBadRequest() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));
        mockearAccesosActivos(10L);

        TurnoObservador actual = crearTurno(20L, 1L, 10L, diaHoy, LocalTime.MIN, LocalTime.MAX);
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(actual));
        when(excepciones.findByTurnoIdAndFecha(20L, hoy)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,2,3", LocalTime.of(10, 0), LocalTime.of(19, 0))));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(turnos, never()).save(any());
    }

    @Test
    void asignarHabitual_conExcepcionPendiente_lanzaBadRequest() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));
        mockearAccesosActivos(10L);

        TurnoObservador actual = crearTurno(20L, 1L, 10L, diaLibre, LocalTime.of(23, 58), LocalTime.MAX);
        ExcepcionTurno ajuste = new ExcepcionTurno();
        ajuste.setTurnoId(20L);
        ajuste.setFecha(hoy);
        ajuste.setAccesoIdAjustado(11L);

        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(actual));
        when(excepciones.findByTurnoIdAndFecha(20L, hoy)).thenReturn(Optional.of(ajuste));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.asignarHabitual(new SolicitudTurno(1L, 10L, "1,2", LocalTime.of(9, 0), LocalTime.of(17, 0))));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void asignarHabitual_enDiaLibre_reemplazaSinConservarExcepcion() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));
        mockearAccesosActivos(11L);

        TurnoObservador actual = crearTurno(20L, 1L, 10L, diaLibre, LocalTime.of(9, 0), LocalTime.of(18, 0));
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(actual));
        when(excepciones.findByTurnoIdAndFecha(20L, hoy)).thenReturn(Optional.empty());
        when(turnos.save(any(TurnoObservador.class))).thenAnswer(inv -> {
            TurnoObservador t = inv.getArgument(0);
            t.setId(21L);
            return t;
        });

        TurnoObservador nuevo = service.asignarHabitual(
                new SolicitudTurno(1L, 11L, "1,3,5", LocalTime.of(10, 0), LocalTime.of(19, 0))
        );

        assertFalse(actual.getActivo());
        assertEquals(21L, nuevo.getId());
        verify(turnos).saveAndFlush(actual);
        verify(excepciones, never()).save(any());

        ArgumentCaptor<MovimientoTurno> captor = ArgumentCaptor.forClass(MovimientoTurno.class);
        verify(movimientos).save(captor.capture());
        assertEquals("CAMBIO_HABITUAL", captor.getValue().getTipo());
        assertNotNull(captor.getValue().getValorAnterior());
    }

    @Test
    void asignarHabitual_conJornadaFinalizadaManualmente_conservaExcepcionEnNuevoTurno() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));
        mockearAccesosActivos(12L);

        TurnoObservador actual = crearTurno(20L, 1L, 10L, diaHoy, LocalTime.of(9, 0), LocalTime.of(18, 0));
        ExcepcionTurno finManual = new ExcepcionTurno();
        finManual.setTurnoId(20L);
        finManual.setFecha(hoy);
        finManual.setAccesoIdAjustado(11L);
        finManual.setHoraInicioAjustada(LocalTime.of(9, 30));
        finManual.setHoraFinAjustada(LocalTime.of(17, 0));
        finManual.setFinalizadoEn(LocalDateTime.of(hoy, LocalTime.of(10, 0)));

        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(actual));
        when(excepciones.findByTurnoIdAndFecha(20L, hoy)).thenReturn(Optional.of(finManual));
        when(turnos.save(any(TurnoObservador.class))).thenAnswer(inv -> {
            TurnoObservador t = inv.getArgument(0);
            t.setId(22L);
            return t;
        });

        service.asignarHabitual(new SolicitudTurno(1L, 12L, "1,3,5", LocalTime.of(8, 0), LocalTime.of(16, 0)));

        ArgumentCaptor<ExcepcionTurno> excCaptor = ArgumentCaptor.forClass(ExcepcionTurno.class);
        verify(excepciones).save(excCaptor.capture());
        assertEquals(22L, excCaptor.getValue().getTurnoId());
        assertEquals(11L, excCaptor.getValue().getAccesoIdAjustado());
        assertEquals(finManual.getFinalizadoEn(), excCaptor.getValue().getFinalizadoEn());
    }

    @Test
    void consultarHoy_cubreTodosLosEstados() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));

        // SIN_TURNO
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.empty());
        EstadoTurno sinTurno = service.consultarHoy(1L);
        assertFalse(sinTurno.permitido());
        assertEquals("SIN_TURNO", sinTurno.estado());

        // DIA_LIBRE
        TurnoObservador libre = crearTurno(1L, 1L, 10L, diaLibre, LocalTime.of(9, 0), LocalTime.of(18, 0));
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(libre));
        when(excepciones.findByTurnoIdAndFecha(1L, hoy)).thenReturn(Optional.empty());
        EstadoTurno estadoLibre = service.consultarHoy(1L);
        assertFalse(estadoLibre.permitido());
        assertEquals("DIA_LIBRE", estadoLibre.estado());

        // EN_TURNO con excepción de horario y acceso
        TurnoObservador activo = crearTurno(2L, 1L, 10L, diaHoy, LocalTime.of(9, 0), LocalTime.of(18, 0));
        ExcepcionTurno ajuste = new ExcepcionTurno();
        ajuste.setTurnoId(2L);
        ajuste.setFecha(hoy);
        ajuste.setAccesoIdAjustado(15L);
        ajuste.setHoraInicioAjustada(LocalTime.MIN);
        ajuste.setHoraFinAjustada(LocalTime.MAX);

        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(activo));
        when(excepciones.findByTurnoIdAndFecha(2L, hoy)).thenReturn(Optional.of(ajuste));
        EstadoTurno enTurno = service.consultarHoy(1L);
        assertTrue(enTurno.permitido());
        assertEquals("EN_TURNO", enTurno.estado());
        assertEquals(15L, enTurno.accesoId());

        // FINALIZADO_HOY
        ajuste.setFinalizadoEn(LocalDateTime.of(hoy, LocalTime.of(10, 0)));
        EstadoTurno finalizado = service.consultarHoy(1L);
        assertFalse(finalizado.permitido());
        assertEquals("FINALIZADO_HOY", finalizado.estado());

        // FUERA_HORARIO
        LocalTime inicioFuera = ahora.isBefore(LocalTime.of(12, 0)) ? LocalTime.of(20, 0) : LocalTime.of(0, 1);
        LocalTime finFuera = ahora.isBefore(LocalTime.of(12, 0)) ? LocalTime.of(21, 0) : LocalTime.of(0, 2);
        TurnoObservador fueraTurno = crearTurno(3L, 1L, 10L, diaHoy, inicioFuera, finFuera);
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(fueraTurno));
        when(excepciones.findByTurnoIdAndFecha(3L, hoy)).thenReturn(Optional.empty());
        EstadoTurno fuera = service.consultarHoy(1L);
        assertFalse(fuera.permitido());
        assertEquals("FUERA_HORARIO", fuera.estado());
    }

    @Test
    void cambiarAccesoHoy_validoYErrores() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));

        // Sin turno
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.cambiarAccesoHoy(1L, 11L)).getStatusCode());

        // No trabaja hoy
        TurnoObservador libre = crearTurno(1L, 1L, 10L, diaLibre, LocalTime.of(9, 0), LocalTime.of(18, 0));
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(libre));
        when(excepciones.findByTurnoIdAndFecha(1L, hoy)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.cambiarAccesoHoy(1L, 11L)).getStatusCode());

        // Jornada ya finalizada
        TurnoObservador conFin = crearTurno(2L, 1L, 10L, diaHoy, LocalTime.MIN, LocalTime.MAX);
        ExcepcionTurno finalizada = new ExcepcionTurno();
        finalizada.setTurnoId(2L);
        finalizada.setFecha(hoy);
        finalizada.setFinalizadoEn(LocalDateTime.of(hoy, LocalTime.of(10, 0)));
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(conFin));
        when(excepciones.findByTurnoIdAndFecha(2L, hoy)).thenReturn(Optional.of(finalizada));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.cambiarAccesoHoy(1L, 11L)).getStatusCode());

        // Turno ya terminó por horario
        TurnoObservador terminado = crearTurno(3L, 1L, 10L, diaHoy, LocalTime.MIN, LocalTime.MIN);
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(terminado));
        when(excepciones.findByTurnoIdAndFecha(3L, hoy)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.cambiarAccesoHoy(1L, 11L)).getStatusCode());

        // Mismo acceso ya asignado y cambio válido
        TurnoObservador vigente = crearTurno(4L, 1L, 10L, diaHoy, LocalTime.MIN, LocalTime.MAX);
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(vigente));
        when(excepciones.findByTurnoIdAndFecha(4L, hoy)).thenReturn(Optional.empty());
        mockearAccesosActivos(10L, 11L);

        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.cambiarAccesoHoy(1L, 10L)).getStatusCode());

        when(excepciones.save(any(ExcepcionTurno.class))).thenAnswer(inv -> inv.getArgument(0));
        ExcepcionTurno resultado = service.cambiarAccesoHoy(1L, 11L);
        assertEquals(11L, resultado.getAccesoIdAjustado());

        ArgumentCaptor<MovimientoTurno> captor = ArgumentCaptor.forClass(MovimientoTurno.class);
        verify(movimientos).save(captor.capture());
        assertEquals("CAMBIO_ACCESO", captor.getValue().getTipo());
        assertEquals("10", captor.getValue().getValorAnterior());
        assertEquals("11", captor.getValue().getValorNuevo());
    }

    @Test
    void cambiarTerminoHoy_extensionReduccionYErrores() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));

        LocalTime inicioActual = ahora.isBefore(LocalTime.of(12, 0))
                ? LocalTime.of(8, 0)
                : LocalTime.of(12, 0);
        LocalTime finActual = ahora.isBefore(LocalTime.of(12, 0))
                ? LocalTime.of(17, 0)
                : LocalTime.of(21, 55);
        LocalTime horaExtension = finActual.plusMinutes(5);
        LocalTime horaReduccion = finActual.minusMinutes(5);

        TurnoObservador activo = crearTurno(2L, 1L, 10L, diaHoy, inicioActual, finActual);
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(activo));
        when(excepciones.findByTurnoIdAndFecha(2L, hoy)).thenReturn(Optional.empty());
        when(excepciones.save(any(ExcepcionTurno.class))).thenAnswer(inv -> inv.getArgument(0));

        // Hora pasada (<= ahora)
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.cambiarTerminoHoy(1L, ahora.minusMinutes(1))).getStatusCode());

        // Misma hora de término
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.cambiarTerminoHoy(1L, finActual)).getStatusCode());

        // Extensión
        ExcepcionTurno extendida = service.cambiarTerminoHoy(1L, horaExtension);
        assertEquals(horaExtension, extendida.getHoraFinAjustada());

        // Reducción
        ExcepcionTurno reducida = service.cambiarTerminoHoy(1L, horaReduccion);
        assertEquals(horaReduccion, reducida.getHoraFinAjustada());

        ArgumentCaptor<MovimientoTurno> captor = ArgumentCaptor.forClass(MovimientoTurno.class);
        verify(movimientos, times(2)).save(captor.capture());
        assertEquals("EXTENSION_HORARIO", captor.getAllValues().get(0).getTipo());
        assertEquals("REDUCCION_HORARIO", captor.getAllValues().get(1).getTipo());
    }

    @Test
    void finalizarTurnoAhora_antesDeInicioYValido() {
        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));

        // Antes de que empiece
        TurnoObservador futuro = crearTurno(3L, 1L, 10L, diaHoy, LocalTime.of(23, 59), LocalTime.MAX);
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(futuro));
        when(excepciones.findByTurnoIdAndFecha(3L, hoy)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.finalizarTurnoAhora(1L)).getStatusCode());

        // En curso
        TurnoObservador enCurso = crearTurno(2L, 1L, 10L, diaHoy, LocalTime.MIN, LocalTime.MAX);
        when(turnos.findFirstByObservadorIdAndActivoTrueOrderByIdDesc(1L)).thenReturn(Optional.of(enCurso));
        when(excepciones.findByTurnoIdAndFecha(2L, hoy)).thenReturn(Optional.empty());
        when(excepciones.save(any(ExcepcionTurno.class))).thenAnswer(inv -> inv.getArgument(0));

        ExcepcionTurno finalizada = service.finalizarTurnoAhora(1L);
        assertNotNull(finalizada.getFinalizadoEn());

        ArgumentCaptor<MovimientoTurno> captor = ArgumentCaptor.forClass(MovimientoTurno.class);
        verify(movimientos).save(captor.capture());
        assertEquals("FINALIZACION_ANTICIPADA", captor.getValue().getTipo());
    }

    @Test
    void consultasDeListadosYExcepcionesNoEncontrado() {
        TurnoObservador turno = crearTurno(2L, 1L, 10L, "1,3,5", LocalTime.of(9, 0), LocalTime.of(18, 0));
        when(turnos.findByActivoTrue()).thenReturn(List.of(turno));
        assertEquals(1, service.listarAsignacionesActivas().size());

        when(usuarios.findById(1L)).thenReturn(Optional.of(crearObservador(1L, true, 1L)));
        when(turnos.findByObservadorIdOrderByIdDesc(1L)).thenReturn(List.of(turno));
        assertEquals(1, service.historialAsignaciones(1L).size());

        when(turnos.existsById(99L)).thenReturn(false);
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.listarExcepciones(99L)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.listarMovimientos(99L)).getStatusCode());

        when(turnos.existsById(2L)).thenReturn(true);
        when(excepciones.findByTurnoIdOrderByFechaDesc(2L)).thenReturn(List.of(new ExcepcionTurno()));
        when(movimientos.findByTurnoIdOrderByFechaHoraDesc(2L)).thenReturn(List.of(new MovimientoTurno()));
        assertEquals(1, service.listarExcepciones(2L).size());
        assertEquals(1, service.listarMovimientos(2L).size());
    }
}