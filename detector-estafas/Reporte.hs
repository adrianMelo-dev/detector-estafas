-- | Formato de salida. Todo es puro: recibe datos y regresa texto.
module Reporte
  ( reporte
  , mostrarEvidencia
  , consejos
  ) where

import Data.List (intercalate, nub)
import Reglas
import Senales

reporte :: Diagnostico -> String
reporte d = unlines (encabezado ++ seccionSenales ++ seccionModalidades ++ seccionConsejos)
  where
    encabezado =
      [ ""
      , "------------------ RESULTADO ------------------"
      , "Nivel de riesgo: " ++ textoNivel (nivel d) ++ " (puntaje " ++ show (puntaje d) ++ ")"
      ]
    seccionSenales
      | null (senalesDetectadas d) = ["", "No encontré señales de alerta."]
      | otherwise =
          "" : "Señales de alerta:" : map (\s -> "  - " ++ describirSenal s) (senalesDetectadas d)
    seccionModalidades
      | null (reglasActivadas d) = []
      | otherwise = "" : "Tipo de estafa probable:" : concatMap explicarRegla (reglasActivadas d)
    seccionConsejos = "" : "Qué hacer:" : map ("  - " ++) (consejos d)

explicarRegla :: Regla -> [String]
explicarRegla r =
  [ "  * " ++ describirModalidad (concluye r) ++ " [" ++ nombreRegla r ++ "]"
  , "    Por qué: " ++ explicacion r
  ]

consejos :: Diagnostico -> [String]
consejos d
  | null ms   = consejoGeneral (nivel d)
  | otherwise = nub (concatMap consejosPara ms)
  where
    ms = modalidades d

consejoGeneral :: NivelRiesgo -> [String]
consejoGeneral n = case n of
  SinSenales -> ["No veo nada raro. Si más adelante te piden dinero o datos, vuelve a revisar."]
  Bajo       -> ["Parece normal. Si es un número desconocido, confirma quién es antes de dar información."]
  Medio      -> ["Hay señales raras. No des dinero ni datos hasta confirmar por otro medio con quién hablas."]
  _          -> ["Hay varias señales de estafa. No deposites ni compartas datos. Cuelga y verifica por tu cuenta."]

-- | Muestra qué palabras del mensaje activaron cada señal.
mostrarEvidencia :: [(Senal, [String])] -> String
mostrarEvidencia [] = "\nNo encontré palabras sospechosas en el texto.\n"
mostrarEvidencia evidencia =
  unlines ("" : "Palabras que encontré en el mensaje:" : map linea evidencia)
  where
    linea (s, claves) = "  " ++ show s ++ ": " ++ intercalate ", " (map recortar claves)
    recortar = unwords . words
