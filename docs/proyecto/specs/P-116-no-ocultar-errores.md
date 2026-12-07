# P-116 · Que los errores no se oculten (backlog T-008, issue #116)

## Objetivo
Cuando falle algo al ver fotos, guardar albaranes, generar el informe de albaranes o enviar facturas al gestor, el fallo debe quedar registrado en el log de la aplicación y el usuario debe ver un mensaje comprensible, en lugar de que el error se pierda o aparezca un mensaje vacío.

## Alcance

**Entra** (solo estos ficheros, más la plantilla de albarán indicada en el reparto de frontend):

| Fichero | Ruta |
|---|---|
| ClienteController | `src/main/java/com/bolsadeideas/springboot/app/controllers/ClienteController.java` |
| FacturaController | `src/main/java/com/bolsadeideas/springboot/app/controllers/FacturaController.java` |
| AlbaranController | `src/main/java/com/bolsadeideas/springboot/app/controllers/AlbaranController.java` |
| ClienteServiceImpl | `src/main/java/com/bolsadeideas/springboot/app/models/service/ClienteServiceImpl.java` |
| ServiceMetodo | `src/main/java/com/bolsadeideas/springboot/app/models/service/ServiceMetodo.java` |
| ProveedorServiceImpl | `src/main/java/com/bolsadeideas/springboot/app/models/service/ProveedorServiceImpl.java` |
| UploadFileServiceImpl | `src/main/java/com/bolsadeideas/springboot/app/models/service/UploadFileServiceImpl.java` |
| MvcConfig | `src/main/java/com/bolsadeideas/springboot/app/MvcConfig.java` |
| SpringBootDataJpaApplication | `src/main/java/com/bolsadeideas/springboot/app/SpringBootDataJpaApplication.java` |
| Plantilla del formulario de albarán (solo frontend) | `src/main/resources/templates/albaran/form.html` |

**No entra**
- Los `log.info(...)` que concatenan cadenas en estos ficheros, salvo que se toquen por otra razón. No se reescriben.
- La ruta fija `file:///C:/temp/fotos/` de `MvcConfig.addResourceHandlers` (ver Riesgos).
- La `RuntimeException` que lanza `UploadFileServiceImpl.load` cuando el fichero no existe (hoy acaba en un 500 genérico; se deja igual).
- Implementar de verdad `ClienteServiceImpl.count()` o quitar `countCliente` de `MaterialController` y `ProveedoresController` (fuera de los ficheros del encargo).
- Quitar métodos de `IClienteService` (fuera de los ficheros del encargo).
- Otros controladores con `printStackTrace` que no aparecen en el encargo.
- Base de datos: no hay cambios. Tenant: no se añade ninguna consulta, así que no cambia el aislamiento por empresa.

## Convención de log
En el proyecto se usa **SLF4J** (`org.slf4j.Logger` + `LoggerFactory.getLogger(getClass())` en 22 clases, entre ellas `FacturaController`, `ClienteServiceImpl`, `UploadFileServiceImpl` y `MvcConfig`; Lombok `@Slf4j` en 4). `AlbaranController` es la excepción porque usa Lombok `@Log4j2`.
- Usa siempre `log.error("mensaje con {}", parametro, e)`: la excepción va como **último argumento** para que se registre la traza. No uses `e.printStackTrace()` ni `System.out`.
- En el log solo van identificadores técnicos (nombre de fichero, ids, empresaId). No registres datos personales del cliente ni credenciales.

## Inventario por fichero y cambio a aplicar

### 1. ClienteController.java
Hoy no tiene logger. Añade `private final Logger log = LoggerFactory.getLogger(getClass());` (imports `org.slf4j.Logger` y `org.slf4j.LoggerFactory`), igual que en `FacturaController`.

| Línea | Qué hay | Qué hace hoy | Cambio |
|---|---|---|---|
| 57-59 (`verFoto`, `GET /uploads/{filename:.+}`) | `catch (MalformedURLException e)` + `// TODO Auto-generated catch block` + `e.printStackTrace()` | Imprime la traza por stderr, `recurso` queda en `null` y la línea 62 (`recurso.getFilename()`) lanza un `NullPointerException`, así que el usuario recibe un 500 sin ninguna explicación. | Quita el TODO y el `printStackTrace`. En el catch pon `log.error("No se pudo cargar el fichero subido '{}'", filename, e);` y `return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();`. El `return ResponseEntity.ok()...` pasa al final del `try`. El endpoint devuelve un binario (se usa en `<img>`), así que no aplican ni flash ni `mostrarMensaje`: el "mensaje" es el código HTTP. Se mantiene el 500 que ya se devolvía y desaparece el NPE. |

