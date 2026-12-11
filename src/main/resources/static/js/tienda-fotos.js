/**
 * Gestor de fotos de una joya de Tienda online (P-118 F1).
 * API (con CSRF, fuera de /api): POST multipart "fotos[]", DELETE /{id}, PUT /{id}/principal, PUT /orden [ids].
 * Valida en cliente: hasta 6 fotos, JPEG/PNG/WebP, 10 MB. Datos del servidor siempre con textContent.
 */
(function (window, document) {
    'use strict';

    var TIPOS = ['image/jpeg', 'image/png', 'image/webp'];

    function esc(t) { var d = document.createElement('div'); d.textContent = t; return d.innerHTML; }
    function msg(titulo, texto, tipo) {
        if (typeof window.mostrarMensaje === 'function') window.mostrarMensaje(titulo, esc(texto), tipo || 'danger');
    }

    function init() {
        var raiz = document.getElementById('tiendaFotos');
        if (!raiz || raiz.getAttribute('data-tienda-init') === '1') return;
        raiz.setAttribute('data-tienda-init', '1');

        var base = raiz.getAttribute('data-url');
        var cab = raiz.getAttribute('data-csrf-header');
        var tok = raiz.getAttribute('data-csrf-token');
        var max = parseInt(raiz.getAttribute('data-max'), 10) || 6;
        var maxBytes = (parseInt(raiz.getAttribute('data-max-mb'), 10) || 10) * 1024 * 1024;
        var lista = document.getElementById('tiendaFotosLista');
        var vacio = document.getElementById('tiendaFotosVacio');
        var entrada = document.getElementById('tiendaFotosInput');
        var estado = document.getElementById('tiendaFotosEstado');
        var ocupado = false;

        function actuales() {
            return Array.prototype.map.call(lista.querySelectorAll('.tienda-foto'), function (li) {
                return { id: li.getAttribute('data-id'), url: li.getAttribute('data-url'), miniatura: li.getAttribute('data-miniatura'),
                    principal: li.getAttribute('data-principal') === 'true' };
            });
        }

        function boton(clase, icono, titulo, fn, deshabilitado) {
            var b = document.createElement('button');
            b.type = 'button';
            b.className = 'btn btn-sm ' + clase;
            b.title = titulo;
            b.setAttribute('aria-label', titulo);
            b.disabled = !!deshabilitado || ocupado;
            var i = document.createElement('i');
            i.className = 'fas ' + icono;
            i.setAttribute('aria-hidden', 'true');
            b.appendChild(i);
            b.addEventListener('click', fn);
            return b;
        }

        function pintar(fotos) {
            lista.textContent = '';
            fotos.forEach(function (f, n) {
                var li = document.createElement('li');
                li.className = 'tienda-foto' + (f.principal ? ' principal' : '');
                li.setAttribute('data-id', f.id);
                li.setAttribute('data-url', f.url || '');
                li.setAttribute('data-miniatura', f.miniatura || '');
                li.setAttribute('data-principal', f.principal ? 'true' : 'false');
                var img = document.createElement('img');
                img.src = f.miniatura || f.url;
                img.alt = 'Foto ' + (n + 1) + ' de la joya';
                li.appendChild(img);
                if (f.principal) {
                    var ins = document.createElement('span');
                    ins.className = 'badge badge-success';
                    ins.textContent = 'Principal';
                    li.appendChild(ins);
                }
                var acc = document.createElement('div');
                acc.className = 'mt-1';
                acc.appendChild(boton('btn-outline-secondary', 'fa-arrow-left', 'Mover antes', function () { mover(n, -1); }, n === 0));
                acc.appendChild(boton('btn-outline-secondary', 'fa-arrow-right', 'Mover después', function () { mover(n, 1); }, n === fotos.length - 1));
                acc.appendChild(boton('btn-outline-success', 'fa-star', 'Hacer principal', function () { principal(f.id); }, f.principal));
                acc.appendChild(boton('btn-outline-danger', 'fa-trash', 'Borrar foto', function () { borrar(f.id); }));
                li.appendChild(acc);
                lista.appendChild(li);
            });
            vacio.classList.toggle('d-none', fotos.length > 0);
            entrada.disabled = ocupado || fotos.length >= max;
        }

        function peticion(url, opciones) {
            ocupado = true;
            estado.textContent = 'Procesando…';
            pintar(actuales());
            opciones.headers = opciones.headers || {};
            opciones.headers[cab] = tok;
            opciones.headers['Accept'] = 'application/json';
            opciones.credentials = 'same-origin';
            return fetch(url, opciones).then(function (r) {
                var tipo = r.headers.get('Content-Type') || '';
                if (tipo.indexOf('json') < 0) {
                    throw new Error(r.status === 401 || r.redirected || tipo.indexOf('html') >= 0
                        ? 'La sesión ha caducado. Vuelve a iniciar sesión y repite la operación.'
                        : 'Respuesta inesperada del servidor (' + r.status + ').');
                }
                return r.json().then(function (j) {
                    if (!r.ok) throw new Error(j && j.message ? j.message : 'No se ha podido completar la operación.');
                    return j;
                });
            }).then(function (j) {
                ocupado = false;
                estado.textContent = '';
                pintar(j.fotos || []);
                if (j.pasadaABorrador) {
                    var pub = document.getElementById('publicada');
                    if (pub) pub.checked = false;
                    msg('Joya en borrador', 'Sin fotos la joya no puede estar publicada: ha pasado a borrador.', 'warning');
                }
            }).catch(function (e) {
                ocupado = false;
                estado.textContent = '';
                pintar(actuales());
                msg('Fotos', e.message || 'No se ha podido completar la operación.');
            });
        }

        function mover(n, d) {
            var ids = actuales().map(function (f) { return Number(f.id); });
            var otro = n + d;
            if (otro < 0 || otro >= ids.length) return;
            var t = ids[n]; ids[n] = ids[otro]; ids[otro] = t;
            peticion(base + '/orden', { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(ids) });
        }
        function principal(id) { peticion(base + '/' + encodeURIComponent(id) + '/principal', { method: 'PUT' }); }
        function borrar(id) {
            if (typeof window.mostrarConfirmacion !== 'function') return;
            window.mostrarConfirmacion('Borrar foto', '¿Seguro que quieres borrar esta foto?').then(function (si) {
                if (si) peticion(base + '/' + encodeURIComponent(id), { method: 'DELETE' });
            });
        }

        entrada.addEventListener('change', function () {
            var archivos = Array.prototype.slice.call(entrada.files);
            entrada.value = '';
            if (!archivos.length) return;
            var hay = actuales().length;
            if (hay + archivos.length > max) {
                msg('Fotos', 'Una joya admite hasta ' + max + ' fotos (ya tiene ' + hay + ').', 'warning');
                return;
            }
            for (var i = 0; i < archivos.length; i++) {
                var a = archivos[i];
                if (TIPOS.indexOf(a.type) < 0) { msg('Fotos', '"' + a.name + '" no es JPEG, PNG ni WebP.', 'warning'); return; }
                if (a.size > maxBytes) { msg('Fotos', '"' + a.name + '" supera los 10 MB.', 'warning'); return; }
            }
            var datos = new FormData();
            archivos.forEach(function (a) { datos.append('fotos[]', a); });
            peticion(base, { method: 'POST', body: datos });
        });

        pintar(actuales());
    }

    window.TiendaFotos = { init: init };
    init();
    if (window.jQuery) window.jQuery(document).ajaxComplete(init);
})(window, document);
