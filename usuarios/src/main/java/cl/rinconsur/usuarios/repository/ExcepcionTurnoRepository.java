
package cl.rinconsur.usuarios.repository;

import cl.rinconsur.usuarios.model.ExcepcionTurno;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExcepcionTurnoRepository
        extends JpaRepository<ExcepcionTurno, Long> {

    Optional<ExcepcionTurno> findByTurnoIdAndFecha(
            Long turnoId,
            LocalDate fecha
    );

    List<ExcepcionTurno> findByTurnoIdOrderByFechaDesc(
            Long turnoId
    );
}
