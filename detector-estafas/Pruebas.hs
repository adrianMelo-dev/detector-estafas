-- | Pruebas automáticas: corre el detector sobre cada ejemplo y compara
--   con el nivel y la modalidad esperados. También prueba las ladas y la
--   respuesta del servidor que usa la app de Android.
--   Uso: runghc Pruebas.hs
module Main (main) where

import Control.Monad (forM, unless)
import Data.List (isInfixOf)
import System.Exit (exitFailure)
import System.IO

import Analizador (detectarSenales)
import Api (analizarPeticion, leerFormulario, mostrarJson)
import Ejemplos
import Lada
import Reglas

main :: IO ()
main = do
  hSetEncoding stdout utf8
  resultados <- forM ejemplos probar
  extras <- forM pruebasExtra probarExtra
  let todos   = resultados ++ extras
      total   = length todos
      pasaron = length (filter id todos)
  putStrLn ""
  putStrLn (show pasaron ++ " de " ++ show total ++ " pruebas pasaron.")
  unless (pasaron == total) exitFailure

probar :: Ejemplo -> IO Bool
probar ej = do
  let d  = diagnosticar (detectarSenales (mensaje ej) ++ contexto ej)
      ok = nivel d == nivelEsperado ej
             && cumpleModalidad (modalidadEsperada ej) (modalidades d)
  putStrLn ((if ok then "[OK]    " else "[FALLA] ") ++ titulo ej)
  unless ok $
    putStrLn ("        obtuve " ++ show (nivel d) ++ " " ++ show (modalidades d)
              ++ ", esperaba " ++ show (nivelEsperado ej) ++ " " ++ show (modalidadEsperada ej))
  return ok

cumpleModalidad :: Maybe Modalidad -> [Modalidad] -> Bool
cumpleModalidad Nothing  ms = null ms
cumpleModalidad (Just m) ms = m `elem` ms

probarExtra :: (String, Bool) -> IO Bool
probarExtra (nombre, ok) = do
  putStrLn ((if ok then "[OK]    " else "[FALLA] ") ++ nombre)
  return ok

-- | Ladas y servidor (Lada.hs y Api.hs).
pruebasExtra :: [(String, Bool)]
pruebasExtra =
  [ ("Lada de un celular de la CDMX", ladaDe "+52 1 55 1234 5678" == Just (Nacional "55"))
  , ("Lada de Pinotepa", ladaDe "954 123 4567" == Just (Nacional "954"))
  , ("Número de otro país", ladaDe "+1 305 555 0101" == Just Internacional)
  , ("Código corto sin lada", ladaDe "4040" == Nothing)
  , ("Lada foránea", esForanea "954" "5512345678" && not (esForanea "954" "9541234567"))
  , ("Formulario con acentos", lookup "texto" (leerFormulario "texto=Hola+t%C3%ADa&guardado=0") == Just "Hola tía")
  , ("Servidor: falso sobrino desde la CDMX", "\"nivel\":\"Alto\"" `isInfixOf` sobrino && "\"puntaje\":9" `isInfixOf` sobrino)
  , ("Servidor: un contacto con nombre no es desconocido", "\"desconocido\":false" `isInfixOf` contacto)
  ]
  where
    textoSobrino = case [mensaje e | e <- ejemplos, modalidadEsperada e == Just FalsoFamiliar] of
      (m : _) -> m
      []      -> ""
    sobrino  = mostrarJson (analizarPeticion
      [("texto", textoSobrino), ("remitente", "+52 55 1234 5678"), ("guardado", "0"), ("milada", "954")])
    contacto = mostrarJson (analizarPeticion
      [("texto", "Hola, nos vemos al rato"), ("remitente", "Mamá"), ("guardado", "0"), ("milada", "954")])
