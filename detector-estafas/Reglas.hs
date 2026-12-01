-- | Base de reglas del detector. Cada regla dice: si están presentes TODAS
--   las señales de 'requiere' y AL MENOS UNA de 'algunaDe', entonces se
--   concluye una modalidad de estafa. Con las señales y las reglas activadas
--   se calcula un puntaje y un nivel de riesgo.
module Reglas
  ( Modalidad (..)
  , NivelRiesgo (..)
  , Regla (..)
  , Diagnostico (..)
  , reglas
  , seCumple
  , diagnosticar
  , clasificar
  , modalidades
  , describirModalidad
  , consejosPara
  , textoNivel
  ) where

import Data.List (nub, sort)
import Senales

data Modalidad
  = ExtorsionConFamiliar
  | FalsoFamiliar
  | SuplantacionBancaria
  | RoboDeCuenta
  | PremioFalso
  | EmpleoFalso
  | FalsaAutoridad
  | CobranzaFalsa
  | Phishing
  | Extorsion
  deriving (Show, Eq, Ord, Enum, Bounded)

data NivelRiesgo = SinSenales | Bajo | Medio | Alto | MuyAlto
  deriving (Show, Eq, Ord, Enum, Bounded)

data Regla = Regla
  { nombreRegla :: String
  , requiere    :: [Senal]   -- todas deben estar presentes
  , algunaDe    :: [Senal]   -- al menos una (si está vacía no se exige nada)
  , concluye    :: Modalidad
  , explicacion :: String
  }

data Diagnostico = Diagnostico
  { senalesDetectadas :: [Senal]
  , reglasActivadas   :: [Regla]
  , puntaje           :: Int
  , nivel             :: NivelRiesgo
  }

reglas :: [Regla]
reglas =
  [ Regla "R1" [FamiliarEnProblemas] [PideDeposito, Amenaza, PideSecreto, Urgencia]
      ExtorsionConFamiliar
      "Dicen que un familiar está en problemas y a la vez piden dinero, presionan o piden silencio."
  , Regla "R2" [SeHacePasarPorFamiliar, PideDeposito] []
      FalsoFamiliar
      "Alguien que dice ser tu familiar, desde un número que no conoces, te pide dinero."
  , Regla "R3" [SeHacePasarPorBanco] [PideDatosBancarios, PideCodigo, EnlaceSospechoso]
      SuplantacionBancaria
      "Un banco nunca te pide NIP, contraseñas ni códigos por llamada, mensaje o enlace."
  , Regla "R4" [PideCodigo] []
      RoboDeCuenta
      "El código que te llega por SMS sirve para entrar a tu cuenta. Quien te lo pide quiere quedarse con ella."
  , Regla "R5" [PremioOSorteo] [CobroAnticipado, PideDeposito, PideDatosBancarios, EnlaceSospechoso]
      PremioFalso
      "Te avisan de un premio o apoyo, pero tienes que pagar, dar datos o entrar a un enlace para recibirlo."
  , Regla "R6" [OfertaTrabajoFacil] [CobroAnticipado, PideDeposito, PideDatosBancarios, EnlaceSospechoso]
      EmpleoFalso
      "Un trabajo real no te cobra por entrar ni te pide datos bancarios para empezar."
  , Regla "R7" [SeHacePasarPorAutoridad] [Amenaza, PideDeposito, Urgencia, PideSecreto]
      FalsaAutoridad
      "Una autoridad real no cobra multas ni arregla problemas por teléfono o WhatsApp."
  , Regla "R8" [DeudaDesconocida] [Amenaza, PideDeposito, Urgencia]
      CobranzaFalsa
      "Te cobran una deuda que no reconoces y te presionan para pagar."
  , Regla "R9" [EnlaceSospechoso] [PideDatosBancarios, Urgencia, PremioOSorteo, SeHacePasarPorBanco]
      Phishing
      "El enlace viene acompañado de prisa, premios o datos bancarios. Es la forma típica de robar información."
  , Regla "R10" [Amenaza, PideDeposito] []
      Extorsion
      "Te amenazan y te piden dinero para que no pase nada."
  ]

