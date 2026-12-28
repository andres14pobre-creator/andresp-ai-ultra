package com.andresp.aiultra.domain

import kotlin.math.ln
import kotlin.math.roundToInt

data class CodeExample(val title: String, val code: String)
data class Lesson(val title: String, val body: String)

/** Reto con comprobación real de la respuesta. */
data class Lab(val title: String, val goal: String, val hint: String, val check: (String) -> Boolean)

enum class TokenKind { KEYWORD, STRING, COMMENT, NUMBER }
data class Token(val start: Int, val end: Int, val kind: TokenKind)

object CodeTools {
    private val pattern = Regex(
        "(//[^\\n]*|/\\*[\\s\\S]*?\\*/)" +
            "|(\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'|`(?:\\\\.|[^`\\\\])*`)" +
            "|\\b(const|let|var|function|return|if|else|for|while|do|of|in|new|class|try|catch|throw|true|false|null|undefined|break|continue|switch|case|default|typeof)\\b" +
            "|\\b(\\d+(?:\\.\\d+)?)\\b",
    )

    fun tokenize(code: String): List<Token> = pattern.findAll(code).map { m ->
        val kind = when {
            m.groups[1] != null -> TokenKind.COMMENT
            m.groups[2] != null -> TokenKind.STRING
            m.groups[3] != null -> TokenKind.KEYWORD
            else -> TokenKind.NUMBER
        }
        Token(m.range.first, m.range.last + 1, kind)
    }.toList()

    fun caesar(text: String, shift: Int): String = text.map { c ->
        when (c) {
            in 'a'..'z' -> 'a' + (c - 'a' + shift).mod(26)
            in 'A'..'Z' -> 'A' + (c - 'A' + shift).mod(26)
            else -> c
        }
    }.joinToString("")

    /** Bits si la clave fuera totalmente aleatoria. Una palabra conocida es mucho más débil. */
    fun entropyBits(password: String): Int {
        var pool = 0
        if (password.any { it in 'a'..'z' }) pool += 26
        if (password.any { it in 'A'..'Z' }) pool += 26
        if (password.any { it.isDigit() }) pool += 10
        if (password.any { !it.isLetterOrDigit() }) pool += 32
        if (pool == 0) return 0
        return (password.length * ln(pool.toDouble()) / ln(2.0)).roundToInt()
    }
}

object HackLabContent {
    val examples = listOf(
        CodeExample(
            "Hola, laboratorio",
            "// Lo que imprimas con console.log sale en la consola\n" +
                "const jugador = 'Andres';\nconst nivel = 42;\nconsole.log('Hola ' + jugador + ', nivel ' + nivel);",
        ),
        CodeExample(
            "Promedio de FPS",
            "const fps = [60, 58, 61, 45, 59, 30, 60];\n" +
                "const media = fps.reduce((a, b) => a + b, 0) / fps.length;\n" +
                "const peor = Math.min(...fps);\nconsole.log('Media: ' + media.toFixed(1));\nconsole.log('Peor momento: ' + peor);",
        ),
        CodeExample(
            "Cifrado César",
            "// Cifrado clásico: útil para aprender, NO para proteger datos\n" +
                "function cesar(texto, salto) {\n  return texto.replace(/[a-z]/g, c =>\n" +
                "    String.fromCharCode((c.charCodeAt(0) - 97 + salto + 26) % 26 + 97));\n}\n" +
                "const oculto = cesar('andres ultra', 3);\nconsole.log(oculto);\nconsole.log(cesar(oculto, -3));",
        ),
        CodeExample(
            "Validar una entrada",
            "// Acepta solo lo permitido, en vez de buscar lo prohibido\n" +
                "function nombreValido(n) {\n  return /^[A-Za-z0-9_.]{3,16}$/.test(n);\n}\n" +
                "['ANDRES.P', 'x', '<script>'].forEach(n =>\n  console.log(n + ' -> ' + nombreValido(n)));",
        ),
    )

    val network = listOf(
        Lesson("IP y puertos", "La dirección IP identifica un equipo en la red y el puerto identifica un servicio dentro de él. La web cifrada usa el 443. En tu casa, el router comparte una sola IP pública entre todos tus dispositivos (NAT)."),
        Lesson("DNS", "Traduce nombres como example.com a direcciones IP. Pruébalo abajo con el nombre que quieras."),
        Lesson("TCP y UDP", "TCP confirma cada entrega y mantiene el orden: se usa en webs y descargas. UDP envía sin esperar confirmación: por eso lo usan los juegos en tiempo real, donde un dato tarde ya no sirve."),
        Lesson("TLS y certificados", "HTTPS cifra la conexión y demuestra con un certificado que hablas con el dominio correcto. Abajo puedes ver el certificado de cualquier web."),
    )

    val security = listOf(
        Lesson("Contraseñas", "Usa una distinta por servicio y un gestor que las recuerde. La longitud protege más que los símbolos: cuatro palabras al azar son mejores que P@ssw0rd."),
        Lesson("Phishing gamer", "Las páginas de diamantes gratis buscan tu cuenta. Ningún juego te pedirá la contraseña fuera de su app o su web oficial. Activa la verificación en dos pasos en la cuenta vinculada."),
        Lesson("APK desconocidos", "Un APK modificado puede leer notificaciones o robar sesiones. Comprueba los permisos y la firma en la pestaña ANALIZAR antes de confiar en uno."),
        Lesson("Permisos", "Desconfía de una linterna que pide contactos o de cualquier app que exige accesibilidad sin motivo: ese permiso puede leer y tocar la pantalla."),
        Lesson("Android por dentro", "Cada app corre con su propio usuario de Linux y no puede leer la carpeta privada de otra. Por eso una app normal no limpia ni modifica los datos internos de un juego."),
        Lesson("ADB", "Android Debug Bridge conecta un ordenador con un teléfono que tú has autorizado. Úsalo solo en tus dispositivos y desactiva la depuración al terminar."),
    )

    val labs = listOf(
        Lab(
            "Descifra el mensaje",
            "Está cifrado con César: ${CodeTools.caesar("juega limpio", 5)}",
            "Prueba el ejemplo César con saltos negativos, de -1 a -25.",
        ) { LocalGuide.normalize(it).trim() == "juega limpio" },
        Lab(
            "Clave resistente",
            "Escribe una clave de ejemplo con 70 bits de entropía o más. No uses una clave tuya real.",
            "Alargar suma más que añadir símbolos.",
        ) { CodeTools.entropyBits(it) >= 70 && it.toSet().size >= 8 },
        Lab(
            "Binario a decimal",
            "¿Qué número decimal es 11010110?",
            "Suma las potencias de 2: 128 + 64 + 16 + ...",
        ) { it.trim() == "214" },
        Lab(
            "Puerto seguro",
            "¿Qué puerto usa HTTPS por defecto?",
            "Está en la lección de IP y puertos.",
        ) { it.trim() == "443" },
        Lab(
            "Filtro de nombres",
            "Escribe una expresión regular que acepte solo de 3 a 8 letras minúsculas.",
            "Usa ^ y $ para cubrir el texto entero.",
        ) { answer ->
            runCatching {
                val r = Regex(answer.trim())
                listOf("abc", "ultra", "abcdefgh").all { r.containsMatchIn(it) } &&
                    listOf("ab", "abcdefghi", "Abc", "abc1", " abc", "a-c").none { r.containsMatchIn(it) }
            }.getOrDefault(false)
        },
    )
}
