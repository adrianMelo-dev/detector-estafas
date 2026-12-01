-- | Servidor HTTP mínimo para la app de Android.
--
--   Atiende una petición por ejecución: lee la petición por la entrada
--   estándar y escribe la respuesta en la salida estándar. En el celular,
--   socat escucha en 127.0.0.1:8077 y corre este programa por cada conexión:
--
--     socat TCP-LISTEN:8077,bind=127.0.0.1,reuseaddr,fork EXEC:./detector-api
--
--   Así no hace falta ninguna librería de red: solo la base de GHC.
--
--   Rutas:
--     GET  /estado              {"ok":true,"motor":"Haskell",...}
--     POST /analizar            formulario texto=...&remitente=...&guardado=...&milada=...
--     GET  /analizar?texto=...  lo mismo, para probar desde el navegador
--
--   Compilar:  ghc -O -outputdir build-api Servidor.hs -o detector-api
module Main (main) where

import Data.Char (isSpace, toLower)
import System.IO

import Api

main :: IO ()
main = do
  hSetBinaryMode stdin True
  hSetBinaryMode stdout True
  hSetBuffering stdout (BlockBuffering Nothing)
  primera <- leerLinea
  if null primera
    then return ()
    else do
      cabeceras <- leerCabeceras
      let largo = maybe 0 leerNumero (lookup "content-length" cabeceras)
      cuerpo <- leerN (min largo 100000)
      let (metodo, destino) = case words primera of
            (m : r : _) -> (m, r)
            _           -> ("", "")
          (ruta, consulta) = break (== '?') destino
      responder (atender metodo ruta (drop 1 consulta) cuerpo)
      hFlush stdout

-- | Decide la respuesta: (estado HTTP, cuerpo JSON). Es una función pura.
atender :: String -> String -> String -> String -> (String, String)
atender "OPTIONS" _ _ _ = ("204 No Content", "")
atender "GET" "/" _ _ = ("200 OK", mostrarJson estado)
atender "GET" "/estado" _ _ = ("200 OK", mostrarJson estado)
atender "GET" "/analizar" consulta _ = ("200 OK", mostrarJson (analizarPeticion (leerFormulario consulta)))
atender "POST" "/analizar" _ cuerpo = ("200 OK", mostrarJson (analizarPeticion (leerFormulario cuerpo)))
atender _ _ _ _ = ("404 Not Found", mostrarJson (JObjeto [("error", JTexto "ruta no encontrada")]))

responder :: (String, String) -> IO ()
responder (estadoHttp, cuerpo) = putStr (concatMap (++ "\r\n") cabeceras ++ cuerpo)
  where
    cabeceras =
      [ "HTTP/1.1 " ++ estadoHttp
      , "Content-Type: application/json"
      , "Content-Length: " ++ show (length cuerpo)
      , "Access-Control-Allow-Origin: *"
      , "Access-Control-Allow-Methods: GET, POST, OPTIONS"
      , "Access-Control-Allow-Headers: Content-Type"
      , "Connection: close"
      , ""
      ]

leerLinea :: IO String
leerLinea = do
  fin <- isEOF
  if fin then return "" else fmap (filter (/= '\r')) getLine

leerCabeceras :: IO [(String, String)]
leerCabeceras = do
  linea <- leerLinea
  if null linea
    then return []
    else do
      resto <- leerCabeceras
      let (k, v) = break (== ':') linea
      return ((map toLower k, dropWhile isSpace (drop 1 v)) : resto)

leerNumero :: String -> Int
leerNumero s = case reads s of
  [(n, _)] | n > 0 -> n
  _                -> 0

-- | Lee exactamente n caracteres (bytes, porque la entrada está en modo binario).
leerN :: Int -> IO String
leerN n
  | n <= 0    = return ""
  | otherwise = do
      fin <- isEOF
      if fin
        then return ""
        else do
          c <- getChar
          resto <- leerN (n - 1)
          return (c : resto)
