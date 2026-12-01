-- | Señales de alerta que pueden aparecer en una llamada o en un mensaje.
--   Cada señal es un hecho independiente; las reglas (módulo Reglas)
--   combinan señales para concluir qué tipo de estafa es.
module Senales
  ( Senal (..)
  , todasLasSenales
  , describirSenal
  , preguntaDe
  , pesoSenal
  ) where

data Senal
  = NumeroDesconocido
  | LadaForanea
  | PideDeposito
  | PideDatosBancarios
  | PideCodigo
  | Urgencia
  | PideSecreto
  | Amenaza
  | FamiliarEnProblemas
  | SeHacePasarPorFamiliar
  | SeHacePasarPorBanco
  | SeHacePasarPorAutoridad
  | PremioOSorteo
  | OfertaTrabajoFacil
  | CobroAnticipado
  | EnlaceSospechoso
  | DeudaDesconocida
  deriving (Show, Eq, Ord, Enum, Bounded)

-- | Todas las señales, en el orden en que están declaradas.
todasLasSenales :: [Senal]
todasLasSenales = [minBound .. maxBound]

-- | Texto que se muestra en el reporte.
describirSenal :: Senal -> String
describirSenal s = case s of
  NumeroDesconocido       -> "El número no lo tienes guardado."
  LadaForanea             -> "La lada es de otra ciudad o de otro país."
  PideDeposito            -> "Te piden depositar, transferir, prestar dinero o hacer una recarga."
  PideDatosBancarios      -> "Te piden NIP, contraseña, número de tarjeta o CVV."
  PideCodigo              -> "Te piden un código que te llegó por SMS o WhatsApp."
  Urgencia                -> "Te presionan para que actúes de inmediato."
  PideSecreto             -> "Te piden no colgar o no avisarle a nadie."
  Amenaza                 -> "Hay amenazas de daño, cárcel, embargo o demanda."
  FamiliarEnProblemas     -> "Dicen que un familiar está detenido, accidentado o secuestrado."
  SeHacePasarPorFamiliar  -> "Alguien dice ser tu familiar desde un número nuevo."
  SeHacePasarPorBanco     -> "Dicen hablar de parte de un banco o de tu cuenta."
  SeHacePasarPorAutoridad -> "Dicen ser policía, fiscalía, SAT o un grupo criminal."
  PremioOSorteo           -> "Te dicen que ganaste un premio o que te aprobaron un apoyo o préstamo."
  OfertaTrabajoFacil      -> "Te ofrecen un trabajo fácil o dinero rápido."
  CobroAnticipado         -> "Tienes que pagar algo antes de recibir lo prometido."
  EnlaceSospechoso        -> "Traen un enlace o te piden instalar una aplicación."
  DeudaDesconocida        -> "Te cobran una deuda que no reconoces."

-- | Pregunta que se hace en el modo cuestionario.
preguntaDe :: Senal -> String
preguntaDe s = case s of
  NumeroDesconocido       -> "¿El número es desconocido (no lo tienes guardado)?"
  LadaForanea             -> "¿La lada es de otra ciudad o de otro país?"
  PideDeposito            -> "¿Te pidieron depositar, transferir, prestar dinero o hacer una recarga?"
  PideDatosBancarios      -> "¿Te pidieron NIP, contraseña, número de tarjeta o CVV?"
  PideCodigo              -> "¿Te pidieron un código que te llegó por SMS o WhatsApp?"
  Urgencia                -> "¿Te presionaron para hacerlo de inmediato?"
  PideSecreto             -> "¿Te pidieron no colgar o no avisarle a nadie?"
  Amenaza                 -> "¿Te amenazaron con daño, cárcel, embargo o demanda?"
  FamiliarEnProblemas     -> "¿Te dijeron que un familiar está detenido, accidentado o secuestrado?"
  SeHacePasarPorFamiliar  -> "¿Alguien dijo ser tu familiar desde un número nuevo?"
  SeHacePasarPorBanco     -> "¿Dijeron hablar de parte de un banco?"
  SeHacePasarPorAutoridad -> "¿Dijeron ser policía, fiscalía, SAT o un grupo criminal?"
  PremioOSorteo           -> "¿Te dijeron que ganaste un premio o que te aprobaron un apoyo o préstamo?"
  OfertaTrabajoFacil      -> "¿Te ofrecieron un trabajo fácil o dinero rápido?"
  CobroAnticipado         -> "¿Tienes que pagar algo antes de recibir lo prometido?"
  EnlaceSospechoso        -> "¿Te mandaron un enlace o te pidieron instalar una aplicación?"
  DeudaDesconocida        -> "¿Te cobran una deuda que no reconoces?"

-- | Qué tanto suma cada señal al puntaje de riesgo.
pesoSenal :: Senal -> Int
pesoSenal s = case s of
  NumeroDesconocido       -> 1
  LadaForanea             -> 1
  PideDeposito            -> 3
  PideDatosBancarios      -> 4
  PideCodigo              -> 4
  Urgencia                -> 2
  PideSecreto             -> 3
  Amenaza                 -> 3
  FamiliarEnProblemas     -> 3
  SeHacePasarPorFamiliar  -> 2
  SeHacePasarPorBanco     -> 2
  SeHacePasarPorAutoridad -> 2
  PremioOSorteo           -> 2
  OfertaTrabajoFacil      -> 2
  CobroAnticipado         -> 3
  EnlaceSospechoso        -> 2
  DeudaDesconocida        -> 2
