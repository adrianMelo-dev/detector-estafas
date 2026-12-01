/* Pantallas de la app. Aquí no se decide nada sobre estafas: todo el
   análisis lo hace detector-api (Haskell). Este archivo solo pinta lo que
   Haskell responde y le pide a Android los permisos y los datos. */
{
const $ = id => document.getElementById(id);
const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);

const NIVEL_TXT = { SinSenales: 'SIN SEÑALES', Bajo: 'BAJO', Medio: 'MEDIO', Alto: 'ALTO', MuyAlto: 'MUY ALTO' };
const EJEMPLOS = [
  { t: 'Hola tía, adivina quién soy. Cambié de número, guarda este. Oye, me urge un favor, ¿me prestas 2 mil? Te los regreso el lunes, te paso la cuenta para la transferencia.', d: true, f: false },
  { t: '¡FELICIDADES! Su número fue el GANADOR de una moto en el MEGA SORTEO. Para liberar su premio deposite $1,200 de gastos de envío en OXXO.', d: true, f: true },
  { t: 'Bueno, señora, habla el comandante Ramírez. Tenemos detenido a su hijo por un accidente. Necesita depositar 15 mil pesos en el OXXO de inmediato. No cuelgue y no le diga a nadie.', d: true, f: true },
];

// ---------- puente con Android (en el navegador se usa uno de prueba) ----------
const A = window.Android || crearPrueba();
let siguiente = 0;
const pendientes = {};
window.__cb = (id, texto) => {
  const f = pendientes[id];
  delete pendientes[id];
  let datos = null;
  try { datos = JSON.parse(texto); } catch (e) { datos = { error: 'Respuesta ilegible' }; }
  if (f) f(datos);
};
const pedir = (metodo, ...args) => new Promise(ok => { const id = String(++siguiente); pendientes[id] = ok; A[metodo](id, ...args); });
const leerJson = (txt, porDefecto) => { try { return JSON.parse(txt); } catch (e) { return porDefecto; } };

let ejemploActual = -1;
let estado = {};
let motorOk = null;

// ---------- navegación ----------
const PANTALLAS = ['inicio', 'revisar', 'resultado', 'avisos', 'ajustes'];
function ir(nombre) {
  if (!PANTALLAS.includes(nombre)) nombre = 'inicio';
  PANTALLAS.forEach(p => { $('p-' + p).hidden = p !== nombre; });
  document.querySelectorAll('#tabs button').forEach(b => {
    const activo = b.dataset.ir === nombre || (nombre === 'resultado' && b.dataset.ir === 'revisar');
    if (activo) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current');
  });
  const barra = $('p-' + nombre).dataset.barra;
  if (barra && A.barra) A.barra(barra);
  if (nombre === 'inicio') pintarInicio();
  if (nombre === 'avisos') pintarAvisos();
  if (nombre === 'ajustes') pintarAjustes();
  window.scrollTo(0, 0);
}
document.addEventListener('click', ev => {
  const b = ev.target.closest('[data-ir]');
  if (b) { ev.preventDefault(); ir(b.dataset.ir); }
});

function aviso(texto) {
  const t = $('toast');
  t.textContent = texto;
  t.hidden = false;
  clearTimeout(aviso.t);
  aviso.t = setTimeout(() => { t.hidden = true; }, 3800);
}

// ---------- motor en Haskell ----------
async function revisarMotor() {
  const pill = $('motor-pill');
  pill.className = 'sticker';
  $('motor-txt').textContent = 'revisando…';
  const r = await pedir('motor');
  motorOk = !!(r && r.ok);
  pill.className = 'sticker ' + (motorOk ? 'ok' : 'no');
  $('motor-txt').textContent = motorOk ? 'conectado' : 'apagado';
  $('motor-estado').innerHTML = motorOk
    ? '<b>Conectado.</b> detector-api respondió con ' + esc(r.senales) + ' señales y ' + esc(r.reglas) + ' reglas.'
    : '<b>Apagado.</b> Prende el servidor en la laptop o en Termux y vuelve a revisar.';
}
$('motor-pill').addEventListener('click', () => { if (motorOk) aviso('Haskell está respondiendo en 127.0.0.1:8077.'); else ir('ajustes'); });

