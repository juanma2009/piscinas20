/**
 * Formulario de joya de Tienda online (P-118 F1): suplemento solo si el metal se admite,
 * bloque de dos metales, medidas como etiquetas y validación previa al envío.
 * Idempotente (TiendaJoyaForm.init) y compatible con la navegación SPA por AJAX.
 */
(function (window, document) {
    'use strict';

    function avisar(texto) {
        if (typeof window.mostrarMensaje === 'function') {
            var d = document.createElement('div');
            d.textContent = texto;
            window.mostrarMensaje('Revisa el formulario', d.innerHTML, 'warning');
        }
    }

    function init() {
        var form = document.getElementById('formJoya');
        if (!form || form.getAttribute('data-tienda-init') === '1') return;
        form.setAttribute('data-tienda-init', '1');

        var dos = document.getElementById('admiteDosMetales');
        var bloqueDos = document.getElementById('bloqueDosMetales');

        function filas() { return Array.prototype.slice.call(form.querySelectorAll('.metal-fila')); }
        function admitidos() {
            return filas().filter(function (f) { return f.querySelector('.js-metal-admite').checked; }).length;
        }
        function refrescar() {
            filas().forEach(function (f) {
                var sup = f.querySelector('.js-metal-suplemento');
                sup.disabled = !f.querySelector('.js-metal-admite').checked;
            });
            if (bloqueDos && dos) bloqueDos.style.display = dos.checked ? '' : 'none';
        }
        form.addEventListener('change', refrescar);
        refrescar();

        // Medidas
        var lista = document.getElementById('listaMedidas');
        var campo = document.getElementById('nuevaMedida');
        var btn = document.getElementById('btnAnadirMedida');

        function valores() {
            return Array.prototype.map.call(lista.querySelectorAll('input[name="medidas"]'), function (i) { return i.value.toLowerCase(); });
        }
        function anadir() {
            var v = campo.value.trim();
            if (!v) return;
            if (valores().indexOf(v.toLowerCase()) >= 0) { avisar('La medida "' + v + '" ya está en la lista.'); return; }
            var chip = document.createElement('span');
            chip.className = 'chip';
            var t = document.createElement('span');
            t.className = 'chip-texto';
            t.textContent = v;
            var h = document.createElement('input');
            h.type = 'hidden'; h.name = 'medidas'; h.value = v;
            var q = document.createElement('button');
            q.type = 'button'; q.className = 'js-quitar-medida';
            q.setAttribute('aria-label', 'Quitar ' + v);
            q.textContent = '×';
            chip.appendChild(t); chip.appendChild(h); chip.appendChild(q);
            lista.appendChild(chip);
            campo.value = '';
            campo.focus();
        }
        btn.addEventListener('click', anadir);
        campo.addEventListener('keydown', function (e) {
            if (e.key === 'Enter') { e.preventDefault(); anadir(); }
        });
        lista.addEventListener('click', function (e) {
            var b = e.target.closest ? e.target.closest('.js-quitar-medida') : null;
            if (b) { b.parentNode.parentNode.removeChild(b.parentNode); }
        });

        form.addEventListener('submit', function (e) {
            var pendiente = campo.value.trim();
            if (pendiente) anadir();
            var errores = [];
            if (!document.getElementById('nombre').value.trim()) errores.push('El nombre es obligatorio.');
            if (!document.getElementById('categoria').value) errores.push('Elige una categoría.');
            var precio = document.getElementById('precioBase').value;
            if (precio === '' || Number(precio) < 0) errores.push('El precio base es obligatorio y no puede ser negativo.');
            if (dos.checked && admitidos() < 2) errores.push('Para admitir dos metales hay que admitir al menos dos metales.');
            if (errores.length) {
                e.preventDefault();
                avisar(errores.join('\n'));
            }
        });
    }

    window.TiendaJoyaForm = { init: init };
    init();
    if (window.jQuery) window.jQuery(document).ajaxComplete(init);
})(window, document);
