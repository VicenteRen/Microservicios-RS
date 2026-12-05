package cl.rinconsur.observaciones.repository;

import cl.rinconsur.observaciones.model.RegistroObservacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface RegistroObservacionRepository extends JpaRepository<RegistroObservacion, Long> {

    List<RegistroObservacion> findByActivoTrueOrderByIdDesc();

    List<RegistroObservacion> findByUsuarioIdAndActivoTrueOrderByIdDesc(Long usuarioId);

    @Query("""
        SELECT r FROM RegistroObservacion r
        WHERE r.activo = true
          AND r.fechaObservacion BETWEEN :fechaDesde AND :fechaHasta
          AND (:filtrarUsuarios = false OR r.usuarioId IN :usuarioIds)
          AND (:filtrarAccesos = false OR LOWER(r.accesoDestino) IN :accesos)
        ORDER BY r.id DESC
    """)
    List<RegistroObservacion> filtrarObservaciones(
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta,
            @Param("filtrarUsuarios") boolean filtrarUsuarios,
            @Param("usuarioIds") List<Long> usuarioIds,
            @Param("filtrarAccesos") boolean filtrarAccesos,
            @Param("accesos") List<String> accesos
    );
}