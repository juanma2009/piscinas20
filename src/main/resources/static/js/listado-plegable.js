/**
 * Listado con filtros plegables y FAB de móvil (P-136). Fragmento: templates/fragmentos/listado-plegable.html
 *
 * - Delegación sobre document con addEventListener nativo: funciona aunque el listado llegue por AJAX
 *   y no depende de qué instancia de jQuery quede cargada (#138). Se registra una sola vez
 *   (bandera window.ListadoPlegable).
 * - El estado inicial (abierto/cerrado) lo pinta el servidor; aquí solo se alterna.
 * - [data-filtros-toggle="<id-panel>"]: abre/cierra el panel, actualiza texto, aria-expanded y clase "abierto".
 *   Si está dentro de un FAB, cierra el menú del FAB.
 * - [data-fab-toggle="<id-menu>"]: abre/cierra el menú del FAB.
 */
(function (window, document) {
    'use strict';
    if (window.ListadoPlegable) return;

    var DURACION = 300;

    function ajustarTablas() {
        var $ = window.jQuery;
        try {
            if ($ && $.fn && $.fn.dataTable && $.fn.dataTable.tables) {
                $.fn.dataTable.tables({ visible: true, api: true }).columns.adjust();
            }
        } catch (e) { /* sin DataTables o tabla no inicializada */ }
    }

    function alFinal(panel, fn) {
        var hecho = false;
        function fin(e) {
            if (hecho || (e && (e.target !== panel || e.propertyName !== 'max-height'))) return;
            hecho = true;
            panel.removeEventListener('transitionend', fin);
            fn();
        }
        panel.addEventListener('transitionend', fin);
        window.setTimeout(fin, DURACION + 100); // por si no hay transición (reduced motion, oculto)
    }

    function actualizarBotones(panel, abierto) {
        var botones = document.querySelectorAll('[data-filtros-toggle="' + panel.id + '"]');
        Array.prototype.forEach.call(botones, function (b) {
            b.setAttribute('aria-expanded', abierto ? 'true' : 'false');
            var texto = b.querySelector('[data-filtros-texto]');
            if (texto) texto.textContent = abierto ? 'Ocultar filtros' : 'Mostrar filtros';
        });
    }

    function abrir(panel) {
        panel.classList.add('animando');
        panel.style.maxHeight = '0px';
        panel.classList.add('abierto');
        void panel.offsetHeight; // reflow: parte de 0
        panel.style.maxHeight = panel.scrollHeight + 'px';
        alFinal(panel, function () {
            if (!panel.classList.contains('abierto')) return;
            panel.style.maxHeight = ''; // .abierto => max-height:none (Select2 y datepicker sin cortar)
            panel.classList.remove('animando');
            ajustarTablas();
        });
    }

    function cerrar(panel) {
        panel.classList.add('animando');
        panel.style.maxHeight = panel.scrollHeight + 'px';
        void panel.offsetHeight;
        panel.classList.remove('abierto');
        panel.style.maxHeight = '0px';
        alFinal(panel, function () {
            if (panel.classList.contains('abierto')) return;
            panel.style.maxHeight = '';
            panel.classList.remove('animando');
            ajustarTablas();
        });
    }

    function alternarPanel(id) {
        var panel = document.getElementById(id);
        if (!panel) return;
        var abrirlo = !panel.classList.contains('abierto');
        if (abrirlo) abrir(panel); else cerrar(panel);
        actualizarBotones(panel, abrirlo);
    }

    function alternarFab(boton, forzarCierre) {
        var menu = document.getElementById(boton.getAttribute('data-fab-toggle'));
        if (!menu) return;
        var abrirlo = forzarCierre ? false : !menu.classList.contains('show');
        menu.classList.toggle('show', abrirlo);
        boton.classList.toggle('active', abrirlo);
        boton.setAttribute('aria-expanded', abrirlo ? 'true' : 'false');
    }

    document.addEventListener('click', function (e) {
        var t = e.target && e.target.closest ? e.target : null;
        if (!t) return;

        var filtros = t.closest('[data-filtros-toggle]');
        if (filtros) {
            e.preventDefault();
            alternarPanel(filtros.getAttribute('data-filtros-toggle'));
            var fab = filtros.closest('.listado-fab');
            var principal = fab && fab.querySelector('[data-fab-toggle]');
            if (principal) alternarFab(principal, true);
            return;
        }

        var fabBoton = t.closest('[data-fab-toggle]');
        if (fabBoton) {
            e.preventDefault();
            alternarFab(fabBoton, false);
        }
    });

    window.ListadoPlegable = { alternar: alternarPanel, version: 1 };
})(window, document);
