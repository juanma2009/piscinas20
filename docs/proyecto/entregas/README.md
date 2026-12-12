# Entregas

Cada encargo terminado deja aquí su documento de entrega `P-<nº issue>.md`, hecho con [PLANTILLA.md](PLANTILLA.md): análisis, diagrama de flujo de datos (Mermaid), cambios, pruebas automáticas, **plan de pruebas para QA** y cómo ha quedado.

El desarrollador que cierra el encargo lo escribe; si intervienen varios (BD, backend, frontend), cada uno completa su parte en el mismo documento. El documento va en el PR del encargo y se enlaza en un comentario del issue para el jefe de proyecto. Después:
1. `qa-tester` ejecuta el plan de pruebas y añade su informe al final del documento.
2. Tras la fusión, `consultor-funcional` actualiza la guía de uso y la configuración recomendada en `docs/guias/`.
3. `customer-success` prepara las preguntas frecuentes y el guion de demostración para los clientes.
