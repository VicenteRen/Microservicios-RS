package cl.rinconsur.observaciones.service;

import cl.rinconsur.observaciones.model.RegistroObservacion;
import cl.rinconsur.observaciones.repository.RegistroObservacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegistroObservacionServiceTest {

    @Mock
    private RegistroObservacionRepository repository;

    private RegistroObservacionService service;
    private RestClient usuariosClient;
    private RestClient accesosClient;

    @BeforeEach
    void configurar() {
        service = new RegistroObservacionService(repository);
        usuariosClient = mock(RestClient.class);
        accesosClient = mock(RestClient.class);
        ReflectionTestUtils.setField(service, "usuariosClient", usuariosClient);
        ReflectionTestUtils.setField(service, "accesosClient", accesosClient);
    }

    private void prepararTurnoRespuesta(long usuarioId, RegistroObservacionService.EstadoTurnoApi respuesta) {
        RestClient.RequestHeadersUriSpec<?> getSpec = mock(RestClient.RequestHeadersUriSpec.class);
        RestClient.RequestHeadersSpec<?> headersSpec = mock(RestClient.RequestHeadersSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        doReturn(getSpec).when(usuariosClient).get();
        doReturn(headersSpec).when(getSpec)
                .uri("/api/usuarios/turnos/observadores/{id}/hoy", usuarioId);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(RegistroObservacionService.EstadoTurnoApi.class)).thenReturn(respuesta);
    }

    private void prepararTurnoError(long usuarioId, RuntimeException error) {
        RestClient.RequestHeadersUriSpec<?> getSpec = mock(RestClient.RequestHeadersUriSpec.class);
        RestClient.RequestHeadersSpec<?> headersSpec = mock(RestClient.RequestHeadersSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        doReturn(getSpec).when(usuariosClient).get();
        doReturn(headersSpec).when(getSpec)
                .uri("/api/usuarios/turnos/observadores/{id}/hoy", usuarioId);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(RegistroObservacionService.EstadoTurnoApi.class)).thenThrow(error);
    }

    private void prepararAccesosActivos(RegistroObservacionService.AccesoApi[] accesos) {
        RestClient.RequestHeadersUriSpec<?> getSpec = mock(RestClient.RequestHeadersUriSpec.class);
        RestClient.RequestHeadersSpec<?> headersSpec = mock(RestClient.RequestHeadersSpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        doReturn(getSpec).when(accesosClient).get();
        doReturn(headersSpec).when(getSpec).uri("/api/accesos/activos");
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(RegistroObservacionService.AccesoApi[].class)).thenReturn(accesos);
    }

    private void prepararTurnoValido(long usuarioId, long accesoId, String codigo, String nombre) {
        prepararTurnoRespuesta(
                usuarioId,
                new RegistroObservacionService.EstadoTurnoApi(true, "EN_TURNO", accesoId)
        );
        prepararAccesosActivos(new RegistroObservacionService.AccesoApi[]{
                new RegistroObservacionService.AccesoApi(accesoId, codigo, nombre)
        });
    }

    @Test
    void guardar_conClasificacionTransito_fuerzaComprasExternasEnFalse() {
        prepararTurnoValido(1L, 10L, "A1", "Acceso Norte");

        RegistroObservacion registro = new RegistroObservacion();
        registro.setClasificacion("Tránsito");
        registro.setTieneComprasExternas(true);
        registro.setAccesoDestino("A1 - Acceso Norte");
        registro.setUsuarioId(1L);

        when(repository.save(any(RegistroObservacion.class))).thenAnswer(inv -> inv.getArgument(0));

        RegistroObservacion guardado = service.guardar(registro);

        assertTrue(guardado.getActivo());
        assertFalse(guardado.getTieneComprasExternas());
        verify(repository, times(1)).save(registro);
    }

    @Test
    void guardar_conClasificacionVisita_mantieneComprasExternasEnTrue() {
        prepararTurnoValido(1L, 10L, "A1", "Acceso Norte");

        RegistroObservacion registro = new RegistroObservacion();
        registro.setClasificacion("Visita");
        registro.setTieneComprasExternas(true);
        registro.setAccesoDestino("A1 - Acceso Norte");
        registro.setUsuarioId(1L);

        when(repository.save(any(RegistroObservacion.class))).thenAnswer(inv -> inv.getArgument(0));

        RegistroObservacion guardado = service.guardar(registro);

        assertTrue(guardado.getActivo());
        assertTrue(guardado.getTieneComprasExternas());
    }

    @Test
    void guardar_sinTurnoPermitido_retornaForbidden() {
        prepararTurnoRespuesta(1L, new RegistroObservacionService.EstadoTurnoApi(false, "SIN_TURNO", null));

        RegistroObservacion registro = new RegistroObservacion();
        registro.setUsuarioId(1L);
        registro.setAccesoDestino("A1 - Acceso Norte");

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.guardar(registro));
        assertEquals(403, error.getStatusCode().value());
        verifyNoInteractions(repository);
    }

    @Test
    void guardar_conAccesoDistintoAlAsignado_retornaForbidden() {
        prepararTurnoValido(1L, 10L, "A1", "Acceso Norte");

        RegistroObservacion registro = new RegistroObservacion();
        registro.setUsuarioId(1L);
        registro.setAccesoDestino("A2 - Acceso Sur");

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.guardar(registro));
        assertEquals(403, error.getStatusCode().value());
        verifyNoInteractions(repository);
    }

    @Test
    void guardar_conAccesoAsignadoDeshabilitado_retornaForbidden() {
        prepararTurnoRespuesta(1L, new RegistroObservacionService.EstadoTurnoApi(true, "EN_TURNO", 99L));
        prepararAccesosActivos(new RegistroObservacionService.AccesoApi[]{
                new RegistroObservacionService.AccesoApi(10L, "A1", "Acceso Norte")
        });

        RegistroObservacion registro = new RegistroObservacion();
        registro.setUsuarioId(1L);
        registro.setAccesoDestino("A1 - Acceso Norte");

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.guardar(registro));
        assertEquals(403, error.getStatusCode().value());
        verifyNoInteractions(repository);
    }

    @Test
    void guardar_conError4xxEnUsuarios_retornaForbidden() {
        prepararTurnoError(1L, new HttpClientErrorException(HttpStatus.NOT_FOUND));

        RegistroObservacion registro = new RegistroObservacion();
        registro.setUsuarioId(1L);

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.guardar(registro));
        assertEquals(403, error.getStatusCode().value());
    }

    @Test
    void guardar_conError5xxEnUsuarios_retornaServiceUnavailable() {
        prepararTurnoError(1L, new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        RegistroObservacion registro = new RegistroObservacion();
        registro.setUsuarioId(1L);

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.guardar(registro));
        assertEquals(503, error.getStatusCode().value());
    }

    @Test
    void guardar_conErrorDeConexion_retornaServiceUnavailable() {
        prepararTurnoError(1L, new ResourceAccessException("Sin conexión"));

        RegistroObservacion registro = new RegistroObservacion();
        registro.setUsuarioId(1L);

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.guardar(registro));
        assertEquals(503, error.getStatusCode().value());
    }

    @Test
    void listarPorUsuario_conUsuarioExistente_retornaRegistrosActivos() {
        RegistroObservacion obs = new RegistroObservacion();
        obs.setId(10L);
        obs.setUsuarioId(2L);
        obs.setActivo(true);

        when(repository.findByUsuarioIdAndActivoTrueOrderByIdDesc(2L)).thenReturn(List.of(obs));

        List<RegistroObservacion> resultado = service.listarPorUsuario(2L);

        assertEquals(1, resultado.size());
        assertEquals(2L, resultado.get(0).getUsuarioId());
    }

    @Test
    void filtrar_sinFecha_retornaListaVaciaSinConsultarRepositorio() {
        List<RegistroObservacion> resultado = service.filtrar(
                null, null, null, null, null, null, null
        );

        assertTrue(resultado.isEmpty());
        verifyNoInteractions(repository);
    }

    @Test
    void filtrar_conFechaLegacyIso_consultaUnSoloDia() {
        LocalDate fecha = LocalDate.now().minusDays(2);
        RegistroObservacion obs = new RegistroObservacion();
        obs.setId(1L);

        when(repository.filtrarObservaciones(
                fecha, fecha, false, List.of(-1L), false, List.of("__SIN_FILTRO__")
        )).thenReturn(List.of(obs));

        List<RegistroObservacion> resultado = service.filtrar(
                null, null, null, null, fecha.toString(), null, null
        );

        assertEquals(1, resultado.size());
    }

    @Test
    void filtrar_conRangoYMultiplesUsuariosYAccesos_normalizaYConsulta() {
        LocalDate desde = LocalDate.now().minusDays(5);
        LocalDate hasta = LocalDate.now();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        RegistroObservacion obs = new RegistroObservacion();
        obs.setId(5L);

        when(repository.filtrarObservaciones(
                desde,
                hasta,
                true,
                List.of(1L, 2L, 3L),
                true,
                List.of("a1 - acceso norte", "a3 - estacionamiento", "a2 - acceso sur")
        )).thenReturn(List.of(obs));

        List<RegistroObservacion> resultado = service.filtrar(
                Arrays.asList(1L, null, 2L, 1L),
                3L,
                desde.format(fmt),
                hasta.format(fmt),
                null,
                Arrays.asList("  A1 - Acceso Norte ", " ", "a3 - estacionamiento"),
                " A2 - Acceso Sur "
        );

        assertEquals(1, resultado.size());
        assertEquals(5L, resultado.get(0).getId());
    }

    @Test
    void filtrar_conFechaHastaAnteriorADesde_retornaBadRequest() {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        String desde = LocalDate.now().format(fmt);
        String hasta = LocalDate.now().minusDays(1).format(fmt);

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.filtrar(null, null, desde, hasta, null, null, null)
        );

        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(repository);
    }

    @Test
    void filtrar_conFechaFutura_retornaBadRequest() {
        String manana = LocalDate.now().plusDays(1)
                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.filtrar(null, null, manana, null, null, null, null)
        );

        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void filtrar_conFormatoInvalido_retornaBadRequest() {
        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.filtrar(null, null, "99/99/2026", null, null, null, null)
        );

        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void anular_conMotivoCorto_retornaBadRequest() {
        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.anular(1L, "214297353", "Clave123!", "Error")
        );

        assertEquals(400, error.getStatusCode().value());
        verify(repository, never()).save(any());
    }

    @Test
    void anular_sinContrasena_retornaBadRequest() {
        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.anular(1L, "214297353", "", "Registro duplicado por error")
        );

        assertEquals(400, error.getStatusCode().value());
        verify(repository, never()).save(any());
    }
}