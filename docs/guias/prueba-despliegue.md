# Prueba automática tras cada despliegue (encargo #180)

Cada vez que Heroku termina de desplegar `master` en la app `taller`, GitHub Actions comprueba que la aplicación responde bien. Lo hace sin iniciar sesión y sin tocar datos. Si algo falla, abre un issue urgente para el equipo.

> El workflow solo se activa cuando está en `master`. Este PR cambia `.github/workflows`, así que Juanma lo fusiona a mano.

## Qué comprueba
Workflow `.github/workflows/prueba-despliegue.yml`, con la lógica en `.github/scripts/prueba-despliegue.js`:
1. **Versión activa = desplegada**: consulta `/version` hasta que devuelva el commit desplegado (como mucho 10 minutos, cada 20 s). Si la app no sabe su commit (`desconocido`), espera 90 s a que arranque y sigue sin comprobarlo.
2. **`/login`** responde 200 y tiene el formulario de acceso (usuario y contraseña).
3. **Estáticos**: `/css/style.css`, `/style.css`, `/js/app.js`, `/js/jquery-3.3.1.min.js` y los CSS/JS/imágenes locales que enlaza `/login` responden 200 con su tipo.
4. **Ruta protegida** (`/listar`): sin sesión redirige a `/login` (no da 500).
5. **`/superadmin`** da 404 en la app de los talleres (modo company).
6. `/version` no devuelve nada más que el commit.

Si algo falla, abre un **issue** con las etiquetas `urgente` y `jefe-proyecto`: incluye el commit, la URL, la tabla de resultados y el enlace a la ejecución. Abre como mucho uno por commit. Lo deja también en el **resumen** de la ejecución y como avisos. La rutina horaria de urgentes del jefe de proyecto lo recoge.

## Por qué nunca sale en rojo
Su check queda en el commit de `master`. Desde #177 sabemos que **cualquier check en rojo en ese commit bloquea el despliegue de Heroku** («Wait for CI to pass»). Por eso esta prueba termina siempre en verde, y avisa con el issue urgente y el resumen. Además, se lanza con `deployment_status`, es decir, después de que Heroku haya desplegado.

## Cambios en la app que acompañan a la prueba
- **`/version`** (público): devuelve solo `{"commit": "<sha>"}`. El repositorio es público y el commit no expone datos. Lo lee de `HEROKU_SLUG_COMMIT` o de `SOURCE_VERSION`; si no hay, o no tiene forma de hash, devuelve `desconocido`. No se cachea.
- **`/error` accesible sin sesión**: antes, el 404 que da `/superadmin` en la app de talleres llevaba al visitante anónimo al login, porque la página de error exigía sesión. Ahora se ve el 404. Una ruta inexistente cualquiera sigue llevando al login, porque todo lo no listado exige sesión. La página de error usa los valores por defecto de Spring: sin mensaje ni traza. Las rutas protegidas siguen redirigiendo al login.

## Opcional: que la app sepa su commit
Para que se compruebe el punto 1, Heroku tiene que pasar el commit a la app. Juanma puede activarlo una vez (no es obligatorio; sin esto la prueba funciona igual, salvo esa comprobación):
```
heroku labs:enable runtime-dyno-metadata -a taller
```
Se aplica en el siguiente despliegue: `HEROKU_SLUG_COMMIT` pasa a existir y `/version` devuelve el commit.

## Lanzarlo a mano
GitHub → **Actions** → «Prueba tras el despliegue» → **Run workflow**. Opcionalmente se indica el commit que debería estar activo y *simulacro* (comprueba, pero no abre issues). El resultado está en el resumen de la ejecución.

## Qué hacer si abre un issue
1. Abrir el registro de Heroku (Activity y logs de la release) del commit indicado.
2. Si la app está rota, el jefe de proyecto prepara un arreglo o una reversión y Juanma lo aprueba con «aprobado, urgente». Ojo: un fallo de esta prueba **no** para la fusión automática (solo la para un despliegue de Heroku en fallo). Hasta que se arregle, conviene no aprobar otros PR, o aprobar solo el arreglo.
3. Cerrar el issue cuando el siguiente despliegue pase la prueba.