// ---------- inicio ----------
const PROTECCION = [
  { k: 'llamadas', n: 'Llamadas', i: 'i-tel', d: 'Avisa si llama un número desconocido' },
  { k: 'mensajes', n: 'WhatsApp y SMS', i: 'i-chat', d: 'Revisa los mensajes que llegan' },
  { k: 'pantalla', n: 'Lector de pantalla', i: 'i-ojo', d: 'Revisa el chat abierto' },
  { k: 'contactos', n: 'Contactos', i: 'i-contactos', d: 'Sabe si el número es conocido' },
  { k: 'avisos', n: 'Notificaciones', i: 'i-campana', d: 'Para mostrarte las alertas' },
];
function pintarInicio() {
  estado = leerJson(A.estado(), {});
  const activos = PROTECCION.filter(p => estado[p.k]).length;
  $('prot-cuenta').textContent = activos + '/' + PROTECCION.length;
  $('prot-seg').innerHTML = PROTECCION.map(p => `<i class="${estado[p.k] ? 'on' : ''}"></i>`).join('');
  $('prot-msg').textContent = activos === PROTECCION.length ? 'Todo listo: Haskell revisa tus llamadas y mensajes.'
    : 'Activa lo que falta para que Haskell pueda revisar todo.';
  $('prot-tiles').innerHTML = PROTECCION.map(p => `<button type="button" class="tile ${estado[p.k] ? 'on' : 'off'}" data-activar="${p.k}">
      <span class="ico"><svg><use href="#${p.i}"/></svg></span><b>${p.n}</b>
      <span class="estado">${estado[p.k] ? '✓ Activo' : 'Activar'}</span></button>`).join('');
  const lista = leerJson(A.historial(), []);
  $('ultimos').innerHTML = lista.length ? lista.slice(0, 3).map(tarjetaAviso).join('') : vacio('Todavía no hay avisos', 'Cuando Haskell marque algo sospechoso aparecerá aquí.');
}
$('prot-tiles').addEventListener('click', ev => {
  const b = ev.target.closest('[data-activar]');
  if (!b) return;
  if (estado[b.dataset.activar]) { aviso('Ya está activo.'); return; }
  A.activar(b.dataset.activar);
});
$('a-dictar').addEventListener('click', () => {
  // Si acaba de llamar un número desconocido, ya se marcan sus casillas.
  $('chk-desc').checked = !!estado.reciente;
  $('chk-for').checked = !!(estado.reciente && estado.recienteForanea);
  $('txt').value = '';
  ir('revisar');
  A.dictar();
});
$('a-pantalla').addEventListener('click', () => {
  if (!estado.pantalla) { aviso('Primero activa el lector de pantalla.'); A.activar('pantalla'); return; }
  aviso('Abre el chat en WhatsApp y toca el botón de accesibilidad (el muñequito). Haskell revisará lo que se ve.');
});
$('a-probar').addEventListener('click', async () => {
  aviso('Preguntando a Haskell…');
  const r = await pedir('probarAviso');
  if (r.error) { aviso('El motor en Haskell está apagado.'); revisarMotor(); return; }
  aviso('Haskell respondió ' + (r.nivelTexto || '') + '. Revisa tus notificaciones.');
  pintarInicio();
});

