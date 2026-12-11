# S-2FA — Reforzar la verificación en dos pasos

## Objetivo
Se refuerza la verificación en dos pasos del inicio de sesión: el código se liga al usuario que inicia sesión, deja de guardarse legible, caduca, tiene límite de intentos y solo se puede usar una vez.

## Alcance
Entra:
- Verificación del código siempre contra el usuario que acaba de iniciar sesión.
- El código no se guarda en claro; los códigos almacenados anteriormente se invalidan.
- Caducidad del código, límite de intentos y uso único.
- Opción de reenviar el código desde la pantalla de verificación.
- Mensajes claros en la pantalla de acceso cuando el código caduca o se agotan los intentos.
- Limpieza interna del registro del filtro de verificación.

No entra:
- Verificación por aplicación de autenticación (TOTP).
- Registro de auditoría de los eventos de verificación (lo cubre P-120 más adelante).
- Cambios en quién puede activar o desactivar la verificación en dos pasos.

## Criterios de aceptación (resumen)
1. Un usuario con verificación en dos pasos activa no accede a la aplicación hasta introducir el código recibido.
2. El código caduca a los pocos minutos y deja de valer tras usarse.
3. Tras varios intentos fallidos hay que volver a iniciar sesión.
4. Los usuarios sin verificación en dos pasos entran como hasta ahora.

## Reparto
- dev-bd: script `V1020` para invalidar los códigos almacenados y actualización de `bd.md`.
- dev-backend: paquete `apisms/d2fa/` y una clase de configuración nueva. No se modifica `SecurityConfig.java`.
- dev-frontend: `templates/verify_2fa.html` y mensajes en la pantalla de acceso.

## Pruebas
Tests JUnit (H2, perfil de test) del controlador, del filtro y del servicio de verificación.

Los detalles técnicos se coordinan con el jefe de proyecto.
