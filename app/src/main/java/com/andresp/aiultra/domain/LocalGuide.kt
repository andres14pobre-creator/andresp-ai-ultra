package com.andresp.aiultra.domain

import java.text.Normalizer

data class GuideTopic(val title: String, val keywords: List<String>, val body: String)

/** Guía fija que funciona sin internet. NO es inteligencia artificial y la interfaz lo indica. */
object LocalGuide {
    val topics = listOf(
        GuideTopic(
            "Free Fire: sensibilidad",
            listOf("free fire", "freefire", "sensibilidad", "ff", "headshot", "hs", "arrastre"),
            "1. Cambia la sensibilidad dentro del juego: Ajustes > Sensibilidad. Ninguna app normal puede cambiarla por ti.\n" +
                "2. Empieza por General y Punto rojo. Mueve solo un valor cada vez, de 5 en 5.\n" +
                "3. Si la mira se pasa del objetivo, baja. Si se queda corta, sube.\n" +
                "4. Practica 10 minutos en el campo de entrenamiento antes de otro cambio.\n" +
                "5. Mide tu precisión en TOUCH FLOW para saber en qué eje fallas.",
        ),
        GuideTopic(
            "Call of Duty Mobile",
            listOf("call of duty", "codm", "cod", "giroscopio", "duty"),
            "1. Prioriza fotogramas sobre calidad gráfica: Ajustes > Audio y gráficos.\n" +
                "2. Usa sensibilidad de velocidad fija si quieres crear memoria muscular.\n" +
                "3. Ajusta por separado la cámara, la mira ADS y las miras de precisión.\n" +
                "4. El giroscopio ayuda a corregir retroceso; empieza con un valor bajo.",
        ),
        GuideTopic(
            "Bajones de FPS y lag",
            listOf("fps", "lag", "lento", "rendimiento", "traba", "trabado", "congela", "ram"),
            "1. Mira la temperatura en PERFORMANCE MONITOR. Con calor, Android reduce la velocidad del procesador.\n" +
                "2. Quita la funda y no juegues mientras carga.\n" +
                "3. Deja al menos un 10 % de almacenamiento libre.\n" +
                "4. Baja gráficos y sombras antes que la resolución.\n" +
                "5. Cerrar apps a la fuerza rara vez ayuda: Android ya gestiona la memoria.",
        ),
        GuideTopic(
            "Conexión y ping",
            listOf("ping", "internet", "wifi", "conexion", "red", "datos"),
            "1. Usa Wi-Fi de 5 GHz cerca del router.\n" +
                "2. Pausa descargas y copias de seguridad.\n" +
                "3. Mide la latencia en PERFORMANCE MONITOR con Wi-Fi y con datos, y quédate con la menor.\n" +
                "4. Una VPN suele añadir latencia, salvo que tu operador tenga una mala ruta.",
        ),
        GuideTopic(
            "Batería y temperatura",
            listOf("bateria", "calor", "caliente", "temperatura", "calienta", "carga"),
            "1. Por encima de 40 °C de batería conviene hacer una pausa.\n" +
                "2. Baja el brillo y la tasa de refresco si no necesitas 120 Hz.\n" +
                "3. Evita la carga rápida mientras juegas.",
        ),
        GuideTopic(
            "Controles y puntería",
            listOf("control", "controles", "punteria", "mejorar", "hud", "dedos", "garra", "apuntar"),
            "1. Con dos pulgares, separa disparo y movimiento. La garra de tres dedos libera un dedo para apuntar.\n" +
                "2. Aumenta la opacidad de los botones que falles y reduce los que casi no uses.\n" +
                "3. Limpia la pantalla y seca los dedos: el sudor produce toques falsos.\n" +
                "4. Entrena una sola habilidad por sesión.",
        ),
        GuideTopic(
            "Depuración y ADB",
            listOf("adb", "depuracion", "desarrollador", "opciones", "inalambrica", "shizuku"),
            "1. Ajustes > Acerca del teléfono > toca 7 veces Número de compilación.\n" +
                "2. En Opciones de desarrollador activa Depuración inalámbrica.\n" +
                "3. Empareja con adb pair IP:PUERTO y luego adb connect IP:PUERTO.\n" +
                "4. Desactívala cuando termines. ANDROID PRO tiene la guía completa.",
        ),
    )

    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    fun find(question: String): GuideTopic? {
        val words = " " + normalize(question).replace(Regex("[^a-z0-9]+"), " ") + " "
        return topics
            .map { topic -> topic to topic.keywords.filter { words.contains(" $it ") }.sumOf { it.length } }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
    }
}
