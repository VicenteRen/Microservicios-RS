package cl.rinconsur.observaciones.repository;

import cl.rinconsur.observaciones.model.RegistroObservacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RegistroObservacionRepository extends JpaRepository<RegistroObservacion, Long> {

    // Equivalente a listarTodosLosRegistros() (Solo devuelve registros con activo = true)
    List<RegistroObservacion> findByActivoTrueOrderByIdDesc();

    // Equivalente a listarRegistrosPorUsuario(idUsuario) (Solo devuelve activos de ese observador)
    List<RegistroObservacion> findByUsuarioIdAndActivoTrueOrderByIdDesc(Long usuarioId);

    // Filtrar observaciones activas por usuario, fecha, acceso y/o nombre de observador
    @Query("""
        SELECT r FROM RegistroObservacion r
        WHERE r.activo = true
          AND (:usuarioId IS NULL OR r.usuarioId = :usuarioId)
          AND (:fechaPrefijo IS NULL OR r.fechaHora LIKE :fechaPrefijo)
          AND (:accesoPatron IS NULL OR LOWER(r.accesoDestino) LIKE :accesoPatron)
          AND (:nombrePatron IS NULL OR LOWER(r.nombreObservador) LIKE :nombrePatron)
        ORDER BY r.id DESC
    """)
    List<RegistroObservacion> filtrarObservaciones(
            @Param("usuarioId") Long usuarioId,
            @Param("fechaPrefijo") String fechaPrefijo,
            @Param("accesoPatron") String accesoPatron,
            @Param("nombrePatron") String nombrePatron
    );
}