### 2. FacturaController.java
Ya tiene el logger SLF4J en la línea 69 (`log`).

| Línea | Qué hay | Qué hace hoy | Cambio |
|---|---|---|---|
| 114-116 (`verFoto`, `GET /facturas/uploads/{filename:.+}`) | `catch (MalformedURLException e)` + TODO + `e.printStackTrace()` | Igual que en ClienteController: NPE en la línea 119 y 500 sin explicación. | Mismo cambio que en ClienteController: `log.error(...)`, devolver 500 desde el catch y mover el `ok()` dentro del `try`. |
| 521-522 (`enviarSeleccionadas`, `POST /facturas/enviar-gestor`) | `catch (Exception e) { flash.addFlashAttribute("error", e.getMessage()); }` | El usuario ve el mensaje, pero **no queda nada en el log**. Si `getMessage()` es `null`, la alerta no aparece y el error se pierde. | Si es `IllegalStateException` (son los mensajes de negocio de `GestorService`, por ejemplo "Configure un gestor activo..."): `log.warn("Envío al gestor rechazado (empresa {}, facturas {}): {}", empresaId, facturaIds, e.getMessage());`. Cualquier otra `Exception`: `log.error("Error enviando facturas {} al gestor (empresa {})", facturaIds, empresaId, e);`. El flash `error` sigue siendo `e.getMessage()` cuando no está vacío; si lo está, usa el texto fijo `"No se pudieron enviar las facturas al gestor. Inténtalo de nuevo o contacta con soporte."`. La plantilla `factura/listarFactura.html` ya pinta `${error}`. |
| 547-548 (`reenviarGestor`, `POST /facturas/reenviar-gestor/{id}`) | Mismo patrón | Igual que el anterior. | Mismo cambio, con el `id` en el log. Texto fijo: `"No se pudo reenviar la factura al gestor. Inténtalo de nuevo o contacta con soporte."`. Las plantillas `factura/ver.html` y `factura/listarFacturaCon.html` ya pintan `${error}`. |

Para no duplicar el código, un método privado `mensajeError(Exception e, String porDefecto)` en el mismo controlador puede elegir el texto.

### 3. AlbaranController.java

| Línea | Qué hay | Qué hace hoy | Cambio |
|---|---|---|---|
| 18 y 54 | `import lombok.extern.log4j.Log4j2;` / `@Log4j2` | Funciona, pero es distinto del resto del proyecto. | Cámbialo por `lombok.extern.slf4j.Slf4j` / `@Slf4j`. Las llamadas `log.info(String)` existentes compilan igual. Además el test puede capturar el log con Logback sin depender del puente log4j-to-slf4j. |
| 11 y 69-75 | `@PostConstruct public void init() { // TODO document why this method is empty }` con el javadoc "Se precarga con valores iniciales" | No hace nada y nadie lo llama: el grep de `init()` no da otros usos sobre este controlador. | **Elimina** el método, su javadoc y el import `javax.annotation.PostConstruct` (no se usa en ningún otro sitio del fichero). Es seguro: un `@PostConstruct` vacío no tiene efecto. |
| 102-105 (`verFoto`, `GET /albaranes/uploads/...`) | `catch (MalformedURLException e)` con un comentario genérico + `e.printStackTrace()`. Ya devuelve 500. | Traza por stderr y 500. | Quita el comentario y el `printStackTrace`. Pon `log.error("No se pudo cargar el fichero subido '{}'", filename, e);`. El 500 se mantiene. |
| 229-232 (`guardar`, `POST /albaranes/form`) | `catch (IOException e)` + `// TODO Auto-generated catch block` + `e.printStackTrace()` | La copia de la foto falla y `uniqueFilename` queda en `null`. **Aun así** se añade el flash `info` "Has subido correctamente 'null'", el albarán se guarda sin foto y el usuario cree que la subida ha ido bien. | Quita el TODO y el `printStackTrace`. En el catch: `log.error("No se pudo guardar el adjunto '{}' del albarán {}", foto.getOriginalFilename(), albaran.getNumeroAlbaran(), e);` y `flash.addFlashAttribute(ERROR, "No se pudo guardar el archivo adjunto. El albarán se ha guardado sin foto; vuelve a intentarlo editándolo.");`. El flash `info` "Has subido correctamente..." solo se añade si `uniqueFilename != null`. **El albarán se sigue guardando**, como hoy (decisión por defecto, ver Riesgos). |
| 324 (`generateReport`) | `jasperPrint.getPages().forEach(System.out::println);` | Vuelca objetos de página a stdout. | Sustitúyelo por `log.debug("Informe de albaranes generado con {} páginas", jasperPrint.getPages().size());`. |
| 337-339 (`generateReport`, `POST /albaranes/report`) | `catch (Exception e) { e.printStackTrace(); return 500; }` | Traza por stderr y 500 sin cuerpo. | `log.error("Error generando el informe de albaranes (cliente '{}', tipo '{}')", cliente, tipo, e);`. Devuelve 500 con el cuerpo `"No se pudo generar el informe de albaranes."` y `Content-Type: text/plain;charset=UTF-8`. Hoy no hay ninguna plantilla ni JS que llame a este endpoint (grep sin resultados), así que no hace falta `mostrarMensaje`. |