-- | ¿Se cumple la regla con estas señales?
seCumple :: [Senal] -> Regla -> Bool
seCumple senales regla =
  all presente (requiere regla)
    && (null (algunaDe regla) || any presente (algunaDe regla))
  where
    presente s = s `elem` senales

-- | Aplica todas las reglas a una lista de señales.
diagnosticar :: [Senal] -> Diagnostico
diagnosticar senales = Diagnostico unicas activas total (clasificar total (length activas))
  where
    unicas  = sort (nub senales)
    activas = filter (seCumple unicas) reglas
    total   = sum (map pesoSenal unicas)

-- | Nivel de riesgo según el puntaje y cuántas reglas se activaron.
clasificar :: Int -> Int -> NivelRiesgo
clasificar total numReglas
  | total == 0                    = SinSenales
  | numReglas >= 2 || total >= 10 = MuyAlto
  | numReglas == 1 || total >= 6  = Alto
  | total >= 3                    = Medio
  | otherwise                     = Bajo

modalidades :: Diagnostico -> [Modalidad]
modalidades = nub . map concluye . reglasActivadas

describirModalidad :: Modalidad -> String
describirModalidad m = case m of
  ExtorsionConFamiliar -> "Extorsión con un familiar \"en problemas\" (detenido, accidentado o secuestrado)"
  FalsoFamiliar        -> "Falso familiar que pide dinero prestado"
  SuplantacionBancaria -> "Suplantación de un banco"
  RoboDeCuenta         -> "Robo de cuenta de WhatsApp o del banco"
  PremioFalso          -> "Premio, apoyo o préstamo falso"
  EmpleoFalso          -> "Oferta de trabajo falsa"
  FalsaAutoridad       -> "Falsa autoridad o falso grupo criminal"
  CobranzaFalsa        -> "Cobranza falsa"
  Phishing             -> "Enlace para robar datos (phishing)"
  Extorsion            -> "Extorsión"

consejosPara :: Modalidad -> [String]
consejosPara m = case m of
  ExtorsionConFamiliar ->
    [ "Cuelga y llama tú directamente a tu familiar o a alguien que esté con él."
    , "No deposites aunque te pidan no colgar."
    , "Reporta el número al 089 (denuncia anónima)."
    ]
  FalsoFamiliar ->
    [ "Llama al número que ya tenías guardado de esa persona."
    , "Hazle una pregunta que solo tu familiar sabría responder."
    ]
  SuplantacionBancaria ->
    [ "Cuelga y llama al número que viene atrás de tu tarjeta."
    , "No compartas NIP, contraseñas ni códigos con nadie."
    ]
  RoboDeCuenta ->
    [ "No compartas el código con nadie, aunque sea un conocido."
    , "Activa la verificación en dos pasos de WhatsApp."
    ]
  PremioFalso ->
    [ "Si no participaste en un sorteo, no ganaste nada."
    , "Nunca pagues para recibir un premio o un apoyo."
    ]
  EmpleoFalso ->
    [ "No pagues inscripciones ni kits para empezar a trabajar."
    , "Busca la empresa por tu cuenta y verifica que exista."
    ]
  FalsaAutoridad ->
    [ "Cuelga. Las autoridades no cobran ni negocian por teléfono."
    , "Reporta el número al 089."
    ]
  CobranzaFalsa ->
    [ "Pide el nombre del despacho y verifica la deuda directamente con la institución."
    , "Revisa tu reporte del Buró de Crédito para ver si la deuda existe."
    ]
  Phishing ->
    [ "No abras el enlace. Entra a la página o app oficial escribiendo tú la dirección."
    , "Si ya pusiste datos, cambia tus contraseñas y avisa a tu banco."
    ]
  Extorsion ->
    [ "No negocies ni deposites. Cuelga y bloquea el número."
    , "Reporta al 089, o al 911 si sientes un riesgo inmediato."
    ]

textoNivel :: NivelRiesgo -> String
textoNivel n = case n of
  SinSenales -> "SIN SEÑALES DE ESTAFA"
  Bajo       -> "BAJO"
  Medio      -> "MEDIO"
  Alto       -> "ALTO"
  MuyAlto    -> "MUY ALTO"
