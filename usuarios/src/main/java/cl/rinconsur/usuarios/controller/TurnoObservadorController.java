
package cl.rinconsur.usuarios.controller;

import cl.rinconsur.usuarios.model.TurnoObservador;
import cl.rinconsur.usuarios.model.ExcepcionTurno;
import cl.rinconsur.usuarios.service.TurnoObservadorService;
import cl.rinconsur.usuarios.service.TurnoObservadorService.SolicitudTurno;
import cl.rinconsur.usuarios.service.TurnoObservadorService.EstadoTurno;
import cl.rinconsur.usuarios.model.MovimientoTurno;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalTime;
import java.util.List;

@RestController
@RequestMapping("/api/usuarios/turnos")
@CrossOrigin(origins = "*")
@Tag(
    name = "Gestión de Turnos",
    description = "Asignación de horarios semanales, consulta de turnos y administración de excepciones diarias de los observadores."
)
public class TurnoObservadorController {

    private final TurnoObservadorService service;

    public TurnoObservadorController(TurnoObservadorService service) {
        this.service = service;
    }

    public record CambioAcceso(Long accesoId) {}

    public record CambioHorario(LocalTime horaFin) {}

    @Operation(
        summary = "Asignar o modificar turno habitual",
        description = "Asigna a un observador un acceso habilitado, días de trabajo y horario semanal recurrente. Si ya existe una asignación activa, la reemplaza conservando la anterior como inactiva. Los horarios deben estar entre las 08:00 y las 22:00, sin superar 10 horas diarias."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Turno habitual asignado correctamente"),
        @ApiResponse(responseCode = "400", description = "Datos inválidos, horario incorrecto u observador o acceso no habilitado"),
        @ApiResponse(responseCode = "404", description = "Observador no encontrado"),
        @ApiResponse(responseCode = "502", description = "No fue posible consultar el microservicio Accesos")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TurnoObservador asignarHabitual(
            @RequestBody SolicitudTurno solicitud
    ) {
        return service.asignarHabitual(solicitud);
    }

    @Operation(
        summary = "Listar turnos habituales activos",
        description = "Obtiene todas las asignaciones semanales que se encuentran activas."
    )
    @ApiResponse(responseCode = "200", description = "Listado de asignaciones obtenido correctamente")
    @GetMapping("/activos")
    public List<TurnoObservador> listarActivos() {
        return service.listarAsignacionesActivas();
    }

    @Operation(
        summary = "Consultar historial de asignaciones de un observador",
        description = "Obtiene las asignaciones habituales vigentes y anteriores del observador. Esta consulta no modifica el historial de observaciones."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Historial de asignaciones obtenido correctamente"),
        @ApiResponse(responseCode = "404", description = "Observador no encontrado")
    })
    @GetMapping("/observadores/{observadorId}/historial")
    public List<TurnoObservador> historialAsignaciones(
            @Parameter(description = "ID del observador", required = true)
            @PathVariable Long observadorId
    ) {
        return service.historialAsignaciones(observadorId);
    }

    @Operation(
        summary = "Consultar turno del día",
        description = "Consulta el turno correspondiente a la fecha y hora actual del servidor, considerando el horario habitual y las excepciones aplicadas hoy."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Estado del turno obtenido correctamente"),
        @ApiResponse(responseCode = "404", description = "Observador no encontrado")
    })
    @GetMapping("/observadores/{observadorId}/hoy")
    public EstadoTurno consultarHoy(
            @Parameter(description = "ID del observador", required = true)
            @PathVariable Long observadorId
    ) {
        return service.consultarHoy(observadorId);
    }

    @Operation(
        summary = "Consultar excepciones de un turno",
        description = "Lista las modificaciones diarias registradas para una asignación habitual, como cambios temporales de acceso, ajustes de horario y finalizaciones anticipadas."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Excepciones obtenidas correctamente"),
        @ApiResponse(responseCode = "404", description = "Turno no encontrado")
    })
    @GetMapping("/{turnoId}/excepciones")
    public List<ExcepcionTurno> listarExcepciones(
            @Parameter(description = "ID de la asignación habitual", required = true)
            @PathVariable Long turnoId
    ) {
        return service.listarExcepciones(turnoId);
    }

    @Operation(
        summary = "Cambiar el acceso solamente por hoy",
        description = "Asigna temporalmente otro acceso habilitado para la jornada actual, sin modificar el acceso habitual de las próximas jornadas."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Acceso temporal actualizado correctamente"),
        @ApiResponse(responseCode = "400", description = "Turno no disponible, jornada finalizada o acceso inválido"),
        @ApiResponse(responseCode = "404", description = "Observador no encontrado"),
        @ApiResponse(responseCode = "502", description = "No fue posible consultar el microservicio Accesos")
    })
    @PutMapping("/observadores/{observadorId}/acceso-hoy")
    public ExcepcionTurno cambiarAccesoHoy(
            @Parameter(description = "ID del observador", required = true)
            @PathVariable Long observadorId,
            @RequestBody CambioAcceso datos
    ) {
        return service.cambiarAccesoHoy(
                observadorId,
                datos.accesoId()
        );
    }

    @Operation(
        summary = "Modificar la hora de término solamente por hoy",
        description = "Permite adelantar o extender el término de la jornada actual. La nueva hora debe ser futura, estar dentro del rango operativo de 08:00 a 22:00 y respetar el máximo de 10 horas diarias."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Hora de término actualizada correctamente"),
        @ApiResponse(responseCode = "400", description = "Hora inválida, jornada finalizada o límite de duración superado"),
        @ApiResponse(responseCode = "404", description = "Observador no encontrado")
    })
    @PutMapping("/observadores/{observadorId}/termino-hoy")
    public ExcepcionTurno cambiarTerminoHoy(
            @Parameter(description = "ID del observador", required = true)
            @PathVariable Long observadorId,
            @RequestBody CambioHorario datos
    ) {
        return service.cambiarTerminoHoy(
                observadorId,
                datos.horaFin()
        );
    }

    @Operation(
        summary = "Finalizar inmediatamente el turno de hoy",
        description = "Finaliza la jornada actual utilizando la fecha y hora del servidor. Impide que el turno vuelva a habilitarse durante ese día, sin modificar el horario semanal habitual."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Jornada finalizada correctamente"),
        @ApiResponse(responseCode = "400", description = "No hay una jornada en curso o ya fue finalizada"),
        @ApiResponse(responseCode = "404", description = "Observador no encontrado")
    })
    @PostMapping("/observadores/{observadorId}/finalizar-hoy")
    public ExcepcionTurno finalizarTurnoAhora(
            @Parameter(description = "ID del observador", required = true)
            @PathVariable Long observadorId
    ) {
        return service.finalizarTurnoAhora(observadorId);
    }

    @Operation(
        summary = "Consultar historial de movimientos de un turno",
        description = "Obtiene los cambios de acceso, extensiones, reducciones de horario y finalizaciones anticipadas de una asignación."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Historial de movimientos obtenido correctamente"),
        @ApiResponse(responseCode = "404", description = "Turno no encontrado")
    })
    @GetMapping("/{turnoId}/movimientos")
    public List<MovimientoTurno> listarMovimientos(
            @Parameter(description = "ID de la asignación habitual", required = true)
            @PathVariable Long turnoId
    ) {
        return service.listarMovimientos(turnoId);
    }
}