### 4. ClienteServiceImpl.java
Ya tiene logger SLF4J en la línea 47.

| Línea | Método | ¿Se usa? | Cambio |
|---|---|---|---|
| 60 | `findAll()` | Sí, está implementado. | Quita el comentario TODO. |
| 85 | `findOne(Long)` | Sí, está implementado. | Quita el comentario TODO. |
| 132 | `findProductoById(Long)` | Sí, está implementado. | Quita el comentario TODO. |
| 216-219 | `public Object count()` devuelve `null`. No está en `IClienteService`. | **Sí**: `MaterialController:55`, `MaterialController:117` y `ProveedoresController:59` lo meten en el modelo como `countCliente`. Ninguna plantilla usa `countCliente` (grep sin resultados). | **No lances excepción**, porque rompería esas páginas. Quita el TODO, deja `return null;` y añade `@Deprecated` con el javadoc "Sin implementar: devuelve null. Solo lo usan MaterialController y ProveedoresController como `countCliente`, que no se muestra en ninguna plantilla. Pendiente de eliminar". Así no cambia el comportamiento. |
| 327-332 | `findByClienteAndProveedorAndLugarAndEnviadoSS(...)` devuelve `null`. Está declarado en `IClienteService:59`. | **No**: no hay ninguna llamada en `src/main` ni en `src/test`. | Quita el TODO y lanza `throw new UnsupportedOperationException("findByClienteAndProveedorAndLugarAndEnviadoSS no está implementado");` con `@Deprecated`. Así un uso futuro falla de forma visible en lugar de dar un NPE lejos del origen. No cambia nada hoy porque no tiene llamadas. Eliminarlo del todo obliga a tocar `IClienteService` (fuera de alcance); queda como seguimiento. |

### 5. ServiceMetodo.java
Líneas 22, 28 y 37: `// TODO Auto-generated method stub` en `findAll()`, `findAll(Pageable)` y `findOne(Long)`. Los tres están implementados y filtran por `TenantContext.requireTenant()`. **Solo hay que quitar los comentarios.** El import sin usar `org.hibernate.boot.Metadata` (línea 5) puede quitarse si quieres; es opcional e inocuo.

### 6. ProveedorServiceImpl.java
Línea 38: TODO en `findOne(Long)`, que está implementado. **Solo hay que quitar el comentario.**

### 7. UploadFileServiceImpl.java
Línea 78: TODO en `init()`, que está implementado (`Files.createDirectories`). **Solo hay que quitar el comentario.** No tiene ningún catch.

### 8. MvcConfig.java
Línea 23: TODO en `addResourceHandlers`, que está implementado. **Solo hay que quitar el comentario.** La llamada a `WebMvcConfigurer.super.addResourceHandlers(registry)` no hace nada, pero se deja para no tocar el comportamiento.

### 9. SpringBootDataJpaApplication.java
Línea 24: TODO en `run(String...)`, que está implementado (`uploadFileService.init()`). **Solo hay que quitar el comentario.** Si `init()` falla, la excepción se propaga y el arranque falla con traza, que es lo correcto. No se cambia.

