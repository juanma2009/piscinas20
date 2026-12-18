# Panel de superadministración en producción (Heroku)

El panel de superadministración (`/superadmin`: empresas, contratos, roles, auditoría…) no está en la app de los talleres. `taller` arranca en modo `company` y ahí `/superadmin` da 404; lo comprueba la [prueba tras el despliegue](prueba-despliegue.md). Un superadministrador tampoco puede iniciar sesión en `taller`: `CustomUserDetailsService` lo rechaza y la pantalla de login lo muestra como «usuario o contraseña incorrectos».

Para usar el panel en producción se despliega **el mismo código como una segunda app de Heroku en modo `superadmin`**, conectada a **la misma base de datos**. No hace falta cambiar código: el perfil `superadmin` y `AccessModeFilter` ya separan las dos instancias.

| | `taller` (talleres) | `taller-admin` (superadministración) |
|---|---|---|
| Modo (`app.access-mode`) | `company` | `superadmin` |
| Rutas | Todas menos `/superadmin/**` | Solo login, 2FA, `/superadmin/**` y estáticos |
| Cookie de sesión | `COMPANYSESSION` | `SUPERADMINSESSION` |
| Tareas programadas | Sí | No (`app.scheduling.enabled=false`) |
| Scripts de Flyway en la release | Sí | No (`MIGRACIONES_AUTO_DESACTIVADAS=true`) |
| Base de datos | Heroku Postgres de `taller` | La misma, adjuntada |

> `taller-admin` es un nombre de ejemplo. Estos pasos los hace Juanma, porque necesitan acceso a la cuenta de Heroku.

## Pasos

### 1. Crear la app
En la misma región que la base de datos (Europa):
```
heroku create taller-admin --region eu
```

### 2. Adjuntar la base de datos de `taller`
No se crea otra base. Primero se busca el nombre del add-on de Postgres de `taller` y después se adjunta como `DATABASE`:
```
heroku addons -a taller
heroku addons:attach <nombre-del-addon-postgres> --as DATABASE -a taller-admin
```
Así `taller-admin` recibe `DATABASE_URL`, y el buildpack de Java le crea `JDBC_DATABASE_URL`. Si Heroku cambia las credenciales, se actualizan solas.

Si `taller` tiene puestas a mano `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD`, esas variables mandan sobre `DATABASE_URL` (ver `application-prod.properties`). En ese caso hay que copiarlas también, con los mismos valores.

### 3. Variables de configuración
Las de `taller` se ven con `heroku config -a taller`. En `taller-admin` van estas:

| Variable | Valor | Para qué |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | El valor de `taller` con `,superadmin` al final (normalmente `prod,superadmin`) | Modo superadmin, su cookie y sin tareas programadas. `superadmin` va el último para que sus valores manden |
| `APP_ACCESS_MODE` | `superadmin` | Refuerzo del modo |
| `MIGRACIONES_AUTO_DESACTIVADAS` | `true` | Que solo `taller` aplique los scripts de Flyway |
| `APP_BASE_URL` | `https://taller-92fe56841c15.herokuapp.com` | Que el enlace del correo de activación lleve a la app de los talleres, no al panel |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USER`, `MAIL_PASS`, `MAIL_FROM`, `MAIL_FROM_NAME` | Los mismos que en `taller` | Enviar el correo de activación al dar de alta una empresa |
| `CLOUDINARY_*`, `GOOGLE_*`, `INFOBIP_*`, `JAVA_OPTS` (si existen) | Los mismos que en `taller` | Que arranque con la misma configuración que producción |

Ejemplo para las cuatro primeras:
```
heroku config:set SPRING_PROFILES_ACTIVE=prod,superadmin APP_ACCESS_MODE=superadmin MIGRACIONES_AUTO_DESACTIVADAS=true APP_BASE_URL=https://taller-92fe56841c15.herokuapp.com -a taller-admin
```

### 4. Despliegue
En Heroku, en la pestaña **Deploy** de `taller-admin`:
1. Conectar GitHub, repositorio `juanma2009/piscinas20`.
2. Activar **Automatic deploys** desde `master` con «Wait for CI to pass», igual que en `taller`. Así las dos apps llevan siempre el mismo código.
3. El primer despliegue se lanza a mano con **Deploy Branch**.

Necesita un dyno `web` (Eco o Basic). Con Eco, el panel se duerme tras 30 minutos sin uso y tarda unos segundos en despertar.

La línea `release:` del `Procfile` también se ejecuta en `taller-admin`, pero con `MIGRACIONES_AUTO_DESACTIVADAS=true` no hace nada. En el registro aparece «Migraciones: desactivadas…».

### 5. Comprobar
1. `https://<taller-admin>.herokuapp.com/superadmin` sin sesión redirige a `/login`.
2. Al iniciar sesión con el superadministrador se llega a `/superadmin/dashboard`.
3. Cualquier otra ruta (por ejemplo `/listar`) da 404.
4. En `taller`, `/superadmin` sigue dando 404.
5. Al dar de alta una empresa de prueba, llega el correo de activación y su enlace lleva a `https://taller-92fe56841c15.herokuapp.com/activar-cuenta?...`. Si el correo falla, la empresa no se guarda (se deshace todo) y el panel muestra el error.

