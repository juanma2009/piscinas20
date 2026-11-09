/**
 * Gestión de Materiales e Items en el Formulario de Factura
 * Taller de Joyería
 */
$(document).ready(function () {
    let materialesCargados = [];
    let catalogoCargado = false;
    let cargaEnCurso = false;

    function normalizarTexto(valor) {
        return String(valor == null ? '' : valor)
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .replace(/\s+/g, ' ')
            .trim()
            .toLowerCase();
    }

    function escaparHtml(valor) {
        return $('<div>').text(valor == null ? '' : String(valor)).html();
    }

    function mostrarEstadoModal(icono, mensaje, clase) {
        const fila = $('<tr class="material-state-row">');
        const celda = $('<td colspan="5" class="text-center py-4">').addClass(clase || 'text-muted');
        celda.append($('<i>').addClass('fas ' + icono + ' mr-2'));
        celda.append(document.createTextNode(mensaje));
        fila.append(celda);
        $('#productosBody').empty().append(fila);
    }

    // Cargar materiales vía AJAX al abrir el modal
    function cargarMaterialesModal() {
        if (catalogoCargado) {
            poblarModal(materialesCargados, $('#filtroMaterialModal').val());
            return;
        }
        if (cargaEnCurso) return;
        cargaEnCurso = true;
        $('#contadorMaterialesModal').text('Cargando catálogo...');
        mostrarEstadoModal('fa-spinner fa-spin', 'Cargando catálogo de materiales...');

        $.ajax({
            url: '/facturas/cargar-productos',
            method: 'GET',
            dataType: 'json',
            success: function (materiales) {
                materialesCargados = Array.isArray(materiales) ? materiales : [];
                catalogoCargado = true;
                poblarModal(materialesCargados, $('#filtroMaterialModal').val());
            },
            error: function () {
                $('#contadorMaterialesModal').text('Error al cargar');
                mostrarEstadoModal('fa-exclamation-triangle', 'Error al cargar los materiales. Cierra y vuelve a abrir para reintentar.', 'text-danger');
            },
            complete: function () {
                cargaEnCurso = false;
            }
        });
    }

    // Poblar la tabla del modal con filtrado en tiempo real
    function poblarModal(materiales, filtro) {
        const tbody = $('#productosBody');
        tbody.empty();

        const termino = normalizarTexto(filtro);
        const filtrados = materiales.filter(function (m) {
            if (!termino) return true;
            return normalizarTexto(m.nombre).includes(termino) || normalizarTexto(m.codigo).includes(termino);
        });

        $('#contadorMaterialesModal').text(filtrados.length + ' de ' + materiales.length + ' materiales');

        if (materiales.length === 0) {
            mostrarEstadoModal('fa-box-open', 'El catálogo de materiales está vacío.');
            return;
        }
        if (filtrados.length === 0) {
            mostrarEstadoModal('fa-search', 'No hay materiales que coincidan con «' + String(filtro).trim() + '».');
            return;
        }

        filtrados.forEach(function (material) {
            const precio = parseFloat(material.precio) || 0;
            const stock = material.cantidad != null ? parseFloat(material.cantidad) || 0 : 0;
            const nombre = String(material.nombre == null ? '' : material.nombre);
            const codigo = String(material.codigo == null ? '' : material.codigo);
            const fila = $('<tr>');
            const nombreCelda = $('<td class="align-middle material-cell-name">');
            const nombreTexto = $('<div class="font-weight-bold text-dark">').text(nombre);
            if (termino && normalizarTexto(nombre).includes(termino)) nombreTexto.addClass('material-match');
            nombreCelda.append(nombreTexto);
            if (codigo) {
                const codigoTexto = $('<small class="text-muted d-block">');
                codigoTexto.append($('<i class="fas fa-barcode mr-1">'));
                codigoTexto.append(document.createTextNode(codigo));
                if (termino && normalizarTexto(codigo).includes(termino)) codigoTexto.addClass('material-match');
                nombreCelda.append(codigoTexto);
            }
            const stockBadge = $('<span class="badge px-2 py-1">')
                .addClass(stock > 0 ? 'badge-success' : 'badge-secondary')
                .text(stock.toFixed(2) + ' disp.');
            const boton = $('<button type="button" class="btn btn-primary btn-sm px-3 shadow-sm anadir-material">')
                .data({ id: material.id, nombre: nombre, precio: precio, descuento: material.descuento || 0, stock: stock })
                .append($('<i class="fas fa-plus mr-1">'), document.createTextNode(' Añadir'));
            fila.append(
                $('<td class="align-middle text-center font-weight-bold text-muted material-cell-id">').text(material.id),
                nombreCelda,
                $('<td class="align-middle text-right font-weight-bold material-cell-price">').text(precio.toFixed(2) + ' €'),
                $('<td class="align-middle text-center material-cell-stock">').append(stockBadge),
                $('<td class="align-middle text-center material-cell-action">').append(boton)
            );
            tbody.append(fila);
        });
    }

    // Modal abierto: cargar datos y enfocar buscador
    $('#productoModal').on('shown.bs.modal', function () {
        cargarMaterialesModal();
        $('#filtroMaterialModal').focus().select();
    });

    // Filtro instantáneo
    $('#filtroMaterialModal').on('input', function () {
        if (catalogoCargado) poblarModal(materialesCargados, $(this).val());
    });

    // Limpiar filtro al hacer clic en el botón de borrar
    $('#limpiarFiltroModal').on('click', function () {
        $('#filtroMaterialModal').val('');
        if (catalogoCargado) poblarModal(materialesCargados, '');
        $('#filtroMaterialModal').focus();
    });

    // Añadir material a la factura
    $(document).on('click', '.anadir-material', function () {
        let id = $(this).data('id');
        let nombre = $(this).data('nombre');
        let idSeguro = escaparHtml(id);
        let nombreSeguro = escaparHtml(nombre);
        let precio = parseFloat($(this).data('precio')) || 0;
        let descuento = parseFloat($(this).data('descuento')) || 0;

        let itemExistente = null;
        $('#cargarItemProductos tbody tr').each(function () {
            let itemId = $(this).find('input[name="item_id[]"]').val();
            if (itemId && parseInt(itemId) === parseInt(id)) {
                itemExistente = $(this);
                return false;
            }
        });

        if (itemExistente) {
            let cantInput = itemExistente.find('.cantidad');
            let nuevaCant = (parseInt(cantInput.val()) || 1) + 1;
            cantInput.val(nuevaCant).trigger('input');
            mostrarNotificacion('Cantidad incrementada para ' + nombre, 'info');
        } else {
            $('#sinLineasMsg').hide();

            let totalInicial = precio * (1 - (descuento / 100));

            let fila = `
                <tr id="row_${idSeguro}">
                    <td class="align-middle">
                        <input type="hidden" name="item_id[]" value="${idSeguro}">
                        <div class="font-weight-bold text-dark">${nombreSeguro}</div>
                        <small class="text-muted"><i class="fas fa-gem mr-1"></i>Material ID: #${idSeguro}</small>
                    </td>
                    <td class="align-middle text-right">
                        <span class="precio-unitario font-weight-bold">${precio.toFixed(2)}</span> €
                    </td>
                    <td class="align-middle text-center" style="max-width: 110px;">
                        <input type="number" name="cantidad[]" value="1" min="1" step="1"
                               class="form-control form-control-sm text-center font-weight-bold cantidad" required>
                    </td>
                    <td class="align-middle text-center" style="max-width: 120px;">
                        <div class="input-group input-group-sm">
                            <input type="number" name="descuento[]" value="${descuento}" min="0" max="100" step="1"
                                   class="form-control text-center descuento">
                            <div class="input-group-append">
                                <span class="input-group-text">%</span>
                            </div>
                        </div>
                    </td>
                    <td class="align-middle text-right font-weight-bold text-primary" style="font-size: 1.05rem;">
                        <span class="total-item">${totalInicial.toFixed(2)}</span> €
                    </td>
                    <td class="align-middle text-center">
                        <button type="button" class="btn btn-outline-danger btn-sm eliminar-item" title="Eliminar material">
                            <i class="fas fa-trash-alt"></i>
                        </button>
                    </td>
                </tr>
            `;
            $('#cargarItemProductos tbody').append(fila);
            mostrarNotificacion('Material añadido: ' + nombre, 'success');
        }

        actualizarTotal();
        $('#productoModal').modal('hide');
    });

    // Eliminar material de la factura
    $(document).on('click', '.eliminar-item', function () {
        $(this).closest('tr').fadeOut(200, function () {
            $(this).remove();
            actualizarTotal();
            verificarTablaVacia();
        });
    });

    // Recalcular fila al editar cantidad o descuento
    $(document).on('input change', '.cantidad, .descuento', function () {
        let fila = $(this).closest('tr');
        let precio = parseFloat(fila.find('.precio-unitario').text()) || 0;
        let cantidad = parseInt(fila.find('.cantidad').val()) || 1;
        let descuento = parseFloat(fila.find('.descuento').val()) || 0;

        if (cantidad < 1) {
            cantidad = 1;
            fila.find('.cantidad').val(1);
        }
        if (descuento < 0) {
            descuento = 0;
            fila.find('.descuento').val(0);
        }
        if (descuento > 100) {
            descuento = 100;
            fila.find('.descuento').val(100);
        }

        let totalLinea = (precio * cantidad) * (1 - (descuento / 100));
        fila.find('.total-item').text(totalLinea.toFixed(2));

        actualizarTotal();
    });

    // Actualizar totales generales
    function actualizarTotal() {
        let baseImponible = 0;
        let lineas = 0;

        $('#cargarItemProductos tbody tr:not(#sinLineasMsg)').each(function () {
            let totalLinea = parseFloat($(this).find('.total-item').text()) || 0;
            baseImponible += totalLinea;
            lineas++;
        });

        let ivaPorcentaje = parseFloat($('#tipoIva').val());
        let irpfPorcentaje = parseFloat($('#retencionIrpf').val()) || 0;
        let ivaCalculado = Number.isFinite(ivaPorcentaje) ? Math.round(baseImponible * ivaPorcentaje) / 100 : 0;
        let irpfCalculado = Math.round(baseImponible * irpfPorcentaje) / 100;
        let granTotal = baseImponible + ivaCalculado - irpfCalculado;

        $('#subtotal_calc').text(baseImponible.toFixed(2));
        $('#iva_calc').text(ivaCalculado.toFixed(2));
        $('#irpf_calc').text(irpfCalculado.toFixed(2));
        $('#gran_total').text(granTotal.toFixed(2));

        // Sincronizar inputs ocultos que se envían en el formulario
        $('#total_iva').val(granTotal.toFixed(2));
        $('#ivaprecio').val(ivaCalculado.toFixed(2));
        $('#contador_lineas').text(lineas + ' ' + (lineas === 1 ? 'material' : 'materiales'));
    }

    $('#tipoIva, #retencionIrpf').on('change input', actualizarTotal);

    function verificarTablaVacia() {
        let lineas = $('#cargarItemProductos tbody tr:not(#sinLineasMsg)').length;
        if (lineas === 0) {
            $('#sinLineasMsg').show();
        }
    }

    // Resetear formulario
    $('button[type="reset"]').on('click', function () {
        $('#cargarItemProductos tbody tr:not(#sinLineasMsg)').remove();
        $('#sinLineasMsg').show();
        actualizarTotal();
    });

    // Validación antes de guardar
    $('#formFactura').on('submit', function (e) {
        let camposFaltantes = [];
        let primerCampo = null;
        const particular = $('#tipoFactura').length > 0;
        const identificarDestinatario = !particular || $('#tipoFactura').val() === 'COMPLETA' || $('#identificacionDestinatarioSolicitada').is(':checked');
        let obligatorios = [
            ['#descripcion', 'descripción del trabajo'],
            ['#formapago', 'forma de pago'],
            ['#dfechaFactura', 'fecha de emisión'],
            ['#tipoIva', 'tipo de IVA']
        ];
        if (identificarDestinatario) obligatorios.push(['#nifCliente', 'NIF/DNI del cliente'], ['#domicilioCliente', 'domicilio fiscal del cliente']);
        if (particular) obligatorios.push(['#tipoFactura', 'tipo de factura'], ['#regimenEmisor', 'régimen fiscal'], ['#territorioOperacion', 'territorio'], ['#fechaOperacion', 'fecha de operación']);
        obligatorios.forEach(function (campo) {
            let input = $(campo[0]);
            let invalido = !String(input.val() || '').trim();
            input.toggleClass('is-invalid', invalido);
            if (invalido) {
                camposFaltantes.push(campo[1]);
                if (!primerCampo) primerCampo = input;
            }
        });
        let itemsCount = $('#cargarItemProductos tbody tr:not(#sinLineasMsg)').length;
        if (itemsCount === 0) {
            camposFaltantes.push('al menos un material');
        }
        $('#cargarItemProductos .cantidad').each(function () {
            let invalido = !this.checkValidity();
            $(this).toggleClass('is-invalid', invalido);
            if (invalido && !primerCampo) primerCampo = $(this);
            if (invalido && !camposFaltantes.includes('cantidades válidas')) camposFaltantes.push('cantidades válidas');
        });
        if (camposFaltantes.length) {
            e.preventDefault();
            mostrarNotificacion('Completa los campos obligatorios: ' + camposFaltantes.join(', ') + '.', 'error');
            if (primerCampo) primerCampo.trigger('focus');
            return false;
        }
    });

    function revisarPlazoExpedicion() {
        const operacion = $('#fechaOperacion').val();
        const emision = $('#dfechaFactura').val();
        $('#avisoPlazoExpedicion').toggleClass('d-none', !($('#tipoFactura').length && operacion && emision && emision > operacion));
    }
    $('#fechaOperacion, #dfechaFactura').on('change', revisarPlazoExpedicion);
    revisarPlazoExpedicion();

    function mostrarNotificacion(texto, tipo) {
        let alertClass = tipo === 'error' ? 'alert-danger' : (tipo === 'success' ? 'alert-success' : 'alert-info');
        let icon = tipo === 'error' ? 'fa-exclamation-circle' : (tipo === 'success' ? 'fa-check-circle' : 'fa-info-circle');
        let msgDiv = $('#message');

        msgDiv.removeClass('alert-success alert-info alert-danger')
              .addClass(alertClass)
              .empty()
              .append($('<i>').addClass('fas ' + icon + ' mr-2'), document.createTextNode(texto))
              .stop(true, true).fadeIn(200);

        if (tipo !== 'error') {
            setTimeout(function () {
                msgDiv.fadeOut(400);
            }, 3500);
        }
    }

    // Inicializar totales
    actualizarTotal();
    verificarTablaVacia();
});
