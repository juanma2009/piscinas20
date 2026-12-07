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
- Scripts SQL de referencia en `src/main/resources/db/migration/` (sin Flyway; se aplican a mano).

## Frontend
- Thymeleaf + `thymeleaf-layout-dialect` + `thymeleaf-extras-springsecurity5`.
- Bootstrap 4.5.2, jQuery 3, jQuery UI, bootstrap-datepicker, Select2, DataTables (es-ES), Font Awesome 5, Chart.js.
- Navegación tipo SPA por AJAX en el contenedor principal.

## Multiempresa
- Cada empresa (tenant) ve solo sus datos. Filtros en `util/` (tenant, vigencia de suscripción, modo de acceso).
- Perfiles `company` (puerto 8080, cookie `COMPANYSESSION`) y `superadmin` (puerto 8081, cookie `SUPERADMINSESSION`).

## Perfiles de configuración
`prod` (Heroku, todo por variables de entorno) · `dev` · `company` · `superadmin` · `test`.

## Despliegue y calidad
- GitHub Actions `.github/workflows/ci.yml`: compila, tests (H2) y JAR en cada push/PR.
- SonarCloud en los pull requests.
- Heroku app `taller`: auto-deploy desde `master` esperando al CI. Arranque definido en `Procfile` (proceso `web`, JAR `target/spring-boot-data-jpa-0.0.1-SNAPSHOT.jar`, puerto `$PORT`, opciones `$JAVA_OPTS`).
- `render.yaml` y `Dockerfile` (Render) existen pero su uso está pendiente de decisión (T-005).

## Estructura de paquetes (`com.bolsadeideas.springboot.app`)
`controllers/` · `models/entity/` · `models/dao/` · `models/dto/` · `models/service/` · `util/` · `apigoogledrice/` · `apisms/` · configuración en la raíz.
