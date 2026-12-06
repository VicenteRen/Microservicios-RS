
package cl.rinconsur.usuarios.repository;

import cl.rinconsur.usuarios.model.TurnoObservador;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TurnoObservadorRepository
        extends JpaRepository<TurnoObservador, Long> {

    List<TurnoObservador> findByObservadorIdOrderByIdDesc(
            Long observadorId
    );

    Optional<TurnoObservador> findFirstByObservadorIdAndActivoTrueOrderByIdDesc(
            Long observadorId
    );

    List<TurnoObservador> findByActivoTrue();
}
