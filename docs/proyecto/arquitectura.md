# Arquitectura y tecnologías

## Backend
- Java 17, Spring Boot 2.5.6 (Maven, `pom.xml`), empaquetado JAR.
- Spring MVC, Spring Security (login, roles, 2FA TOTP con `googleauth` y SMS con Infobip, Google OAuth, Magic Links), Spring Data JPA/Hibernate, Spring Mail, Spring Session, Validation.
- Caché Caffeine; Redis opcional (cola desactivada por defecto, `APP_REDIS_QUEUE_ENABLED`).
- Lombok, MapStruct, Jackson.
- PDF: JasperReports (`pedido.jrxml`) y OpenPDF. Imágenes: Cloudinary + Thumbnailator. Google Drive y Google Calendar (desactivado por defecto).
- Programación de tareas: `SchedulingConfig`.

## Base de datos
- PostgreSQL (Heroku Postgres) en producción, `ddl-auto=update`.
- H2 en memoria (`MODE=PostgreSQL`) en tests.
- Scripts SQL versionados en `src/main/resources/db/migration/` (`V<número>__<descripcion>.sql`), aplicados **automáticamente** por Flyway en la fase release de Heroku (P-166, clase `migracion.MigracionesRelease`, tabla `flyway_schema_history`, línea base 998). La app web y los tests no ejecutan Flyway. Reglas para escribir un script: `bd.md` → «Cómo añadir un script». Scripts que solo se ejecutan a mano: `src/main/resources/db/manual/`.

## Frontend
- Thymeleaf + `thymeleaf-layout-dialect` + `thymeleaf-extras-springsecurity5`.
- Bootstrap 4.5.2, jQuery 3, jQuery UI, bootstrap-datepicker, Select2, DataTables (es-ES), Font Awesome 5, Chart.js.
- Navegación tipo SPA por AJAX en el contenedor principal.

## Multiempresa
- Cada empresa (tenant) ve solo sus datos. Filtros en `util/` (tenant, vigencia de suscripción, modo de acceso).
- Perfiles `company` (puerto 8080, cookie `COMPANYSESSION`) y `superadmin` (puerto 8081, cookie `SUPERADMINSESSION`).

## Seguridad: roles y permisos por sección (P-134)
- Roles en la tabla `roles` (Administrador, Tienda, Taller, Usuario (antiguo), personalizados; `ROLE_SUPER_ADMIN` solo para la plataforma). Permisos por sección en `permisos_rol` (global, no por empresa): Ver / Crear / Modificar por cada una de las 9 secciones de `SeccionApp`.
- Al iniciar sesión se calculan las autoridades: roles activos + `SECCION_<X>_<NIVEL>` (`PermisoRolService`). El Administrador recibe todas por código. Se recalculan en el siguiente login.
- Las reglas por URL viven en `util/ReglasAcceso` (lista ordenada); `SecurityConfig` las aplica y un test comprueba que ninguna ruta de controlador queda sin clasificar. Las decisiones que la URL no distingue (alta frente a edición de pedidos, baja de un Administrador) se comprueban en el controlador con `PermisosUsuario`.
- La empresa sigue saliendo siempre del usuario autenticado (`TenantFilter`); los permisos deciden qué secciones ve, no de qué empresa.

```mermaid
flowchart LR
  L[Login / 2FA] --> U[CustomUserDetailsService]
  U --> P[PermisoRolService]
  P -->|ROLE_ADMIN: todo por código| A[Autoridades de sesión]
  P -->|resto: roles activos| T[(permisos_rol)]
  T --> A
  A --> TF[TenantFilter: empresa del usuario]
  TF --> R[SecurityConfig + ReglasAcceso<br/>403 si falta la sección]
  R --> C[Controlador / PermisosUsuario]
```

## Perfiles de configuración
`prod` (Heroku, todo por variables de entorno) · `dev` · `company` · `superadmin` · `test`.

## Despliegue y calidad
- GitHub Actions `.github/workflows/ci.yml`: compila, tests (H2) y JAR en cada push/PR.
- SonarCloud en los pull requests.
- Heroku app `taller`: auto-deploy desde `master` esperando al CI. `Procfile` con dos procesos:
  - `release` (P-166): antes de activar cada versión aplica los scripts SQL pendientes con el mismo JAR (`PropertiesLauncher` con `-Dloader.main=...migracion.MigracionesRelease`). Si falla, Heroku no activa la versión y sigue la anterior. Log en Heroku → Activity → «Release log».
  - `web`: JAR `target/spring-boot-data-jpa-0.0.1-SNAPSHOT.jar`, puerto `$PORT`, opciones `$JAVA_OPTS`.

```mermaid
flowchart LR
  M[Fusión en master] --> CI[CI verde] --> B[Build Heroku<br/>mvn -DskipTests]
  B --> R[release: MigracionesRelease<br/>Flyway sobre DATABASE_URL]
  R -->|OK| W[Se activa la versión nueva<br/>web arranca, Hibernate ddl-auto=update]
  R -->|error| X[No se activa<br/>sigue la versión anterior]
```

- `render.yaml` y `Dockerfile` (Render) existen pero su uso está pendiente de decisión (T-005).

## Estructura de paquetes (`com.bolsadeideas.springboot.app`)
`controllers/` · `models/entity/` · `models/dao/` · `models/dto/` · `models/service/` · `util/` · `apigoogledrice/` · `apisms/` · configuración en la raíz.