## Seguridad del superadministrador
Con esto el panel queda en internet. Antes de abrirlo:
- **Cambiar la contraseña provisional** del superadministrador.
- **Activar el doble factor.** El código llega por correo. Hay que activarlo **solo después de comprobar en el paso 5 que el correo de `taller-admin` funciona**: si el envío falla, la sesión se cierra (`/login?2fa=error-envio`) y el superadministrador se queda fuera.

El panel no tiene pantalla para ninguna de las dos cosas: `/user/**`, donde están el cambio de contraseña y el 2FA, da 404 en modo superadmin. Se hacen en la base de datos.

1. Generar el hash BCrypt (coste 10, el de `BCryptPasswordEncoder`) con la librería del proyecto:
   ```
   jshell --class-path "%USERPROFILE%\.m2\repository\org\springframework\security\spring-security-crypto\5.5.3\spring-security-crypto-5.5.3.jar"
   jshell> org.springframework.security.crypto.bcrypt.BCrypt.hashpw("NUEVA_CLAVE", org.springframework.security.crypto.bcrypt.BCrypt.gensalt(10))
   ```
2. Aplicarlo con `heroku pg:psql -a taller` (necesita el cliente `psql` instalado). Cada `UPDATE` debe afectar a 1 fila:
   ```sql
   BEGIN;
   UPDATE users SET password = '<hash $2a$10$...>' WHERE username = 'juanma40';
   -- Solo con el correo ya comprobado:
   UPDATE users SET two_factor_enabled = true WHERE username = 'juanma40' AND email IS NOT NULL;
   COMMIT;
   ```

## Cosas a tener en cuenta
- **Scripts de Flyway nuevos.** Las dos apps despliegan el mismo commit, pero solo `taller` aplica los scripts en su release. Si un commit trae scripts nuevos, `taller-admin` podría arrancar antes de que estén aplicados. En esos despliegues, lo prudente es desplegar `taller-admin` después de `taller`.
- **Conexiones a la base.** Cada instancia usa como mucho 5 conexiones (`spring.datasource.hikari.maximum-pool-size=5`). Hay que comprobar que el plan de Heroku Postgres admite las dos, más las de la release.
- **Auditoría.** Los accesos al panel quedan en `auditoria_eventos` con `instancia = superadmin`.

## Alternativas
- **Desde un PC, sin coste.** Se arranca el JAR en modo superadmin contra la base de producción. Solo sirve en ese equipo. Para que los correos de activación lleven a producción, `APP_BASE_URL` tiene que apuntar a `taller`. Con las variables de producción en un `.env` local (está en `.gitignore`, nunca se sube):
  ```powershell
  mvn package -DskipTests
  Get-Content .env | % { if ($_ -match '^([A-Z_]+)=(.*)$') { Set-Item "env:$($Matches[1])" $Matches[2] } }
  $env:APP_BASE_URL = 'https://taller-92fe56841c15.herokuapp.com'
  .\scripts\start-local.ps1 -Mode superadmin   # http://localhost:8081
  ```
- **Una sola app en modo `combined`** (`APP_ACCESS_MODE=combined` en `taller`). No hace falta otro dyno, pero no se recomienda: el panel quedaría en la misma dirección pública que usan los talleres, con la misma cookie y las tareas programadas activas. El proyecto separa las dos instancias a propósito.
