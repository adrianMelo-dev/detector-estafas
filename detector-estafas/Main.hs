-- | Programa principal: menú por consola. Aquí está todo lo que hace
--   entrada y salida (IO); la lógica del detector vive en módulos puros.
module Main (main) where

import Control.Monad (filterM, forM_)
import Data.Char (isSpace, toLower)
import Data.List (dropWhileEnd)
import System.IO

import Analizador (detectarConEvidencia, detectarSenales)
import Ejemplos
import Reglas (diagnosticar)
import Reporte (mostrarEvidencia, reporte)
import Senales

main :: IO ()
main = do
  hSetEncoding stdin utf8
  hSetEncoding stdout utf8
  hSetBuffering stdout NoBuffering
  putStrLn "================================================"
  putStrLn "   Detector de estafas por llamada y WhatsApp"
  putStrLn "================================================"
  menu

menu :: IO ()
menu = do
  putStrLn ""
  putStrLn "1) Analizar un mensaje o lo que te dijeron en una llamada"
  putStrLn "2) Contestar un cuestionario sobre la llamada"
  putStrLn "3) Ver los casos de ejemplo"
  putStrLn "4) Salir"
  putStr "Elige una opción: "
  fin <- isEOF
  if fin
    then putStrLn ""
    else do
      opcion <- getLine
      case recortar opcion of
        "1" -> analizarMensaje >> menu
        "2" -> cuestionario >> menu
        "3" -> mostrarEjemplos >> menu
        "4" -> putStrLn "Hasta luego."
        _   -> putStrLn "Opción no válida." >> menu

-- | Opción 1: el usuario pega el texto y contesta dos preguntas de contexto.
analizarMensaje :: IO ()
analizarMensaje = do
  putStrLn ""
  putStrLn "Pega el mensaje o escribe lo que te dijeron."
  putStrLn "Cuando termines, deja una línea vacía y presiona Enter:"
  texto <- leerMensaje
  desconocido <- preguntarSiNo "¿El número es desconocido (no lo tienes guardado)?"
  foraneo <- preguntarSiNo "¿La lada es de otra ciudad o de otro país?"
  let evidencia       = detectarConEvidencia texto
      contextoLlamada = [NumeroDesconocido | desconocido] ++ [LadaForanea | foraneo]
      senales         = map fst evidencia ++ contextoLlamada
  putStr (mostrarEvidencia evidencia)
  putStr (reporte (diagnosticar senales))

-- | Opción 2: una pregunta de sí o no por cada señal.
cuestionario :: IO ()
cuestionario = do
  putStrLn ""
  putStrLn "Contesta sobre la llamada o el mensaje que recibiste."
  senales <- filterM (preguntarSiNo . preguntaDe) todasLasSenales
  putStr (reporte (diagnosticar senales))

-- | Opción 3: corre el detector sobre los casos de Ejemplos.hs.
mostrarEjemplos :: IO ()
mostrarEjemplos =
  forM_ (zip [1 :: Int ..] ejemplos) $ \(i, ej) -> do
    putStrLn ""
    putStrLn ("=== Ejemplo " ++ show i ++ ": " ++ titulo ej ++ " ===")
    putStrLn ("Mensaje: " ++ mensaje ej)
    let senales = detectarSenales (mensaje ej) ++ contexto ej
    putStr (reporte (diagnosticar senales))

-- | Lee líneas hasta encontrar una vacía (o el fin de la entrada).
leerMensaje :: IO String
leerMensaje = do
  fin <- isEOF
  if fin
    then return ""
    else do
      linea <- getLine
      if null (recortar linea)
        then return ""
        else do
          resto <- leerMensaje
          return (linea ++ "\n" ++ resto)

preguntarSiNo :: String -> IO Bool
preguntarSiNo pregunta = do
  putStr (pregunta ++ " (s/n): ")
  fin <- isEOF
  if fin
    then return False
    else do
      respuesta <- getLine
      case map toLower (recortar respuesta) of
        ('s' : _) -> return True
        ('n' : _) -> return False
        _         -> do
          putStrLn "  Contesta con s o n."
          preguntarSiNo pregunta

recortar :: String -> String
recortar = dropWhileEnd isSpace . dropWhile isSpace
