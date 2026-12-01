-- | Casos de prueba con mensajes típicos de estafa y mensajes normales.
--   Main los muestra en la opción 3 y Pruebas.hs los usa para verificar
--   que el detector dé el resultado esperado.
module Ejemplos
  ( Ejemplo (..)
  , ejemplos
  ) where

import Reglas (Modalidad (..), NivelRiesgo (..))
import Senales (Senal (..))

data Ejemplo = Ejemplo
  { titulo            :: String
  , mensaje           :: String
  , contexto          :: [Senal]          -- lo que no viene en el texto (número, lada)
  , nivelEsperado     :: NivelRiesgo
  , modalidadEsperada :: Maybe Modalidad  -- Nothing: no debe activarse ninguna regla
  }

ejemplos :: [Ejemplo]
ejemplos =
  [ Ejemplo
      "Falso comandante con un familiar detenido"
      "Bueno, señora, habla el comandante Ramírez. Tenemos detenido a su hijo por un accidente. Necesita depositar 15 mil pesos en el OXXO de inmediato para que no lo pasen al ministerio público. No cuelgue y no le diga a nadie."
      [NumeroDesconocido, LadaForanea]
      MuyAlto
      (Just ExtorsionConFamiliar)
  , Ejemplo
      "Falso sobrino que cambió de número"
      "Hola tía, adivina quién soy. Cambié de número, guarda este. Oye, me urge un favor, ¿me prestas 2 mil? Te los regreso el lunes, te paso la cuenta para la transferencia."
      [NumeroDesconocido]
      Alto
      (Just FalsoFamiliar)
  , Ejemplo
      "SMS falso del banco"
      "BBVA: Detectamos un cargo no reconocido por $8,450 en tu tarjeta. Si no lo reconoces, ingresa a http://bbva-seguridad.mx-verif.com y confirma tus datos de tarjeta y NIP para cancelarlo."
      [NumeroDesconocido]
      MuyAlto
      (Just SuplantacionBancaria)
  , Ejemplo
      "Robo de cuenta de WhatsApp"
      "Hola, te envié un código de 6 dígitos por error a tu número, ¿me lo puedes pasar porfa? Es para entrar a un grupo de la escuela."
      [NumeroDesconocido]
      Alto
      (Just RoboDeCuenta)
  , Ejemplo
      "Premio falso con gastos de envío"
      "¡FELICIDADES! Su número fue el GANADOR de una moto en el MEGA SORTEO. Para liberar su premio deposite $1,200 de gastos de envío en OXXO."
      [NumeroDesconocido, LadaForanea]
      MuyAlto
      (Just PremioFalso)
  , Ejemplo
      "Apoyo de gobierno falso con enlace"
      "Programa Bienestar: eres beneficiario de un apoyo económico de $5,000. Regístrate en bit.ly/apoyo-bienestar para recibir tu pago."
      [NumeroDesconocido]
      MuyAlto
      (Just PremioFalso)
  , Ejemplo
      "Trabajo falso de dar likes"
      "Vacante de medio tiempo: gana hasta $3,000 diarios dando like a videos desde tu celular, sin experiencia. Solo paga tu inscripción de $500 y te enviamos tu kit de inicio. Regístrate en el link."
      [NumeroDesconocido]
      Alto
      (Just EmpleoFalso)
  , Ejemplo
      "Amenaza de un supuesto cártel"
      "Somos del cártel, ya sabemos dónde vives y te tenemos vigilado. Si no depositas 20 mil hoy mismo vas a tener consecuencias. No llames a la policía."
      [NumeroDesconocido, LadaForanea]
      MuyAlto
      (Just FalsaAutoridad)
  , Ejemplo
      "Cobranza falsa con amenaza de embargo"
      "Le hablamos del despacho jurídico Martínez y Asociados. Usted tiene un adeudo vencido con Banco Azteca. Si no liquida hoy se procederá con el embargo de sus bienes."
      [NumeroDesconocido]
      Alto
      (Just CobranzaFalsa)
  , Ejemplo
      "Mensaje normal de un compañero"
      "Hola, ¿mañana vamos a la práctica de redes a las 10? Llevo la laptop y el cable de consola."
      []
      SinSenales
      Nothing
  , Ejemplo
      "Mensaje normal desde un número nuevo"
      "Buenas tardes, soy el profe de inglés, este es mi número para dudas de la tarea."
      [NumeroDesconocido]
      Bajo
      Nothing
  , Ejemplo
      "Pedir prestado algo que no es dinero"
      "Oye, ¿me prestas tu cargador? Ahorita te lo regreso."
      []
      Bajo
      Nothing
  ]
