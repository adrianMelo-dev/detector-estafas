-- | Convierte el texto de un mensaje (o de lo que te dijeron en una llamada)
--   en una lista de señales de alerta.
--
--   El texto se normaliza (minúsculas, sin acentos ni signos) y luego se
--   buscan palabras clave. Una clave coincide cuando aparece al inicio de una
--   palabra: "deposit" encuentra "depositar", "deposito" y "depositame".
--   Si la clave termina en espacio ("nip "), tiene que ser la palabra completa.
module Analizador
  ( normalizar
  , detectarConEvidencia
  , detectarSenales
  , patrones
  , compuestas
  ) where

import Data.Char (isAlphaNum, toLower)
import Data.List (isInfixOf, nub)
import Senales

-- | Minúsculas, sin acentos, sin signos y con un espacio al inicio y al final.
normalizar :: String -> String
normalizar texto = " " ++ unwords (words (map limpiar texto)) ++ " "
  where
    limpiar c
      | isAlphaNum c' = c'
      | otherwise     = ' '
      where
        c' = quitarAcento (toLower c)

quitarAcento :: Char -> Char
quitarAcento c = case c of
  'á' -> 'a'
  'é' -> 'e'
  'í' -> 'i'
  'ó' -> 'o'
  'ú' -> 'u'
  'ü' -> 'u'
  'ñ' -> 'n'
  _   -> c

-- | ¿La clave aparece al inicio de alguna palabra del texto normalizado?
contiene :: String -> String -> Bool
contiene texto clave = (' ' : clave) `isInfixOf` texto

-- | Señales que se detectan con una sola lista de palabras clave.
--   Las claves se escriben ya normalizadas (sin acentos y con n en lugar de ñ).
patrones :: [(Senal, [String])]
patrones =
  [ (PideDeposito,
      [ "deposit", "transfer", "oxxo", "recarga", "spei", "clabe"
      , "numero de cuenta", "western union", "tarjeta de regalo" ])
  , (PideDatosBancarios,
      [ "nip ", "contrasena", "password", "cvv", "codigo de seguridad"
      , "numero de tarjeta", "numero de tu tarjeta", "datos de tu tarjeta"
      , "datos de tarjeta", "datos de la tarjeta", "datos bancarios"
      , "fecha de vencimiento", "token", "clave de acceso", "clave dinamica"
      , "16 digitos" ])
  , (PideCodigo,
      [ "codigo de verificacion", "codigo que te llego", "codigo que te va a llegar"
      , "codigo que te envie", "codigo que te mande", "codigo que te enviamos"
      , "codigo de 6", "codigo de seis", "pasame el codigo", "pasar el codigo"
      , "me pasas el codigo", "dame el codigo", "regalame el codigo"
      , "mandame el codigo", "reenviame el codigo", "dictame el codigo"
      , "te llego un codigo", "te va a llegar un codigo", "codigo por sms"
      , "codigo de whatsapp", "codigo por mensaje" ])
  , (Urgencia,
      [ "urgente", "urge ", "ahorita", "de inmediato", "inmediatamente", "rapido"
      , "en este momento", "ya mismo", "lo antes posible", "no hay tiempo"
      , "solo tienes", "ultimo aviso", "hoy mismo", "en menos de"
      , "proximos minutos", "cuanto antes", "apurate", "apurale" ])
  , (PideSecreto,
      [ "no cuelgue", "sin colgar", "no corte", "no le diga", "no digas nada"
      , "no diga nada", "no avise", "no le avise", "no le cuente"
      , "no hable con", "no hables con", "no le comente", "es un secreto"
      , "entre nosotros", "que nadie se entere", "no llames a", "no llame a"
      , "si avisas", "si avisa ", "si le dices", "si cuelgas" ])
  , (Amenaza,
      [ "matar", "matamos", "lastim", "levantamos", "secuestr", "sabemos donde"
      , "vigilando", "vigilad", "consecuencias", "embarg", "orden de aprehension"
      , "orden de arresto", "carcel", "demanda", "boletinad", "te vas a arrepentir"
      , "lo vas a lamentar", "te va a ir mal", "le va a pasar algo", "le pase algo"
      , "le puede pasar", "te puede pasar" ])
  , (SeHacePasarPorFamiliar,
      [ "soy tu sobrino", "soy tu sobrina", "soy tu hijo", "soy tu hija"
      , "soy tu primo", "soy tu prima", "soy tu nieto", "soy tu nieta"
      , "soy tu tio", "soy tu tia", "soy tu ahijado", "soy tu ahijada"
      , "adivina quien soy", "a que no sabes quien", "no me reconoces"
      , "ya no me conoces", "cambie de numero", "cambie de cel", "mi nuevo numero"
      , "este es mi nuevo", "guarda este numero", "guarda mi numero"
      , "ya no uses el otro", "se me perdio el cel", "me robaron el cel"
      , "se me descompuso el cel" ])
  , (SeHacePasarPorBanco,
      [ "banco", "bbva", "banorte", "santander", "banamex", "hsbc", "scotiabank"
      , "inbursa", "nu ", "mercado pago", "tu tarjeta ha sido", "tu tarjeta fue"
      , "tu cuenta ha sido", "tu cuenta fue", "cuenta bloqueada", "cuenta suspendida"
      , "tarjeta bloqueada", "no reconocid", "area de seguridad"
      , "departamento de fraudes", "ejecutivo" ])
  , (SeHacePasarPorAutoridad,
      [ "policia", "fiscalia", "ministerio publico", "agente", "guardia nacional"
      , "sat ", "hacienda", "juzgado", "comandante", "cartel", "la mana "
      , "grupo armado", "condusef", "profeco", "autoridades" ])
  , (PremioOSorteo,
      [ "ganaste", "ganador", "has ganado", "premio", "sorteo", "rifa"
      , "seleccionad", "beneficiari", "reclama tu", "reclamar tu"
      , "apoyo economico", "prestamo aprobado", "credito aprobado"
      , "preaprobado", "pre aprobado" ])
  , (OfertaTrabajoFacil,
      [ "trabajo desde casa", "empleo desde casa", "trabaja desde casa"
      , "trabajar desde casa", "ganar dinero", "gana dinero", "gana hasta"
      , "ganaras", "ingresos extra", "dinero extra", "sin experiencia", "like"
      , "calificar productos", "solo con tu celular", "vacante", "oferta de empleo"
      , "oferta de trabajo", "reclutador", "recursos humanos", "medio tiempo" ])
  , (CobroAnticipado,
      [ "para liberar", "para recibir", "para reclamar", "para cobrar"
      , "gastos de envio", "costo de envio", "pago de envio", "comision"
      , "cuota de", "inscripcion", "anticipo", "impuesto", "pagar primero"
      , "primero debes", "primero tienes que", "deposito de garantia"
      , "para activar", "costo del tramite", "pago del tramite", "kit de inicio"
      , "pago unico" ])
  , (EnlaceSospechoso,
      [ "http", "www ", "bit ly", "tinyurl", "clic", "link", "enlace"
      , "descarga la app", "descarga la aplicacion", "instala la app"
      , "instala la aplicacion", "apk " ])
  , (DeudaDesconocida,
      [ "adeudo", "deuda", "saldo vencido", "pago vencido", "pagos vencidos"
      , "cobranza", "despacho", "abogado", "atraso", "liquid", "credito vencido"
      , "nos debes", "le debe", "debes pagar" ])
  ]

