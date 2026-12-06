
package cl.rinconsur.usuarios.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@Entity
@Table(name = "excepciones_turno")
public class ExcepcionTurno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_excepcion")
    private Long id;

    @Column(name = "turno_id", nullable = false)
    private Long turnoId;

    @Column(name = "fecha", nullable = false)
    private LocalDate fecha;

    @Column(name = "acceso_id_ajustado")
    private Long accesoIdAjustado;

    @Column(name = "hora_inicio_ajustada")
    private LocalTime horaInicioAjustada;

    @Column(name = "hora_fin_ajustada")
    private LocalTime horaFinAjustada;

    @Column(name = "finalizado_en")
    private LocalDateTime finalizadoEn;
}
