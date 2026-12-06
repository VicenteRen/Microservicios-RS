package cl.rinconsur.usuarios.repository;

import cl.rinconsur.usuarios.model.MovimientoTurno;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MovimientoTurnoRepository
        extends JpaRepository<MovimientoTurno, Long> {

    List<MovimientoTurno> findByTurnoIdOrderByFechaHoraDesc(Long turnoId);
}