## Criterios de aceptación
1. En los 9 ficheros Java del alcance no queda ningún `printStackTrace()`, ningún `catch` con el cuerpo vacío o solo con comentario, ni ningún comentario `TODO Auto-generated` o `TODO document why`. Se comprueba con `grep -nE "printStackTrace|TODO Auto-generated|TODO document" <ficheros>`, que no debe devolver nada.
2. `GET /uploads/{f}` (ClienteController) y `GET /facturas/uploads/{f}` (FacturaController): si `uploadFileService.load` lanza `MalformedURLException`, la respuesta es 500, no hay `NullPointerException` y se registra un evento `ERROR` con la excepción adjunta.
3. `GET /albaranes/uploads/{f}`: en el mismo caso responde 500 y registra un `ERROR` con la excepción.
4. `POST /albaranes/form` con una foto cuya copia lanza `IOException`: se registra un `ERROR` con la excepción, el flash `error` contiene "No se pudo guardar el archivo adjunto", **no** hay flash `info` "Has subido correctamente", `albaranService.save` se llama con `foto == null` y se redirige a `redirect:/albaranes/form/{clienteId}`.
5. `POST /albaranes/form` con una foto cuya copia va bien: el comportamiento es el de hoy (flash `info` "Has subido correctamente '<nombre>'", flash `success`, `foto` asignada).
6. `POST /albaranes/report` con un error en `generateJasperPrints`: responde 500 con el cuerpo "No se pudo generar el informe de albaranes." y registra un `ERROR` con la excepción.
7. `POST /facturas/enviar-gestor` y `POST /facturas/reenviar-gestor/{id}`: si `GestorService` lanza una excepción, se registra en el log (`WARN` para `IllegalStateException`, `ERROR` para el resto). El flash `error` nunca es nulo ni vacío: se usa el mensaje de la excepción y, si no lo hay, el texto fijo.
8. Con `IllegalStateException("Configure un gestor activo antes de enviar documentación.")`, el flash `error` es exactamente ese texto, como hoy.
9. `AlbaranController` ya no tiene el método `init()` ni el import de `PostConstruct`, y usa `@Slf4j`.
10. `ClienteServiceImpl.count()` sigue devolviendo `null`. `findByClienteAndProveedorAndLugarAndEnviadoSS` lanza `UnsupportedOperationException`.
11. La plantilla `albaran/form.html` muestra `error`, `success` e `info` cuando vienen en el modelo o en el flash.
12. `mvn clean compile -DskipTests` y `mvn test` en verde, igual que el CI (`.github/workflows/ci.yml`).

## Reparto

### dev-backend
Ficheros: los 9 de la tabla de Alcance. Aplica exactamente los cambios del Inventario:
- `ClienteController.java`: añadir el logger y arreglar `verFoto`.
- `FacturaController.java`: arreglar `verFoto` (114-116) y añadir log y mensaje por defecto en los catch de 521 y 547.
- `AlbaranController.java`: cambiar `@Log4j2` por `@Slf4j`, eliminar `init()` y su import, y arreglar `verFoto` (102-105), `guardar` (229-232) y `generateReport` (324, 337-339).
- `ClienteServiceImpl.java`: quitar los TODO de 60, 85 y 132; `count()` con `@Deprecated` y javadoc; `findBy...EnviadoSS` con `@Deprecated` y `UnsupportedOperationException`.
- `ServiceMetodo.java`, `ProveedorServiceImpl.java`, `UploadFileServiceImpl.java`, `MvcConfig.java`, `SpringBootDataJpaApplication.java`: solo quitar los comentarios TODO.
- Tests: ver la sección Pruebas.

### dev-frontend
Fichero: `src/main/resources/templates/albaran/form.html`.
- Hoy la plantilla **no pinta** `${error}`, `${success}` ni `${info}`. Por eso el mensaje de `guardar` (y el `error` "La Factura NO puede no tener líneas!" que ya pone `AlbaranController` en la línea 205) no se ve nunca.
- Dentro de la `card`, después del bloque `<div class="toolbar">` (líneas 51-58) y antes de `<ul class="nav nav-tabs">`, añade el mismo patrón que `factura/listarFacturaCon.html:24-25`:
  `<div th:if="${error}" class="alert alert-danger mx-3 mt-2" role="alert" th:text="${error}"></div>`, igual para `success` (`alert-success`, `role="status"`) y para `info` (`alert-info`, `role="status"`).
- No hace falta `mostrarMensaje`: ninguno de los endpoints del alcance responde por AJAX/JSON. Es una petición POST normal con redirección y flash. Si se prefiere modal, debe ser compatible con la navegación SPA (convención de `frontend.md`), pero no es necesario para este encargo.

### dev-bd
No aplica.

## Pruebas
Usa el patrón de `src/test/java/com/bolsadeideas/springboot/app/controllers/FacturaPdfAccessTest.java` y `SoporteControllerTest.java`: JUnit 5 + Mockito sin contexto Spring, inyección con `ReflectionTestUtils.setField`, `RedirectAttributesModelMap`, `ExtendedModelMap` y `TenantContext.clear()` en `@AfterEach`. No necesitan H2.

