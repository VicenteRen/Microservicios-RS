
package cl.rinconsur.usuarios.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalTime;

@Data
@Entity
@Table(name = "turnos_observador")
public class TurnoObservador {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_turno")
    private Long id;

    @Column(name = "observador_id", nullable = false)
    private Long observadorId;

    @Column(name = "acceso_id", nullable = false)
    private Long accesoId;

    @Column(name = "dias_semana", nullable = false, length = 20)
    private String diasSemana;

    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @Column(name = "hora_fin", nullable = false)
    private LocalTime horaFin;

    @Column(name = "activo", nullable = false)
    private Boolean activo = true;
}
