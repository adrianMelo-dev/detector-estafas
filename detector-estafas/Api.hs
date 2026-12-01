-- | Parte pura del servidor: lee los datos que manda la app de Android,
--   corre el detector y arma la respuesta en JSON.
--   Toda la decisión (señales, reglas, puntaje y nivel) la toma este código;
--   la app solo junta el número y el texto del mensaje.
module Api
  ( Json (..)
  , mostrarJson
  , leerFormulario
  , analizarPeticion
  , estado
  ) where

import Data.Char (chr, digitToInt, isHexDigit, ord)
import Data.List (intercalate)
import Data.Maybe (fromMaybe)
import Numeric (showHex)

import Analizador (detectarConEvidencia, normalizar)
import Lada
import Reglas
import Reporte (consejos, mostrarEvidencia, reporte)
import Senales

-- | Un JSON pequeño, suficiente para las respuestas del servidor.
data Json
  = JTexto String
  | JNumero Int
  | JBool Bool
  | JLista [Json]
  | JObjeto [(String, Json)]

mostrarJson :: Json -> String
mostrarJson (JTexto s)   = "\"" ++ concatMap escapar s ++ "\""
mostrarJson (JNumero n)  = show n
mostrarJson (JBool b)    = if b then "true" else "false"
mostrarJson (JLista xs)  = "[" ++ intercalate "," (map mostrarJson xs) ++ "]"
mostrarJson (JObjeto ps) =
  "{" ++ intercalate "," [mostrarJson (JTexto k) ++ ":" ++ mostrarJson v | (k, v) <- ps] ++ "}"

-- | Escapa un carácter para JSON. Lo que no es ASCII sale como \uXXXX:
--   así la respuesta es ASCII puro y su tamaño en bytes es su longitud.
escapar :: Char -> String
escapar c
  | c == '"'                  = "\\\""
  | c == '\\'                 = "\\\\"
  | c == '\n'                 = "\\n"
  | c == '\r'                 = "\\r"
  | c == '\t'                 = "\\t"
  | ord c < 32 || ord c > 126 = unicode (ord c)
  | otherwise                 = [c]
  where
    unicode n
      | n > 0xFFFF = unicode (0xD800 + m `div` 0x400) ++ unicode (0xDC00 + m `mod` 0x400)
      | otherwise  = "\\u" ++ replicate (4 - length h) '0' ++ h
      where
        m = n - 0x10000
        h = showHex n ""

-- | Lee un formulario "texto=Hola+t%C3%ADa&guardado=0" como pares clave-valor.
leerFormulario :: String -> [(String, String)]
leerFormulario = map par . filter (not . null) . partir '&'
  where
    par s = let (k, v) = break (== '=') s in (decodificar k, decodificar (drop 1 v))

partir :: Char -> String -> [String]
partir c s = case break (== c) s of
  (a, [])        -> [a]
  (a, _ : resto) -> a : partir c resto

-- | Quita el + y el %XX del formulario y junta los bytes UTF-8 en texto.
decodificar :: String -> String
decodificar = utf8 . bytes
  where
    bytes :: String -> [Int]
    bytes ('+' : r) = 32 : bytes r
    bytes ('%' : a : b : r)
      | isHexDigit a && isHexDigit b = (digitToInt a * 16 + digitToInt b) : bytes r
    bytes (x : r) = ord x : bytes r
    bytes [] = []

-- | Decodifica una lista de bytes UTF-8.
utf8 :: [Int] -> String
utf8 [] = []
utf8 (a : r)
  | a < 0x80 = chr a : utf8 r
  | a >= 0xC0 && a < 0xE0, (b : r2) <- r =
      seguro ((a - 0xC0) * 64 + (b - 0x80)) : utf8 r2
  | a >= 0xE0 && a < 0xF0, (b : c : r3) <- r =
      seguro ((a - 0xE0) * 4096 + (b - 0x80) * 64 + (c - 0x80)) : utf8 r3
  | a >= 0xF0 && a < 0xF5, (b : c : d : r4) <- r =
      seguro ((a - 0xF0) * 262144 + (b - 0x80) * 4096 + (c - 0x80) * 64 + (d - 0x80)) : utf8 r4
  | otherwise = '\xFFFD' : utf8 r
  where
    seguro n
      | n >= 0 && n <= 0x10FFFF = chr n
      | otherwise               = '\xFFFD'

-- | Corre el detector con los datos de la app.
--   Campos que entiende:
--     texto       el mensaje o lo que te dijeron
--     remitente   número que llama o que manda el mensaje ("privado" si está oculto)
--     guardado    "1" si la app encontró el número en tus contactos
--     milada      tu lada, para saber si el número es foráneo
--     desconocido, foranea   opcionales: "1" o "0" para forzar el contexto
analizarPeticion :: [(String, String)] -> Json
analizarPeticion params = JObjeto
  [ ("motor", JTexto "Haskell")
  , ("nivel", JTexto (show (nivel d)))
  , ("nivelTexto", JTexto (textoNivel (nivel d)))
  , ("puntaje", JNumero (puntaje d))
  , ("desconocido", JBool desconocido)
  , ("foranea", JBool foranea)
  , ("lada", JTexto lada)
  , ("normalizado", JTexto (unwords (words (normalizar texto))))
  , ("senales", JLista (map senalJson (senalesDetectadas d)))
  , ("reglas", JLista (map reglaJson (reglasActivadas d)))
  , ("consejos", JLista (map JTexto (consejos d)))
  , ("reporte", JTexto (mostrarEvidencia evidencia ++ reporte d))
  ]
  where
    valor k     = fromMaybe "" (lookup k params)
    texto       = valor "texto"
    remitente   = valor "remitente"
    guardado    = valor "guardado" == "1"
    miLada      = valor "milada"
    desconocido = case lookup "desconocido" params of
      Just v  -> v == "1"
      Nothing -> not guardado && (remitente == "privado" || pareceNumero remitente)
    foranea = case lookup "foranea" params of
      Just v  -> v == "1"
      Nothing -> desconocido && esForanea miLada remitente
    lada = case ladaDe remitente of
      Just (Nacional l)  -> l
      Just Internacional -> "otro país"
      Nothing            -> ""
    evidencia = detectarConEvidencia texto
    contexto  = [NumeroDesconocido | desconocido] ++ [LadaForanea | foranea]
    d         = diagnosticar (map fst evidencia ++ contexto)
    senalJson s = JObjeto
      [ ("senal", JTexto (show s))
      , ("peso", JNumero (pesoSenal s))
      , ("descripcion", JTexto (describirSenal s))
      , ("palabras", JLista (map (JTexto . unwords . words) (fromMaybe [] (lookup s evidencia))))
      ]
    reglaJson r = JObjeto
      [ ("nombre", JTexto (nombreRegla r))
      , ("modalidad", JTexto (describirModalidad (concluye r)))
      , ("explicacion", JTexto (explicacion r))
      ]

-- | Respuesta de /estado: sirve para que la app sepa si el servidor está prendido.
estado :: Json
estado = JObjeto
  [ ("ok", JBool True)
  , ("motor", JTexto "Haskell")
  , ("senales", JNumero (length todasLasSenales))
  , ("reglas", JNumero (length reglas))
  ]
