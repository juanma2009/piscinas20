package com.bolsadeideas.springboot.app.models.dao;
import com.bolsadeideas.springboot.app.models.entity.Gestor;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface GestorRepository extends JpaRepository<Gestor, Long> { Optional<Gestor> findByEmpresaId(Long empresaId); }
