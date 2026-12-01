# Detector de estafas por llamada y WhatsApp (Haskell)

Sistema basado en reglas que revisa un mensaje (o lo que te dijeron en una llamada) y dice qué tan probable es que sea una estafa, de qué tipo y qué hacer. Funciona en consola y tiene tres modos: analizar un texto pegado, contestar un cuestionario de sí o no, y correr los casos de ejemplo. También trae un servidor pequeño (`Servidor.hs`) para que una app de Android le pase el número de una llamada o el texto de un WhatsApp; la decisión la sigue tomando este código en Haskell.

## Archivos

| Archivo | Qué contiene |
|---|---|
| `Senales.hs` | El tipo `Senal` (17 señales de alerta), su descripción, su pregunta y su peso en el puntaje. |
| `Analizador.hs` | Normaliza el texto y lo convierte en señales con palabras clave. Algunas señales solo cuentan si aparecen dos grupos de palabras a la vez (por ejemplo "tu hijo" + "detenido"). |
| `Reglas.hs` | Las 10 reglas, el cálculo del puntaje, el nivel de riesgo y los consejos por tipo de estafa. |
| `Reporte.hs` | Arma el texto del resultado. |
| `Ejemplos.hs` | 12 mensajes de prueba (9 estafas y 3 mensajes normales) con el resultado esperado. |
| `Lada.hs` | Saca la lada de un número de México y decide si es de otra ciudad o de otro país (señal `LadaForanea`). |
| `Api.hs` | Parte pura del servidor: lee el formulario que manda la app, corre el detector y arma la respuesta en JSON. |
| `Main.hs` | Menú por consola. |
| `Servidor.hs` | Servidor HTTP mínimo para la app de Android: atiende una petición por ejecución (con `socat`). |
| `Pruebas.hs` | Corre los ejemplos y compara con lo esperado; también prueba las ladas y la respuesta del servidor. |

## Compilar y ejecutar

En Ubuntu o WSL:

```
sudo apt install ghc
cd detector-estafas
ghc -O -outputdir build Main.hs -o detector
./detector
```

Sin compilar: `runghc Main.hs`

En Windows instala GHC con GHCup (https://www.haskell.org/ghcup/). Antes de correrlo en PowerShell o CMD ejecuta `chcp 65001` para que los acentos se vean bien.

## Pruebas

```
runghc Pruebas.hs
```

Debe terminar con `20 de 20 pruebas pasaron.` (12 ejemplos, 5 de ladas y 3 del servidor).

## Servidor para la app de Android

```
sudo apt install ghc socat
ghc -O -outputdir build-api Servidor.hs -o detector-api
socat TCP-LISTEN:8077,bind=127.0.0.1,reuseaddr,fork EXEC:./detector-api
```

`socat` escucha en el puerto y, por cada conexión, corre `detector-api` con la petición en la entrada estándar. Así el servidor solo usa la base de GHC, sin librerías de red.

Rutas:

- `GET /estado` responde `{"ok":true,"motor":"Haskell",...}`.
- `POST /analizar` recibe un formulario con `texto`, `remitente` (número o "privado"), `guardado` (1 si está en tus contactos) y `milada` (tu lada). Opcionalmente `desconocido` y `foranea` para forzar el contexto.
- `GET /analizar?texto=...` hace lo mismo y sirve para probar desde el navegador.

Ejemplo:

```
curl -d "texto=Hola tia, adivina quien soy, me urge que me prestes 2 mil&remitente=5512345678&guardado=0&milada=954" http://127.0.0.1:8077/analizar
```

La respuesta trae el nivel, el puntaje, las señales con sus palabras, las reglas que se cumplieron, los consejos y el mismo reporte de la consola. En el celular, el servidor corre en Termux (ver `termux/instalar.sh` en el proyecto para el teléfono).

## Cómo funciona

1. `normalizar` pasa el texto a minúsculas, quita acentos y signos.
2. `detectarConEvidencia` busca las palabras clave. Una clave coincide al inicio de una palabra: `"deposit"` encuentra "depositar", "depósito" y "deposítame". Si la clave termina en espacio (`"nip "`), tiene que ser la palabra completa.
3. `diagnosticar` aplica las reglas. Una regla se activa si están todas las señales de `requiere` y al menos una de `algunaDe`.
4. `clasificar` da el nivel: MUY ALTO con 2 reglas o puntaje de 10 o más, ALTO con 1 regla o puntaje de 6 o más, MEDIO desde 3, BAJO de 1 a 2.

Para agregar una regla, añade un `Regla` a la lista `reglas` en `Reglas.hs`. Para que detecte otra frase, agrégala sin acentos a la lista de la señal en `patrones` dentro de `Analizador.hs`. Después agrega un ejemplo en `Ejemplos.hs` y corre las pruebas.

## Conceptos de programación funcional que usa

Tipos algebraicos (`Senal`, `Modalidad`, `NivelRiesgo`), registros (`Regla`, `Diagnostico`, `Ejemplo`), coincidencia de patrones y guardas, listas por comprensión, funciones de orden superior (`map`, `filter`, `all`, `any`, `concatMap`, `filterM`), composición (`map fst . detectarConEvidencia`), aplicación parcial (`filter (contiene t)`), `Maybe` para el resultado esperado de las pruebas, un tipo algebraico recursivo para el JSON (`Json` en `Api.hs`), recursión para decodificar UTF-8 y guardas con patrones, y separación entre funciones puras y la mónada `IO` (solo `Main.hs`, `Servidor.hs` y `Pruebas.hs` leen o escriben; `atender` en el servidor es una función pura).

## Limitaciones

Detecta por palabras clave, así que no entiende sarcasmo ni frases que no estén en sus listas. Un mensaje normal que pide dinero a alguien conocido puede salir como riesgo MEDIO. No sustituye una denuncia: los números sospechosos se reportan al 089.
