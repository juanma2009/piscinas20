# Backend

_Generado del código el 2026-12-07. Lo mantiene `dev-backend`._

## Controladores (`controllers/`)

| Controlador | Ruta base |
|---|---|
| `ActivationTokenController` | /api/auth |
| `ActivationViewController` | — |
| `AdminDashboardController` | /admin/dashboard-gestion |
| `AlbaranController` | /albaranes |
| `BalanceController` | /balance |
| `ChecklistAdminController` | /api/checklist-admin |
| `ChecklistTranslationController` | — |
| `CitaController` | /citas |
| `ClienteController` | /form |
| `ComentarioController` | /api/comentarios |
| `ConfiguracionController` | /configuracion |
| `ConfiguracionRestController` | /api/configuracion |
| `EmpresaPerfilController` | /empresa/perfil |
| `ErrorController` | /error |
| `FacturaController` | /facturas |
| `GestorController` | /gestor |
| `GoogleDriveController` | /api/google/drive |
| `GoogleOAuthController` | /api/google/oauth |
| `InventarioController` | /inventario |
| `LoginController` | — |
| `MaterialController` | /materiales |
| `MetodoController` | /metodo |
| `NotificationController` | /notifications |
| `OrdenProduccionController` | /produccion |
| `PedidoController` | /pedidos |
| `PedidoFotoRestController` | /api/pedidos |
| `ProveedoresController` | /proveedor |
| `RestAlbaranController` | /api/albaran/ |
| `RestCitaController` | /api/citas |
| `RestClienteController` | /api/cliente |
| `RestFacturaController` | /api/factura/ |
| `RestPedidoController` | /api/pedido/ |
| `RestWorkshopController` | /api/workshop |
| `RoleController` | /admin/roles |
| `SessionApiController` | /api |
| `SistemaAdminController` | /superadmin/sistema |
| `SoporteController` | /soporte |
| `SuperAdminController` | /superadmin |
| `SuscripcionController` | — |
| `UserController` | — |
| `UserRegistrationRestController` | /api/users |
| `WorkshopController` | /workshop |

## Servicios (`models/service/`)

AlbaranServiceImpl AlbaranesService AltaEmpresaService ArchivoAdjuntoService ArchivoSubidaService CitaServiceImpl ClienteServiceImpl CloudinaryService ComentarioService CustomUserDetails CustomUserDetailsService DashboardServiceImpl EmailService FacturaFiscalService FacturaPdfService GestorService GestorTrimestralScheduler GoogleCalendarService GoogleDriveApiService GoogleOAuthService ICitaService IClienteService IDashboardService IMetodo IUploadFileService InventarioJoyeriaService NotificacionService NumeracionFacturaService NumeracionRegistroService PedidoService PedidoServiceImpl ProductoService ProductoServiceImpl ProveedorService ProveedorServiceImpl ServiceMetodo UploadFileServiceImpl UserService VigenciaEmpresaService CacheConfig EstadoRepository EstadoServiceImpl GrupoRepository GrupoServiceImpl MetalRepository MetalService ServicioRepository ServicioServiceImpl SubGrupoRepository SubgrupoService ArchivosQueueConsumer ArchivosRedisConsumer RedisConfig RedisQueueConsumer RedisQueueProducer RedisTestService ChecklistDataCleanup ChecklistSeeder ChecklistTranslationService WorkshopService WorkshopServiceImpl 

## Configuración

- ConfigHeroku.java
- GoogleOAuthConfig.java
- GoogleOAuthTokenClient.java
- MvcConfig.java
- SchedulingConfig.java
- SecurityConfig.java
- ServletInitializer.java
- SpringBootDataJpaApplication.java

## Tests

- FacturaNavigationTest.java
- FacturaPdfAccessTest.java
- FacturaVerTemplateTest.java
- SoporteControllerTest.java
- UserTenantAccessTest.java
- EmpresaVigenciaJpaTest.java
- ItemFacturaSnapshotTest.java
- AltaEmpresaServiceTest.java
- CustomUserDetailsServiceModeTest.java
- FacturaFiscalServiceTest.java
- FacturaPdfServiceTest.java
- GestorPdfExportTest.java
- NumeracionFacturaJpaTest.java
- NumeracionFacturaServiceTest.java
- NumeracionRegistroJpaTest.java
- TenantIsolationJpaTest.java
- VigenciaEmpresaServiceTest.java
- AccessModeFilterTest.java
- TenantFilterVigenciaTest.java

## Deuda conocida

- `catch` autogenerados y TODO del IDE (T-008). Empleado fijo "Anselmo" en `PedidoController` (T-007).