// ---------- avisos ----------
const ORIGEN_ICO = o => /llamada/i.test(o) ? 'i-tel' : /pantalla/i.test(o) ? 'i-ojo' : 'i-chat';
function hace(ms) {
  const m = Math.round((Date.now() - ms) / 60000);
  if (m < 1) return 'ahora';
  if (m < 60) return 'hace ' + m + ' min';
  const h = Math.round(m / 60);
  if (h < 24) return 'hace ' + h + ' h';
  return 'hace ' + Math.round(h / 24) + ' d';
}
function tarjetaAviso(a, i) {
  const color = { SinSenales: 'var(--menta)', Bajo: 'var(--menta)', Medio: 'var(--amarillo)', Alto: 'var(--naranja)', MuyAlto: 'var(--rojo)' }[a.nivel] || 'var(--menta)';
  const detalle = /llamada/i.test(a.origen) ? 'Toca para contar lo que te dijeron y revisarlo.' : (a.modalidad ? a.modalidad + '. ' : '') + a.texto;
  return `<button type="button" class="aviso" data-aviso="${i}">
    <span class="franja" style="background:${color}"></span>
    <span class="cont">
      <span class="arriba"><span class="origen"><svg><use href="#${ORIGEN_ICO(a.origen)}"/></svg>${esc(a.origen)}${a.quien ? ' · ' + esc(a.quien) : ''}</span><span class="cuando">${hace(a.hora)}</span></span>
      <span><span class="badge k-${esc(a.nivel)}">${esc(a.nivelTexto || NIVEL_TXT[a.nivel] || '')}</span> <small style="display:inline">${esc(a.puntaje)} puntos</small></span>
      <p>${esc(detalle)}</p>
    </span></button>`;
}
function vacio(titulo, texto) {
  return `<div class="vacio"><svg viewBox="0 0 120 150"><use href="#lambi"/></svg><b>${esc(titulo)}</b>${esc(texto)}</div>`;
}
let filtro = 'todos';
function pintarAvisos() {
  const lista = leerJson(A.historial(), []);
  const vis = lista.map((a, i) => [a, i]).filter(([a]) => filtro === 'todos' || (filtro === 'llamadas') === /llamada/i.test(a.origen));
  $('lista').innerHTML = vis.length ? vis.map(([a, i]) => tarjetaAviso(a, i)).join('') : vacio('Nada por aquí', 'Los mensajes y llamadas sospechosos aparecerán en esta lista.');
  $('b-borrar-hist').hidden = !lista.length;
}
$('filtros').addEventListener('click', ev => {
  const b = ev.target.closest('[data-f]');
  if (!b) return;
  filtro = b.dataset.f;
  document.querySelectorAll('#filtros .chip').forEach(c => c.classList.toggle('activo', c === b));
  pintarAvisos();
});
document.addEventListener('click', ev => {
  const b = ev.target.closest('[data-aviso]');
  if (!b) return;
  const a = leerJson(A.historial(), [])[+b.dataset.aviso];
  if (!a) return;
  $('chk-desc').checked = !!a.desconocido;
  $('chk-for').checked = !!a.foranea;
  if (/llamada/i.test(a.origen)) { $('txt').value = ''; ir('revisar'); A.dictar(); return; }
  $('txt').value = a.texto;
  revisar();
});
$('b-borrar-hist').addEventListener('click', () => { A.borrarHistorial(); pintarAvisos(); aviso('Historial borrado.'); });

// ---------- revisar ----------
$('b-pegar').addEventListener('click', () => {
  const t = A.pegar ? A.pegar() : '';
  if (t) { $('txt').value = t; aviso('Texto pegado.'); } else aviso('No hay texto copiado.');
});
$('b-dictar').addEventListener('click', () => A.dictar());
$('b-ejemplo').addEventListener('click', () => {
  ejemploActual = (ejemploActual + 1) % EJEMPLOS.length;
  const e = EJEMPLOS[ejemploActual];
  $('txt').value = e.t;
  $('chk-desc').checked = e.d;
  $('chk-for').checked = e.f;
});
$('b-limpiar').addEventListener('click', () => { $('txt').value = ''; $('chk-desc').checked = false; $('chk-for').checked = false; $('txt').focus(); });
$('b-revisar').addEventListener('click', () => revisar());
window.alDictar = texto => { if (texto) { $('txt').value = texto; revisar(); } };

async function revisar() {
  const texto = $('txt').value.trim();
  if (!texto && !$('chk-desc').checked) { aviso('Escribe o pega un mensaje primero.'); ir('revisar'); return; }
  $('cargando').hidden = false;
  const inicio = Date.now();
  const r = await pedir('analizar', texto, $('chk-desc').checked, $('chk-for').checked);
  await new Promise(ok => setTimeout(ok, Math.max(0, 700 - (Date.now() - inicio))));
  $('cargando').hidden = true;
  mostrarResultado(r);
}

// ---------- resultado ----------
const CX = 160, CY = 160, RADIO = 118;
function punto(v, r) { const a = Math.PI * (1 - Math.min(v, 16) / 16); return [CX + r * Math.cos(a), CY - r * Math.sin(a)]; }
function arco(a, b, r) { const [x1, y1] = punto(a, r), [x2, y2] = punto(b, r); return `M${x1.toFixed(1)} ${y1.toFixed(1)} A${r} ${r} 0 0 1 ${x2.toFixed(1)} ${y2.toFixed(1)}`; }
(function prepararMedidor() {
  const zonas = [[0, 3], [3, 6], [6, 10], [10, 16]];
  document.querySelectorAll('#gauge .z').forEach((p, i) => p.setAttribute('d', arco(zonas[i][0] + 0.08, zonas[i][1] - 0.08, RADIO)));
  const g = $('gauge');
  const ns = 'http://www.w3.org/2000/svg';
  [[RADIO + 13], [RADIO - 13]].forEach(([r]) => { const p = document.createElementNS(ns, 'path'); p.setAttribute('d', arco(0, 16, r)); p.setAttribute('class', 'marco'); g.insertBefore(p, g.firstChild); });
  [['BAJO', 1.5], ['MEDIO', 4.5], ['ALTO', 8], ['MUY ALTO', 13]].forEach(([t, v]) => {
    const [x, y] = punto(v, RADIO + 28);
    const tx = document.createElementNS(ns, 'text');
    tx.setAttribute('x', x.toFixed(1)); tx.setAttribute('y', (y + 4).toFixed(1));
    tx.setAttribute('text-anchor', x < CX - 10 ? 'end' : x > CX + 10 ? 'start' : 'middle');
    tx.setAttribute('class', 'etq'); tx.textContent = t; g.appendChild(tx);
  });
})();

