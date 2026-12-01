-- | Ladas de México: de qué ciudad o país viene un número.
--   Sirve para decidir la señal LadaForanea a partir del número que llama
--   o del remitente de un mensaje.
module Lada
  ( Lada (..)
  , ladaDe
  , esForanea
  , pareceNumero
  , soloDigitos
  ) where

import Data.Char (isAlpha, isDigit, isSpace)
import Data.List (isPrefixOf)

-- | Lada de un número: nacional (con sus dígitos) o de otro país.
data Lada = Nacional String | Internacional
  deriving (Eq, Show)

soloDigitos :: String -> String
soloDigitos = filter isDigit

-- | Ladas de dos dígitos: Ciudad de México (55 y 56), Guadalajara (33) y Monterrey (81).
--   Las demás son de tres dígitos.
ladasDeDos :: [String]
ladasDeDos = ["55", "56", "33", "81"]

-- | Nothing cuando no se puede saber: número privado, códigos cortos
--   de servicios (como 4040) o un nombre en lugar de número.
ladaDe :: String -> Maybe Lada
ladaDe numero
  | null d                                               = Nothing
  | "+" `isPrefixOf` limpio && not ("52" `isPrefixOf` d) = Just Internacional
  | "0052" `isPrefixOf` d                                = ladaDe (drop 2 d)
  | "00" `isPrefixOf` d                                  = Just Internacional
  | otherwise                                            = nacional (quitarPrefijos d)
  where
    limpio = dropWhile isSpace numero
    d      = soloDigitos limpio
    quitarPrefijos x
      | "52" `isPrefixOf` x && length x >= 12 = quitarUno (drop 2 x)
      | otherwise                             = quitarUno x
    quitarUno x
      | "1" `isPrefixOf` x && length x == 11 = drop 1 x
      | otherwise                            = x
    nacional x
      | length x /= 10             = Nothing
      | take 2 x `elem` ladasDeDos = Just (Nacional (take 2 x))
      | otherwise                  = Just (Nacional (take 3 x))

-- | ¿El número es de otra ciudad o de otro país? Recibe la lada del usuario.
esForanea :: String -> String -> Bool
esForanea miLada numero = case ladaDe numero of
  Nothing            -> False
  Just Internacional -> True
  Just (Nacional l)  -> not (null miLada) && l /= miLada

-- | ¿El remitente es un número (no un contacto guardado con nombre)?
pareceNumero :: String -> Bool
pareceNumero t = not (any isAlpha t) && length (soloDigitos t) >= 7
