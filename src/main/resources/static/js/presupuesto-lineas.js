/**
 * Formulario de presupuesto (P-117, S4 y S5): líneas solo de productos del catálogo,
 * cálculo en vivo (orientativo; el servidor recalcula al guardar), IRPF solo para
 * clientes empresa y pedidos del cliente por AJAX.
 *
 * No reutiliza factura-items.js. Requiere static/js/presupuestos.js (Presupuestos.*).
 * Campos enviados: linea_producto[], linea_concepto[] (se ignora en el servidor),
 * linea_cantidad[], linea_precio[], linea_descuento[].
 */
(function (window, $) {
    'use strict';
    if (!$) return;

    var P = window.Presupuestos;
    if (!P || typeof P.registrar !== 'function') {
        if (window.console) window.console.error('presupuesto-lineas.js necesita presupuestos.js');
        return;
    }

    function initFormulario($root) {
        var $form = $root.find('#presupuestoForm').addBack('#presupuestoForm');
        if (!$form.length || $form.data('presupuestoInit')) return;
        $form.data('presupuestoInit', true);

        var urlProductos = $form.attr('data-url-productos') || '/presupuestos/cargar-productos/';
        var urlPedidos = $form.attr('data-url-pedidos') || '/presupuestos/pedidos-cliente/';
        var $tbody = $form.find('#lineasPresupuesto');
        var $sinLineas = $form.find('#sinLineasPresupuesto');
        var $cliente = $form.find('#presupuestoCliente');
        var $pedido = $form.find('#presupuestoPedido');
        var $iva = $form.find('#presupuestoIva');
        var $grupoIrpf = $form.find('#grupoIrpf');
        var $irpf = $form.find('#presupuestoIrpf');
        var $buscar = $form.find('#buscarProductoPresupuesto');
        var plantilla = $form.find('#plantillaLineaPresupuesto').get(0);
        var peticionPedidos = null;

        // -------------------------------------------------------------- cálculo

        function clienteEsEmpresa() {
            return String($cliente.find('option:selected').attr('data-empresa')) === 'true';
        }

        function importeLinea($fila) {
            var c = P.numero($fila.find('.js-linea-cantidad').val());
            var p = P.numero($fila.find('.js-linea-precio').val());
            var dTexto = $fila.find('.js-linea-descuento').val();
            var d = dTexto === '' || dTexto == null ? 0 : P.numero(dTexto);
            if (!isFinite(c) || !isFinite(p) || !isFinite(d)) return 0;
            return P.round2(c * p * (1 - d / 100));
        }

        function recalcular() {
            var base = 0;
            var filas = $tbody.find('tr.linea-presupuesto');
            filas.each(function () {
                var $fila = $(this);
                var importe = importeLinea($fila);
                $fila.find('.js-linea-importe').text(P.euros(importe));
                base += importe;
            });
            base = P.round2(base);
            $sinLineas.toggleClass('d-none', filas.length > 0);

            var iva = P.numero($iva.val());
            if (!isFinite(iva)) iva = 0;
            var empresa = clienteEsEmpresa();
            var irpfTexto = $irpf.val();
            var irpf = empresa && irpfTexto !== '' && irpfTexto != null ? P.numero(irpfTexto) : NaN;
            var hayRetencion = isFinite(irpf);

            var cuota = P.round2(base * iva / 100);
            var retencion = hayRetencion ? P.round2(base * irpf / 100) : 0;
            var total = P.round2(base + cuota - retencion);

            $form.find('#presupuestoBase').text(P.euros(base));
            $form.find('#presupuestoIvaTexto').text(isFinite(iva) ? String(iva).replace('.', ',') : '');
            $form.find('#presupuestoCuotaIva').text(P.euros(cuota));
            $form.find('#filaRetencionPresupuesto').toggleClass('d-none', !hayRetencion);
            $form.find('#presupuestoIrpfTexto').text(hayRetencion ? String(irpf).replace('.', ',') : '0');
            $form.find('#presupuestoCuotaRetencion').text(P.euros(retencion));
            $form.find('#presupuestoTotalEtiqueta').text(hayRetencion ? 'TOTAL A PAGAR' : 'TOTAL');
            $form.find('#presupuestoTotal').text(P.euros(total));
        }

        // -------------------------------------------------------------- líneas

        function nuevaFila() {
            if (plantilla && plantilla.content && plantilla.content.firstElementChild) {
                return $(plantilla.content.firstElementChild.cloneNode(true));
            }
            // Navegadores sin <template>: copiar el HTML.
            return $($.trim($(plantilla).html()));
        }

        function anadirProducto(producto) {
            if (!producto || producto.id == null) return;
            var $fila = nuevaFila();
            var precio = Number(producto.precio);
            var descuento = Number(producto.descuento);
            if (!isFinite(descuento) || descuento < 0 || descuento > 100) descuento = 0;
            $fila.find('.js-linea-producto').val(producto.id);
            $fila.find('.js-linea-concepto').val(producto.nombre || ('Producto nº ' + producto.id));
            $fila.find('.js-linea-cantidad').val('1');
            $fila.find('.js-linea-precio').val(isFinite(precio) ? P.round2(precio).toFixed(2) : '');
            $fila.find('.js-linea-descuento').val(String(descuento));
            $tbody.append($fila);
            recalcular();
            $fila.find('.js-linea-cantidad').trigger('focus').trigger('select');
        }

        $form.on('input change', '.js-linea-cantidad, .js-linea-precio, .js-linea-descuento', function () {
            $(this).removeClass('is-invalid');
            $(this).closest('tr').removeClass('table-danger');
            recalcular();
        });

        $form.on('click', '.js-quitar-linea', function (e) {
            e.preventDefault();
            $(this).closest('tr.linea-presupuesto').remove();
            recalcular();
        });

        $iva.on('change', recalcular);
        $irpf.on('input change', function () {
            $irpf.removeClass('is-invalid');
            recalcular();
        });

        // -------------------------------------------------------------- buscador de productos

        function terminoBusqueda(texto) {
            // La búsqueda va en la ruta: sin barras para no romper la URL.
            return $.trim(String(texto || '').replace(/[\/\\]/g, ' '));
        }

        // Desplegable propio (no jQuery UI: el layout vuelve a cargar jQuery después de jQuery UI
        // y $.fn.autocomplete no está disponible en las páginas de administración).
        var $resultados = $form.find('#resultadosProductoPresupuesto');
        var temporizador = null;
        var peticionProductos = null;
        var ultimoTermino = '';

        function cerrarResultados() {
            $resultados.addClass('d-none').empty();
            $buscar.attr('aria-expanded', 'false');
        }

        function pintarResultados(lista, termino) {
            $resultados.empty();
            if (!lista.length) {
                $resultados.append($('<div class="list-group-item text-muted small">')
                    .text('No hay productos del catálogo con «' + termino + '»'));
            }
            lista.forEach(function (p, i) {
                var precio = Number(p.precio);
                var $item = $('<button type="button" class="list-group-item list-group-item-action py-2 js-producto-resultado" role="option">')
                    .attr('id', 'productoPresupuestoOpcion' + i)
                    .data('producto', p);
                $item.append($('<div class="font-weight-bold">').text(p.nombre || ('Producto nº ' + p.id)));
                var detalle = [];
                if (p.codigo) detalle.push(p.codigo);
                if (isFinite(precio)) detalle.push(P.euros(precio) + ' € sin IVA');
                if (detalle.length) $item.append($('<small class="text-muted">').text(detalle.join(' · ')));
                $resultados.append($item);
            });
            $resultados.removeClass('d-none');
            $buscar.attr('aria-expanded', 'true');
        }

        function buscarProductos() {
            var termino = terminoBusqueda($buscar.val());
            if (termino.length < 2) { cerrarResultados(); return; }
            if (termino === ultimoTermino && !$resultados.hasClass('d-none')) return;
            ultimoTermino = termino;
            if (peticionProductos) peticionProductos.abort();
            peticionProductos = P.getJSON(urlProductos + encodeURIComponent(termino), 'No se pudieron buscar los productos.')
                .done(function (datos) {
                    if (terminoBusqueda($buscar.val()) !== termino) return; // respuesta antigua
                    pintarResultados(Array.isArray(datos) ? datos : [], termino);
                })
                .fail(function (xhr, estado) {
                    if (estado !== 'abort') cerrarResultados();
                })
                .always(function () { peticionProductos = null; });
        }

        function elegir($item) {
            var producto = $item.data('producto');
            if (!producto) return;
            anadirProducto(producto);
            $buscar.val('');
            ultimoTermino = '';
            cerrarResultados();
        }

        function mover(delta) {
            var $items = $resultados.find('.js-producto-resultado');
            if (!$items.length) return;
            var actual = $items.index($items.filter('.active'));
            var siguiente = actual + delta;
            if (siguiente < 0) siguiente = $items.length - 1;
            if (siguiente >= $items.length) siguiente = 0;
            $items.removeClass('active').attr('aria-selected', 'false');
            var $sel = $items.eq(siguiente).addClass('active').attr('aria-selected', 'true');
            $buscar.attr('aria-activedescendant', $sel.attr('id'));
            var el = $sel.get(0);
            if (el && el.scrollIntoView) el.scrollIntoView({ block: 'nearest' });
        }

        $buscar.on('input', function () {
            clearTimeout(temporizador);
            temporizador = setTimeout(buscarProductos, 250);
        });

        $buscar.on('keydown', function (e) {
            var tecla = e.key;
            if (tecla === 'Enter' || e.keyCode === 13) {
                e.preventDefault(); // nunca enviar el formulario desde el buscador
                var $activo = $resultados.find('.js-producto-resultado.active');
                var $todos = $resultados.find('.js-producto-resultado');
                if ($activo.length) elegir($activo);
                else if ($todos.length === 1) elegir($todos.first());
                else { clearTimeout(temporizador); buscarProductos(); }
            } else if (tecla === 'ArrowDown') {
                e.preventDefault(); mover(1);
            } else if (tecla === 'ArrowUp') {
                e.preventDefault(); mover(-1);
            } else if (tecla === 'Escape') {
                cerrarResultados();
            }
        });

        $resultados.on('mousedown', '.js-producto-resultado', function (e) {
            e.preventDefault(); // que el input no pierda el foco antes del click
        });
        $resultados.on('click', '.js-producto-resultado', function (e) {
            e.preventDefault();
            elegir($(this));
        });
        $buscar.on('blur', function () {
            setTimeout(cerrarResultados, 150);
        });

        // -------------------------------------------------------------- cliente, IRPF y pedidos

        function actualizarIrpf() {
            var empresa = clienteEsEmpresa();
            $grupoIrpf.toggleClass('d-none', !empresa);
            $irpf.prop('disabled', !empresa);
            if (!empresa) $irpf.val('').removeClass('is-invalid');
        }

        function opcionPedido(p) {
            var texto = 'Nº ' + (p.numero != null ? p.numero : p.npedido);
            if (p.fecha) texto += ' · ' + p.fecha;
            if (p.pieza) texto += ' · ' + p.pieza;
            if (p.estado) texto += ' · ' + p.estado;
            return $('<option>').val(p.npedido).text(texto);
        }

        function cargarPedidos(clienteId) {
            if (peticionPedidos) peticionPedidos.abort();
            $pedido.removeClass('is-invalid').empty();
            if (!clienteId) {
                $pedido.append($('<option value="">').text('Elige antes el cliente')).prop('disabled', true);
                return;
            }
            $pedido.append($('<option value="">').text('Cargando pedidos…')).prop('disabled', true);
            peticionPedidos = P.getJSON(urlPedidos + encodeURIComponent(clienteId), 'No se pudieron cargar los pedidos del cliente.')
                .done(function (datos) {
                    var lista = Array.isArray(datos) ? datos : [];
                    $pedido.empty().append($('<option value="">').text(lista.length ? 'Sin pedido' : 'Este cliente no tiene pedidos'));
                    lista.forEach(function (p) { $pedido.append(opcionPedido(p)); });
                    $pedido.prop('disabled', false);
                })
                .fail(function (xhr, estado) {
                    if (estado === 'abort') return;
                    $pedido.empty().append($('<option value="">').text('Sin pedido')).prop('disabled', false);
                })
                .always(function () { peticionPedidos = null; });
        }

        if ($.fn.select2) {
            $cliente.select2({
                width: '100%',
                placeholder: $cliente.attr('data-placeholder') || 'Busca un cliente',
                language: { noResults: function () { return 'Sin resultados'; } }
            });
        }

        $cliente.on('change', function () {
            $cliente.removeClass('is-invalid');
            actualizarIrpf();
            cargarPedidos($cliente.val());
            recalcular();
        });

        // -------------------------------------------------------------- validación previa al envío

        $form.on('submit', function (e) {
            var errores = [];
            $form.find('.is-invalid').removeClass('is-invalid');
            $tbody.find('tr').removeClass('table-danger');

            if (!$cliente.val()) {
                errores.push('Selecciona un cliente.');
                $cliente.addClass('is-invalid');
            }
            var $emision = $form.find('#presupuestoFechaEmision');
            var $validez = $form.find('#presupuestoFechaValidez');
            if (!$emision.val()) { errores.push('Indica la fecha de emisión.'); $emision.addClass('is-invalid'); }
            if (!$validez.val()) { errores.push('Indica la fecha de validez.'); $validez.addClass('is-invalid'); }
            if ($emision.val() && $validez.val() && $validez.val() < $emision.val()) {
                errores.push('La fecha de validez no puede ser anterior a la fecha de emisión.');
                $validez.addClass('is-invalid');
            }
            if (!$irpf.prop('disabled') && $irpf.val() !== '') {
                var irpf = P.numero($irpf.val());
                if (!isFinite(irpf) || irpf < 0 || irpf > 100) {
                    errores.push('La retención IRPF debe estar entre 0 y 100 %.');
                    $irpf.addClass('is-invalid');
                }
            }

            var filas = $tbody.find('tr.linea-presupuesto');
            if (!filas.length) errores.push('Añade al menos una línea con un producto del catálogo.');
            filas.each(function (i) {
                var $f = $(this);
                var n = i + 1;
                var error = false;
                if (!$f.find('.js-linea-producto').val()) { errores.push('Línea ' + n + ': elige un producto del catálogo.'); error = true; }
                var c = P.numero($f.find('.js-linea-cantidad').val());
                if (!isFinite(c) || c <= 0) {
                    errores.push('Línea ' + n + ': la cantidad debe ser mayor que 0.');
                    $f.find('.js-linea-cantidad').addClass('is-invalid'); error = true;
                }
                var p = P.numero($f.find('.js-linea-precio').val());
                if (!isFinite(p) || p < 0) {
                    errores.push('Línea ' + n + ': el precio sin IVA debe ser 0 o mayor.');
                    $f.find('.js-linea-precio').addClass('is-invalid'); error = true;
                }
                var dTexto = $f.find('.js-linea-descuento').val();
                var d = dTexto === '' ? 0 : P.numero(dTexto);
                if (!isFinite(d) || d < 0 || d > 100) {
                    errores.push('Línea ' + n + ': el descuento debe estar entre 0 y 100 %.');
                    $f.find('.js-linea-descuento').addClass('is-invalid'); error = true;
                }
                if (error) $f.addClass('table-danger');
            });

            if (errores.length) {
                e.preventDefault();
                P.mensaje('Revisa el presupuesto',
                    '<ul class="text-left mb-0">' + errores.map(function (m) { return '<li>' + P.escapar(m) + '</li>'; }).join('') + '</ul>',
                    'warning');
                return;
            }
            $form.find('#guardarPresupuesto').prop('disabled', true);
        });

        actualizarIrpf();
        recalcular();
    }

    P.initFormulario = initFormulario;
    P.registrar(initFormulario);
    $(function () { P.init(document); });
})(window, window.jQuery);
