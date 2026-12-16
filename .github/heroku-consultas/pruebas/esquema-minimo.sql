-- Esquema mínimo para probar las consultas de Heroku en el CI (P-189). Datos ficticios.
-- Lo carga el job «Probar consultas de Heroku» de ci.yml con el usuario administrador del servicio.
create table flyway_schema_history (
  installed_rank integer primary key,
  version varchar(50),
  description varchar(200) not null,
  type varchar(20) not null,
  script varchar(1000) not null,
  checksum integer,
  installed_by varchar(100) not null,
  installed_on timestamp not null default now(),
  execution_time integer not null,
  success boolean not null
);
insert into flyway_schema_history values
  (1, '998', '<< Flyway Baseline >>', 'BASELINE', '<< Flyway Baseline >>', null, 'usuario_ficticio', now(), 0, true),
  (2, '999', 'update checklist to spanish', 'SQL', 'V999__update_checklist_to_spanish.sql', 1, 'usuario_ficticio', now(), 12, true),
  (3, '1020', 'invalidar codigos 2fa', 'SQL', 'V1020__invalidar_codigos_2fa.sql', 2, 'usuario_ficticio', now(), 5, false);

create table empresas (id bigint primary key, nombre varchar(100), email varchar(100), nif varchar(20));
insert into empresas values (1, 'Empresa Ficticia A', 'a@ejemplo.invalid', 'X0000000A'), (2, 'Empresa Ficticia B', 'b@ejemplo.invalid', 'X0000000B');

create table productos (id bigint primary key, empresa_id bigint, nombre varchar(100), precio double precision, descuento integer);
insert into productos values (1, 1, 'Anillo', 100, 0), (2, 1, 'Cadena', 50, null), (3, 2, 'Pendientes', 30, 10);

create table facturas (id bigint primary key, empresa_id bigint, nfactura varchar(20), total double precision,
  iva double precision, iva_total double precision, retencion_irpf double precision);
insert into facturas values
  (1, 1, 'F-1', 121, 21, 21, null),
  (2, 1, 'F-2', 56, 21, 11.76, null),
  (3, 2, 'F-3', null, 21, null, null);

create table facturas_items (id bigint primary key, factura_id bigint, producto_id bigint, cantidad integer,
  nombre_emitido varchar(100), precio_emitido double precision, descuento_emitido double precision);
insert into facturas_items values
  (1, 1, 1, 1, 'Anillo', 100, 0),
  (2, 2, 1, 1, null, null, null),
  (3, 3, 3, 2, 'Pendientes', 30, 10);

create table clientes (id bigint primary key, empresa_id bigint, nombre varchar(100), email varchar(100), telefono varchar(20));
insert into clientes values (1, 1, 'Cliente Ficticio', 'cliente@ejemplo.invalid', '600000000');
analyze;