-- | Señales que solo cuentan cuando aparecen palabras de dos grupos a la vez.
--   "tu hijo" solo no es sospechoso, "detenido" solo tampoco; juntos sí.
compuestas :: [(Senal, [String], [String])]
compuestas =
  [ (FamiliarEnProblemas, familiares, problemas)
  , (PideDeposito, verbosDinero, palabrasDinero)
  ]

familiares :: [String]
familiares =
  [ "tu hijo", "tu hija", "tus hijos", "tu esposo", "tu esposa", "tu mama"
  , "tu papa", "tu familiar", "tu hermano", "tu hermana", "tu nieto", "tu nieta"
  , "tu sobrino", "tu sobrina", "tu primo", "tu prima", "tu tio", "tu tia"
  , "tu pareja", "tu novio", "tu novia", "su hijo", "su hija", "sus hijos"
  , "su esposo", "su esposa", "su familiar", "su nieto", "su nieta", "su mama"
  , "su papa", "su hermano", "su hermana" ]

problemas :: [String]
problemas =
  [ "detenid", "arrestad", "accidente", "hospital", "secuestr", "lo tenemos"
  , "la tenemos", "los tenemos", "lo agarramos", "la agarramos"
  , "esta en problemas", "se metio en problemas", "atropell", "choco "
  , "chocaron", "lo levantaron", "la levantaron", "ministerio publico"
  , "separos", "fianza", "lo llevaron", "la llevaron", "esta grave" ]

verbosDinero :: [String]
verbosDinero =
  [ "presta", "manda", "envia", "pasame", "necesit", "urge", "regalame"
  , "deposita", "ocupo" ]

palabrasDinero :: [String]
palabrasDinero =
  [ "dinero", "lana", "pesos", "mil ", "varo", "efectivo", "saldo" ]

-- | Señales encontradas junto con las palabras que las activaron.
detectarConEvidencia :: String -> [(Senal, [String])]
detectarConEvidencia mensaje = juntar (filter (not . null . snd) (simples ++ dobles))
  where
    t = normalizar mensaje
    coincidencias = filter (contiene t)
    simples =
      [ (senal, coincidencias claves) | (senal, claves) <- patrones ]
    dobles =
      [ (senal, ambas (coincidencias grupoA) (coincidencias grupoB))
      | (senal, grupoA, grupoB) <- compuestas ]
    ambas xs ys
      | null xs || null ys = []
      | otherwise          = xs ++ ys

-- | Une la evidencia de una misma señal que vino de varias fuentes.
juntar :: [(Senal, [String])] -> [(Senal, [String])]
juntar pares =
  [ (s, concat [ ev | (s', ev) <- pares, s' == s ])
  | s <- nub (map fst pares) ]

-- | Solo las señales, sin la evidencia.
detectarSenales :: String -> [Senal]
detectarSenales = map fst . detectarConEvidencia
