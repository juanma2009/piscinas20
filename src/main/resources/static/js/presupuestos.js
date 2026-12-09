/**
 * Presupuestos (P-117): utilidades comunes y comportamiento del listado y del detalle.
 *
 * - Compatible con la navegación SPA del layout: no depende de un document.ready global.
 *   Presupuestos.init(root) es idempotente y se llama al cargar el script y tras cada
 *   carga AJAX de contenido (#mainContent).
 * - Avisos con mostrarMensaje / mostrarConfirmacion (nunca alert/confirm).
 * - Las llamadas AJAX detectan la sesión caducada (respuesta HTML del login) y no la inyectan.
 */
(function (window, $) {
    'use strict';
    if (!$) return;

    var P = window.Presupuestos = window.Presupuestos || {};
    P._inits = P._inits || [];

    // ------------------------------------------------------------------ mensajes

    P.mensaje = function (titulo, cuerpo, tipo) {
        if (typeof window.mostrarMensaje === 'function') {
            window.mostrarMensaje(titulo, cuerpo, tipo || 'info');
        } else if (window.console) {
            window.console.warn(titulo + ': ' + $('<div>').html(cuerpo).text());
        }
    };

    P.confirmar = function (titulo, cuerpo) {
        if (typeof window.mostrarConfirmacion === 'function') {
            return window.mostrarConfirmacion(titulo, cuerpo);
        }
        // Sin el modal del layout no se ejecutan acciones destructivas.
        return Promise.resolve(false);
    };

    P.escapar = function (valor) {
        return $('<div>').text(valor == null ? '' : String(valor)).html();
    };

    // ------------------------------------------------------------------ AJAX y sesión

    /** true si la respuesta es la página de login (sesión caducada) en lugar de JSON. */
    P.esRespuestaLogin = function (xhr) {
        if (!xhr) return false;
        if (xhr.status === 401) return true;
        var tipo = typeof xhr.getResponseHeader === 'function' ? (xhr.getResponseHeader('Content-Type') || '') : '';
        if (tipo.indexOf('text/html') !== -1) return true;
        var texto = typeof xhr.responseText === 'string' ? xhr.responseText.replace(/^\s+/, '') : '';
        return texto.charAt(0) === '<';
    };

    P.avisarSesionCaducada = function () {
        P.mensaje('Sesión caducada',
            'Tu sesión ha caducado. Recarga la página e inicia sesión de nuevo; los cambios sin guardar se perderán.',
            'warning');
    };

    /**
     * GET que espera JSON. Si la sesión ha caducado avisa una sola vez y rechaza la promesa;
     * si falla por otro motivo muestra textoError (si se indica).
     */
    P.getJSON = function (url, textoError) {
        return $.ajax({
            url: url,
            method: 'GET',
            dataType: 'json',
            cache: false,
            headers: { 'X-Requested-With': 'XMLHttpRequest', 'Accept': 'application/json' }
        }).fail(function (xhr, estado) {
            if (estado === 'abort') return;
            if (P.esRespuestaLogin(xhr)) {
                P.avisarSesionCaducada();
            } else if (xhr.status === 403) {
                P.mensaje('Sin permiso', 'No tienes permiso para consultar estos datos.', 'danger');
            } else if (textoError) {
                P.mensaje('Error', P.escapar(textoError), 'danger');
            }
        });
    };

    // ------------------------------------------------------------------ números

    /** Interpreta "12.5", "12,5" y "1.234,56" (igual que el servidor). NaN si no es un número. */
    P.numero = function (valor) {
        if (valor == null) return NaN;
        var s = String(valor).replace(/[\s€%]/g, '');
        if (s === '') return NaN;
        if (s.indexOf(',') !== -1) s = s.replace(/\./g, '').replace(',', '.');
        if (!/^[-+]?(\d+\.?\d*|\.\d+)$/.test(s)) return NaN;
        return Number(s);
    };

    /** Redondeo a 2 decimales HALF_UP (como BigDecimal en el servidor). */
    P.round2 = function (x) {
        if (!isFinite(x)) return 0;
        var signo = x < 0 ? -1 : 1;
        var abs = Math.abs(x);
        if (abs < 1e-9) return 0;
        return signo * Number(Math.round(Number(abs + 'e2')) + 'e-2');
    };

    /** 1234.5 -> "1.234,50" */
    P.euros = function (x) {
        var n = P.round2(Number(x) || 0);
        var negativo = n < 0;
        var partes = Math.abs(n).toFixed(2).split('.');
        partes[0] = partes[0].replace(/\B(?=(\d{3})+(?!\d))/g, '.');
        return (negativo ? '-' : '') + partes[0] + ',' + partes[1];
    };

    // ------------------------------------------------------------------ inicialización

    /** Registra un inicializador de página (recibe el nodo raíz). */
    P.registrar = function (fn) {
        if (P._inits.indexOf(fn) === -1) P._inits.push(fn);
    };

    P.init = function (root) {
        var $root = $(root || document);
        P._inits.forEach(function (fn) {
            try {
                fn($root);
            } catch (e) {
                if (window.console) window.console.error('Presupuestos: error al inicializar', e);
            }
        });
    };

    // Listado: Select2 de clientes y bootstrap-datepicker en las fechas del filtro.
    P.registrar(function ($root) {
        var $filtros = $root.find('#filtrosPresupuestos').addBack('#filtrosPresupuestos');
        if (!$filtros.length || $filtros.data('presupuestoInit')) return;
        $filtros.data('presupuestoInit', true);

        var $cliente = $filtros.find('#filtroPresupuestoCliente');
        if ($.fn.select2 && $cliente.length) {
            $cliente.select2({
                width: '100%',
                placeholder: 'Todos los clientes',
                allowClear: true,
                language: { noResults: function () { return 'Sin resultados'; } }
            });
        }

        // jQuery UI también define $.fn.datepicker: se usa el de bootstrap-datepicker con noConflict.
        if ($.fn.datepicker && $.fn.datepicker.noConflict && !$.fn.bootstrapDP) {
            $.fn.bootstrapDP = $.fn.datepicker.noConflict();
        }
        if ($.fn.bootstrapDP) {
            $filtros.find('.js-fecha-filtro').bootstrapDP({
                format: 'dd/mm/yyyy',
                language: 'es-PE', // locale incluido en static/js (bootstrap-datepicker 1.7.1)
                autoclose: true,
                todayHighlight: true,
                clearBtn: true,
                weekStart: 1
            });
        }
    });

    // Detalle y listado: confirmación de acciones POST marcadas con .js-confirmar.
    if (!P._confirmacionDelegada) {
        P._confirmacionDelegada = true;
        $(document).on('submit', 'form.js-confirmar', function (e) {
            var form = this;
            var $form = $(form);
            if ($form.data('confirmado')) return; // segunda vuelta: se envía
            e.preventDefault();
            P.confirmar($form.data('titulo') || 'Confirmar', P.escapar($form.data('mensaje') || '¿Seguro?'))
                .then(function (ok) {
                    if (!ok) return;
                    $form.data('confirmado', true);
                    $form.find('button[type="submit"]').prop('disabled', true);
                    form.submit();
                });
        });
        // Evita dobles envíos en las acciones POST sin confirmación.
        $(document).on('submit', 'form.js-accion-presupuesto:not(.js-confirmar)', function () {
            $(this).find('button[type="submit"]').prop('disabled', true);
        });
        // Navegación SPA: volver a inicializar cuando el layout cargue contenido por AJAX.
        $(document).on('ajaxComplete.presupuestos', function () {
            if (document.getElementById('mainContent')) P.init('#mainContent');
        });
    }

    $(function () { P.init(document); });
})(window, window.jQuery);