Para comprobar que el error **no se traga**, captura el log con Logback (viene con `spring-boot-starter-logging`):
```java
ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(AlbaranController.class);
ListAppender<ILoggingEvent> appender = new ListAppender<>(); appender.start(); logger.addAppender(appender);
// ... al final: logger.detachAppender(appender);
// assert: hay un evento Level.ERROR con getThrowableProxy() != null
```

Ficheros nuevos en `src/test/java/com/bolsadeideas/springboot/app/controllers/`:

1. **`AlbaranControllerErroresTest.java`** (obligatorio)
   - `fallaLaCopiaDeLaFotoRegistraErrorYAvisaAlUsuario` (criterio 4): mocks de `IClienteService` (`findProductoById` devuelve un `Producto`), `AlbaranServiceImpl` e `IUploadFileService` (`copy` lanza `IOException`). Albarán con un `Cliente` de id 5. `BindingResult` mock con `hasErrors()=false`. `itemId={1L}`, `cantidad={1}`. `MockMultipartFile` no vacío. `SimpleSessionStatus`. Comprueba la vista `redirect:/albaranes/form/5`, que el flash `error` contiene "No se pudo guardar el archivo adjunto", que no hay `info`, `verify(albaranService).save(argThat(a -> a.getFoto() == null))` y que hay un evento ERROR con la traza.
   - `copiaCorrectaMantieneElComportamiento` (criterio 5): `copy` devuelve `"x.jpg"`. Comprueba el flash `info` "Has subido correctamente 'x.jpg'" y `foto == "x.jpg"`.
   - `informeConErrorDevuelve500ConMensaje` (criterio 6): `generateJasperPrints` lanza `RuntimeException`. Comprueba el estado 500, el cuerpo y el evento ERROR.
   - `verFotoMalformadaDevuelve500YRegistra` (criterio 3).
2. **`ClienteControllerVerFotoTest.java`** (criterio 2): `load` lanza `MalformedURLException`. Comprueba el estado 500, que no hay excepción y que hay un evento ERROR. Caso feliz: un `Resource` mock con `getFilename()="a.jpg"` da 200 y la cabecera `Content-Disposition` es `attachment; filename="a.jpg"`, como hoy.
3. **Ampliar `FacturaNavigationTest.java`** o crear `FacturaGestorErroresTest.java` (criterios 7 y 8): con `TenantContext.setCurrentTenant(1L)`, si `gestorService.enviarFacturas` lanza `new RuntimeException()` (mensaje nulo), el flash `error` es el texto fijo y hay un evento ERROR. Si lanza `IllegalStateException("Configure un gestor activo antes de enviar documentación.")`, el flash es ese texto y hay un evento WARN. Igual para `reenviarGestor` con `volverAFactura=false`.
4. **Opcional**: `ClienteServiceImplStubsTest` (criterio 10): `assertThrows(UnsupportedOperationException.class, ...)` y `assertNull(count())`.

Comandos: `mvn test -Dtest='AlbaranControllerErroresTest,ClienteControllerVerFotoTest,Factura*Test'`, y después `mvn test` completo.

## Riesgos y dudas
- **Albarán con foto fallida: ¿guardar o no guardar?** (para Juanma, **no bloquea**). La spec mantiene el comportamiento actual: se guarda sin foto y ahora se avisa del error. La alternativa sería no guardar y volver al formulario con el error, pero eso cambia el comportamiento. Si Juanma prefiere esa opción, solo cambia el criterio 4.
- Ya existe un fallo relacionado en `guardar`: si el albarán ya tenía foto, se borra antes de copiar la nueva (`uploadFileService.delete`). Si la copia falla, se pierde la foto anterior. Queda fuera de alcance; conviene apuntarlo en el backlog.
- `MvcConfig` sirve `/upload/**` desde `file:///C:/temp/fotos/`, una ruta de Windows que no existe en Heroku/Linux. Queda fuera de alcance; conviene apuntarlo en el backlog.
- `ClienteServiceImpl.count()` devuelve `null` y se pasa a 2 controladores como `countCliente`, aunque nadie lo pinta. Hay que limpiarlo en una tarea aparte (toca `MaterialController` y `ProveedoresController`).
- El cambio de `@Log4j2` a `@Slf4j` en `AlbaranController` es solo de estilo y no cambia la salida. Si el equipo prefiere no tocarlo, el test con `ListAppender` sigue funcionando gracias a `log4j-to-slf4j`, pero conviene comprobarlo.
- La compilación en la sesión en la nube puede fallar por el acceso a repositorios (T-009). La verificación de "CI en verde" se hace en GitHub Actions.
