/*
 * H.U.12 — Tutorial de inducción paso a paso (plantillas/tutorial.xhtml).
 * Al terminar u omitir, avisa al servidor (p:remoteCommand uppaTutorialCompletado)
 * y oculta el diálogo para dejar acceso pleno al tablero.
 */
(function () {
    function iniciar() {
        var raiz = document.getElementById('tuto');
        if (!raiz || raiz.dataset.listo) {
            return;
        }
        raiz.dataset.listo = '1';
        var pasos = raiz.querySelectorAll('.tuto-paso');
        var puntos = raiz.querySelector('.tuto-puntos');
        var anterior = raiz.querySelector('.tuto-anterior');
        var siguiente = raiz.querySelector('.tuto-siguiente');
        var omitir = raiz.querySelector('.tuto-omitir');
        var actual = 0;

        for (var i = 0; i < pasos.length; i++) {
            var p = document.createElement('span');
            p.className = 'tuto-punto';
            puntos.appendChild(p);
        }

        function texto(boton, valor) {
            var t = boton.querySelector('.ui-button-text');
            if (t) {
                t.textContent = valor;
            }
        }

        function mostrar(n) {
            actual = n;
            for (var i = 0; i < pasos.length; i++) {
                pasos[i].classList.toggle('activo', i === n);
                puntos.children[i].classList.toggle('activo', i === n);
            }
            anterior.style.visibility = n === 0 ? 'hidden' : 'visible';
            texto(siguiente, n === pasos.length - 1 ? '¡Empezar!' : 'Siguiente');
            omitir.style.visibility = n === pasos.length - 1 ? 'hidden' : 'visible';
        }

        function terminar() {
            if (window.uppaTutorialCompletado) {
                window.uppaTutorialCompletado();
            }
            if (window.PF && PF('dlgTutorial')) {
                PF('dlgTutorial').hide();
            }
        }

        anterior.addEventListener('click', function () {
            if (actual > 0) {
                mostrar(actual - 1);
            }
        });
        siguiente.addEventListener('click', function () {
            if (actual < pasos.length - 1) {
                mostrar(actual + 1);
            } else {
                terminar();
            }
        });
        omitir.addEventListener('click', terminar);
        mostrar(0);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', iniciar);
    } else {
        iniciar();
    }
})();