function marcar(normal, palabras) {
  const rangos = [];
  const t = ' ' + normal + ' ';
  palabras.forEach(p => { const k = p.trim(); if (!k) return; let i = t.indexOf(' ' + k); while (i >= 0) { rangos.push([i, i + k.length]); i = t.indexOf(' ' + k, i + 1); } });
  rangos.sort((a, b) => a[0] - b[0]);
  const unidos = [];
  rangos.forEach(r => { const u = unidos[unidos.length - 1]; if (u && r[0] <= u[1]) u[1] = Math.max(u[1], r[1]); else unidos.push(r.slice()); });
  let html = '', pos = 0;
  unidos.forEach(([a, b]) => { html += esc(normal.slice(pos, a)) + '<mark>' + esc(normal.slice(a, b)) + '</mark>'; pos = b; });
  return html + esc(normal.slice(pos));
}

let ultimo = null;
function mostrarResultado(r) {
  ir('resultado');
  const hero = $('res-hero');
  if (!r || r.error) {
    hero.className = 'hero-res k-MuyAlto';
    $('res-nivel').textContent = 'SIN MOTOR';
    $('res-mod').textContent = 'No pude hablar con tu programa en Haskell.';
    $('res-num').textContent = '–';
    $('aguja').style.transform = 'rotate(0deg)';
    $('res-cuerpo').innerHTML = `<div class="tarjeta error"><h3>El motor en Haskell está apagado</h3>
      <p>Prende detector-api en la laptop (socat) o en Termux (detector-servidor) y vuelve a intentarlo.</p>
      <div class="fila-botones"><button class="boton" type="button" data-ir="ajustes">Ver cómo prenderlo</button><button class="boton suave" type="button" data-ir="revisar">Volver</button></div></div>`;
    if (A.barra) A.barra('#FF3B5C');
    revisarMotor();
    return;
  }
  ultimo = r;
  const nivel = r.nivel || 'SinSenales';
  hero.className = 'hero-res k-' + nivel;
  if (A.barra) A.barra({ SinSenales: '#19C2A0', Bajo: '#19C2A0', Medio: '#FFD23F', Alto: '#FF8A1F', MuyAlto: '#FF3B5C' }[nivel]);
  $('res-nivel').textContent = r.nivelTexto || NIVEL_TXT[nivel];
  const reglas = r.reglas || [], senales = r.senales || [], consejos = r.consejos || [];
  $('res-mod').textContent = reglas.length ? reglas.map(g => g.modalidad).join(' · ') : (senales.length ? 'Ninguna regla de estafa se cumplió.' : 'Haskell no encontró señales de alerta.');
  $('aguja').style.transform = 'rotate(0deg)';
  requestAnimationFrame(() => requestAnimationFrame(() => { $('aguja').style.transform = `rotate(${Math.min(r.puntaje, 16) / 16 * 180}deg)`; }));
  contar($('res-num'), r.puntaje);

  const todas = senales.flatMap(s => s.palabras || []);
  const filas = senales.map(s => `<div class="senal"><code>${esc(s.senal)}</code><span class="peso">+${esc(s.peso)}</span>
      <p>${esc(s.descripcion)}</p>
      <div class="palabras">${(s.palabras || []).length ? s.palabras.map(p => `<span>${esc(p)}</span>`).join('') : '<em>Por el número que llamó o escribió</em>'}</div></div>`).join('');
  const marcaPos = Math.min(r.puntaje, 16) / 16 * 100;
  $('res-cuerpo').innerHTML = `
    <article class="tarjeta paso">
      <div class="paso-top"><span class="paso-num">Paso 1</span><h3>Normalizar</h3></div>
      <div class="norm">${r.normalizado ? marcar(r.normalizado, todas) : '<em>Sin texto: solo se revisó el número.</em>'}</div>
      <span class="fn">normalizar :: String -> String</span>
    </article>
    <article class="tarjeta paso">
      <div class="paso-top"><span class="paso-num">Paso 2</span><h3>Señales de alerta</h3></div>
      ${senales.length ? filas : '<p class="veredicto">No encontré señales de alerta.</p>'}
      <span class="fn">detectarConEvidencia</span>
    </article>
    <article class="tarjeta paso">
      <div class="paso-top"><span class="paso-num">Paso 3</span><h3>Reglas</h3></div>
      ${reglas.length ? reglas.map(g => `<div class="regla"><b><span class="id">${esc(g.nombre)}</span>${esc(g.modalidad)}</b><p>${esc(g.explicacion)}</p></div>`).join('') : '<p class="veredicto">Ninguna de las 10 reglas se cumple.</p>'}
      <span class="fn">diagnosticar · seCumple</span>
    </article>
    <article class="tarjeta paso">
      <div class="paso-top"><span class="paso-num">Paso 4</span><h3>Riesgo</h3></div>
      <div class="escala"><i></i><i></i><i></i><i></i><span class="marca" style="left:${marcaPos}%"></span></div>
      <div class="escala-etq">${[0, 3, 6, 10, 16].map(v => `<span style="left:${v / 16 * 100}%">${v}</span>`).join('')}</div>
      <p class="veredicto"><b>${esc(r.puntaje)} puntos</b> y <b>${reglas.length} ${reglas.length === 1 ? 'regla' : 'reglas'}</b>: riesgo <b>${esc((r.nivelTexto || '').toLowerCase())}</b>. Con 2 reglas o 10 puntos es muy alto; con 1 regla o 6 puntos, alto.</p>
      <span class="fn">clasificar</span>
    </article>
    <article class="tarjeta">
      <h3>Qué hacer</h3>
      <ol class="consejos">${consejos.map(c => `<li>${esc(c)}</li>`).join('')}</ol>
    </article>
    <div class="terminal">
      <div class="term-top"><i></i><i></i><i></i><span>λ detector-api · respuesta de Haskell</span></div>
      <pre>${esc((r.reporte || '').trim().replace(/-{8,}/g, '------'))}</pre>
    </div>
    <div class="fila-botones">
      <button class="boton" type="button" id="b-compartir"><svg><use href="#i-compartir"/></svg>Compartir</button>
      <button class="boton suave" type="button" data-ir="revisar">Revisar otro</button>
    </div>`;
  $('b-compartir').addEventListener('click', () => A.compartir('Revisé este mensaje con el detector de estafas:\n' + (ultimo.reporte || '')));
}
function contar(el, fin) {
  const t0 = performance.now();
  const paso = t => { const q = Math.min(1, (t - t0) / 900); el.textContent = Math.round(fin * (1 - Math.pow(1 - q, 3))); if (q < 1) requestAnimationFrame(paso); };
  requestAnimationFrame(paso);
}

