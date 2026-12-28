# ANDRES.P AI ULTRA

App Android nativa: Kotlin, Jetpack Compose, Material 3, MVVM, Coroutines, DataStore y Room.
Android 10 (API 29) o superior.

## Obtener el APK

### Desde el celular, con GitHub
1. Crea un repositorio **privado** en github.com y sube `ANDRESP_AI_ULTRA.zip`.
2. En el repositorio: **Add file > Create new file**. Como nombre escribe `.github/workflows/apk.yml`, pega el contenido de `apk.yml` y guarda.
3. Abre **Actions**. Cuando termine la compilación, el APK aparece en **Releases**.
4. Descárgalo, ábrelo y permite instalar desde esa fuente cuando Android lo pida.

Si falla, abre el paso marcado en rojo y copia el primer error que empiece por `e:` o `What went wrong`.

### Con Android Studio
Abre esta carpeta, espera la sincronización y pulsa **Run**. O en terminal, con JDK 17:

    ./gradlew :app:testReleaseUnitTest :app:assembleRelease

El APK queda en `app/build/outputs/apk/release/`.

`app/prueba.p12` es una clave de prueba con contraseña pública. Crea la tuya antes de publicar la app.

## Activar la IA

La app nunca guarda la clave del proveedor: habla con el servidor de `backend/`. Necesita Node 20.6 o superior y no tiene dependencias.

    cd backend
    cp .env.example .env      # rellena APP_TOKEN y CHAT_API_KEY
    npm start

Después, en la app: **SETTINGS > Conexión de IA**, con la dirección y el mismo `APP_TOKEN`.

- **En el mismo teléfono (Termux):** `pkg install nodejs` y dirección `http://127.0.0.1:8787`.
- **En un hosting:** define las mismas variables, `HOST=0.0.0.0` y usa su dirección `https://`. Android bloquea `http://` en cualquier otro caso.

El chat usa la API de Anthropic e IMAGE STUDIO la de OpenAI. Ambas cobran por uso. `CHAT_PER_DAY` e `IMAGES_PER_DAY` ponen un tope, que se reinicia al reiniciar el servidor. Los modelos se retiran con el tiempo: cámbialos con `CHAT_MODEL` e `IMAGE_MODEL`.

## Permisos

| Permiso | Para qué | Cómo se concede |
|---|---|---|
| Mostrar sobre otras apps | Panel flotante | GAMING CONTROL > Dar permiso |
| Notificaciones | Aviso para cerrar el panel | Se pide al abrirlo (Android 13+) |
| Acceso a datos de uso | Tamaño de cada app | SYSTEM CLEANER > Activar acceso |
| Depuración inalámbrica | Cambiar el DPI de pantalla (opcional, Android 11+) | TOUCH FLOW > DPI, con el código de Android |
| WRITE_SECURE_SETTINGS | Escala de animaciones (opcional) | Solo por ADB; el comando está en ANDROID PRO |

## Lo que Android no permite, y la alternativa

| Pedido | Límite | Lo que hace la app |
|---|---|---|
| Cambiar la sensibilidad de Free Fire | Los datos del juego son privados | Mide tu puntería, recomienda X/Y y da el valor para escribirlo a mano |
| FPS del juego | Una app normal no puede leerlos | FPS de esta interfaz y comando ADB `gfxinfo` |
| Porcentaje total de CPU | Bloqueado desde Android 8 | Frecuencia por núcleo, si el fabricante la expone |
| Limpiar la caché de otras apps | Reservado al sistema | Muestra cuánto ocupa y abre sus ajustes |
| Ejecutar ADB desde la app | Requiere una conexión autorizada | Tras vincularla, solo lee y cambia `wm density`. El resto son comandos para copiar |
| Mostrar el panel en cualquier pantalla | Algunas apps y pantallas de ajustes ocultan paneles | El panel reaparece al salir |

## Estructura

    app/src/main/java/com/andresp/aiultra/
      domain/    cálculos y contenidos sin Android, con pruebas
      data/      Room, DataStore, sensores, apps, archivos, cliente del backend
      overlay/   servicio y panel flotante
      ui/        tema, componentes, aletas y una carpeta por módulo
    libadb/      librería de depuración inalámbrica, corregida (ver su README)
    backend/     servidor de IA y sus pruebas (npm test)
