package com.bolsadeideas.springboot.app.models.dao;
import com.bolsadeideas.springboot.app.models.entity.EnvioGestor;
import org.springframework.data.jpa.repository.JpaRepository;
public interface EnvioGestorRepository extends JpaRepository<EnvioGestor, Long> {
    boolean existsByEmpresaIdAndEjercicioAndTrimestre(Long empresaId, Integer ejercicio, Integer trimestre);
}