// ---------- ajustes ----------
function pintarAjustes() {
  estado = leerJson(A.estado(), {});
  $('lada').value = estado.lada || '';
  $('chk-auto').checked = !!estado.auto;
  $('b-lector').hidden = !!estado.pantalla;
}
$('lada').addEventListener('input', () => { const d = $('lada').value.replace(/\D/g, ''); $('lada').value = d; if (d.length === 2 || d.length === 3) A.guardarLada(d); });
$('chk-auto').addEventListener('change', () => { A.autoPantalla($('chk-auto').checked); if ($('chk-auto').checked && !estado.pantalla) A.activar('pantalla'); });
$('b-lector').addEventListener('click', () => A.activar('pantalla'));
$('b-reintentar').addEventListener('click', () => revisarMotor());
$('b-termux').addEventListener('click', () => A.abrirTermux());
$('b-bateria').addEventListener('click', () => A.activar('bateria'));

// ---------- llamadas desde Android ----------
window.desdeAndroid = d => {
  if (!d) return;
  if (d.texto != null) $('txt').value = d.texto;
  $('chk-desc').checked = !!d.desconocido;
  $('chk-for').checked = !!d.foranea;
  if (d.voz) { ir('revisar'); A.dictar(); }
  else if (d.analizar && (d.texto || d.desconocido)) revisar();
  else ir('revisar');
};
window.atras = () => {
  if (!$('cargando').hidden) return true;
  if (!$('p-resultado').hidden) { ir('revisar'); return true; }
  if ($('p-inicio').hidden) { ir('inicio'); return true; }
  return false;
};
window.alVolver = () => {
  if (!$('p-inicio').hidden) pintarInicio();
  if (!$('p-ajustes').hidden) pintarAjustes();
  revisarMotor();
};

