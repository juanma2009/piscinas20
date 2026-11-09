package com.bolsadeideas.springboot.app.models.dao;
import com.bolsadeideas.springboot.app.models.entity.GastoTaller;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
public interface GastoTallerRepository extends JpaRepository<GastoTaller, Long> { List<GastoTaller> findByEmpresaIdAndFechaBetweenAndEnviadoGestorFalse(Long empresaId, LocalDate desde, LocalDate hasta); List<GastoTaller> findByEmpresaIdOrderByFechaDesc(Long empresaId); }
