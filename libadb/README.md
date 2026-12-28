# LibADB Android (copia modificada)

Origen: https://github.com/MuntashirAkon/libadb-android, versión 3.1.1. Copyright 2021 Muntashir Al-Islam.
Licencia: GPL-3.0-or-later o Apache-2.0. Este proyecto la usa bajo Apache-2.0: https://www.apache.org/licenses/LICENSE-2.0

Cambio: `AdbConnection.open` enviaba la petición y después esperaba el aviso. En la conexión local la respuesta
podía llegar antes y la espera no terminaba nunca. Ahora se comprueba el estado antes de esperar, hay un límite de
8 segundos y una orden que termina muy rápido ya no se confunde con un rechazo.