ir(location.hash.slice(1) || 'inicio');
revisarMotor();
if (window.__inicial) window.desdeAndroid(window.__inicial);

// ---------- puente de prueba para ver las pantallas en una computadora ----------
function crearPrueba() {
  const sobrino = {"motor":"Haskell","nivel":"Alto","nivelTexto":"ALTO","puntaje":9,"desconocido":true,"foranea":true,"lada":"55","normalizado":"hola tia adivina quien soy cambie de numero guarda este oye me urge un favor me prestas 2 mil te los regreso el lunes te paso la cuenta para la transferencia","senales":[{"senal":"NumeroDesconocido","peso":1,"descripcion":"El número no lo tienes guardado.","palabras":[]},{"senal":"LadaForanea","peso":1,"descripcion":"La lada es de otra ciudad o de otro país.","palabras":[]},{"senal":"PideDeposito","peso":3,"descripcion":"Te piden depositar, transferir, prestar dinero o hacer una recarga.","palabras":["transfer","presta","urge","mil"]},{"senal":"Urgencia","peso":2,"descripcion":"Te presionan para que actúes de inmediato.","palabras":["urge"]},{"senal":"SeHacePasarPorFamiliar","peso":2,"descripcion":"Alguien dice ser tu familiar desde un número nuevo.","palabras":["adivina quien soy","cambie de numero"]}],"reglas":[{"nombre":"R2","modalidad":"Falso familiar que pide dinero prestado","explicacion":"Alguien que dice ser tu familiar, desde un número que no conoces, te pide dinero."}],"consejos":["Llama al número que ya tenías guardado de esa persona.","Hazle una pregunta que solo tu familiar sabría responder."],"reporte":"\nPalabras que encontré en el mensaje:\n  PideDeposito: transfer, presta, urge, mil\n  Urgencia: urge\n  SeHacePasarPorFamiliar: adivina quien soy, cambie de numero\n\n------------------ RESULTADO ------------------\nNivel de riesgo: ALTO (puntaje 9)\n\nSeñales de alerta:\n  - El número no lo tienes guardado.\n  - La lada es de otra ciudad o de otro país.\n  - Te piden depositar, transferir, prestar dinero o hacer una recarga.\n  - Te presionan para que actúes de inmediato.\n  - Alguien dice ser tu familiar desde un número nuevo.\n\nTipo de estafa probable:\n  * Falso familiar que pide dinero prestado [R2]\n    Por qué: Alguien que dice ser tu familiar, desde un número que no conoces, te pide dinero.\n\nQué hacer:\n  - Llama al número que ya tenías guardado de esa persona.\n  - Hazle una pregunta que solo tu familiar sabría responder.\n"};
  const hist = [
    { hora: Date.now() - 4 * 60000, origen: 'WhatsApp', quien: '+52 55 1234 5678', texto: EJEMPLOS[0].t, nivel: 'Alto', nivelTexto: 'ALTO', puntaje: 9, desconocido: true, foranea: true, modalidad: 'Falso familiar que pide dinero prestado' },
    { hora: Date.now() - 50 * 60000, origen: 'Llamada', quien: '55 9876 5432', texto: '', nivel: 'Bajo', nivelTexto: 'BAJO', puntaje: 2, desconocido: true, foranea: true, modalidad: '' },
    { hora: Date.now() - 26 * 3600000, origen: 'SMS', quien: '+52 55 4411 1290', texto: EJEMPLOS[1].t, nivel: 'MuyAlto', nivelTexto: 'MUY ALTO', puntaje: 10, desconocido: true, foranea: true, modalidad: 'Premio, apoyo o préstamo falso' },
  ];
  const resp = (id, obj) => setTimeout(() => window.__cb(id, JSON.stringify(obj)), 250);
  return {
    estado: () => JSON.stringify({ llamadas: true, mensajes: true, pantalla: false, contactos: true, avisos: true, lada: '954', auto: false }),
    motor: id => resp(id, { ok: true, motor: 'Haskell', senales: 17, reglas: 10 }),
    analizar: id => resp(id, sobrino),
    probarAviso: id => resp(id, sobrino),
    historial: () => JSON.stringify(hist),
    borrarHistorial: () => {}, activar: () => {}, dictar: () => {}, pegar: () => '', compartir: () => {},
    guardarLada: () => {}, autoPantalla: () => {}, abrirTermux: () => {},
  };
}
}
