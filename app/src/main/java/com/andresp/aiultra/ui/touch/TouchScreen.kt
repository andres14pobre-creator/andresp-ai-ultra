package com.andresp.aiultra.ui.touch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.AimResult
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.data.DragScore
import com.andresp.aiultra.data.GameSens
import com.andresp.aiultra.data.ProfileWidth
import com.andresp.aiultra.data.TouchProfile
import com.andresp.aiultra.domain.AimAttempt
import com.andresp.aiultra.domain.DragTraining
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.domain.GameValues
import com.andresp.aiultra.domain.TouchMath
import com.andresp.aiultra.ui.components.ButtonFlow
import com.andresp.aiultra.ui.components.Choices
import com.andresp.aiultra.ui.components.ConfirmDialog
import com.andresp.aiultra.ui.components.DataRow
import com.andresp.aiultra.ui.components.HudField
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.MetricTile
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Mono
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TouchViewModel(private val c: AppContainer) : ViewModel() {
    val profiles = c.db.touch().profiles().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val results = c.db.touch().results().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sens = c.db.touch().gameSens().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val widths = c.db.touch().widths().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scores = c.db.touch().dragScores().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun select(id: Long) = viewModelScope.launch { c.settings.setActiveProfile(id) }

    fun save(profile: TouchProfile, x: Int, y: Int) = viewModelScope.launch {
        c.db.touch().update(profile.copy(x = TouchMath.clamp(x), y = TouchMath.clamp(y)))
    }

    fun create(name: String, x: Int, y: Int) = viewModelScope.launch {
        val id = c.db.touch().insert(TouchProfile(name = name.trim().uppercase(), x = x, y = y))
        c.settings.setActiveProfile(id)
    }

    fun delete(profile: TouchProfile) = viewModelScope.launch {
        c.settings.setActiveProfile(1)
        c.db.touch().clearResults(profile.id)
        c.db.touch().clearSens(profile.id)
        c.db.touch().clearWidth(profile.id)
        c.db.touch().delete(profile)
    }

    fun saveValues(id: Long, v: GameValues) = viewModelScope.launch {
        c.db.touch().saveSens(GameSens(id, v.general, v.redDot, v.scope2, v.scope4, v.sniper))
    }

    fun recalculate(id: Long) = viewModelScope.launch { c.db.touch().clearSens(id) }

    fun saveWidth(id: Long, width: Int) = viewModelScope.launch { c.db.touch().saveWidth(ProfileWidth(id, width)) }

    fun addWeapons() = viewModelScope.launch {
        val existing = profiles.value.map { it.name }.toSet()
        DragTraining.weapons.filter { it.name !in existing }.forEach {
            c.db.touch().insert(TouchProfile(name = it.name, x = it.x, y = it.y, hint = it.hint))
        }
    }

    fun recordDrag(id: Long, points: Int, heads: Int) = viewModelScope.launch {
        c.db.touch().addDragScore(DragScore(profileId = id, points = points, heads = heads, createdAt = System.currentTimeMillis()))
    }

    fun record(profile: TouchProfile, x: Int, y: Int, attempts: List<AimAttempt>) = viewModelScope.launch {
        val s = TouchMath.summarize(attempts, HIT_RADIUS_DP)
        c.db.touch().addResult(
            AimResult(
                profileId = profile.id, x = x, y = y, hits = s.hits, total = s.total,
                avgError = s.avgError, avgMillis = s.avgMillis, createdAt = System.currentTimeMillis(),
            ),
        )
    }
}

private enum class Tab(val label: String) { TUNE("Ajustar"), TRAIN("Entrenar"), DPI("DPI"), COMPARE("Comparar"), SCREEN("Pantalla táctil") }

@Composable
fun TouchScreen(onBack: () -> Unit, askAi: (String) -> Unit) {
    val vm = appViewModel { TouchViewModel(it) }
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val sens by vm.sens.collectAsStateWithLifecycle()
    val widths by vm.widths.collectAsStateWithLifecycle()
    val scores by vm.scores.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.TUNE) }
    val active = profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull()

    ModuleScreen("TOUCH FLOW X/Y 1000", Module.TOUCH.icon, onBack) {
        Choices(Tab.entries, tab, { it.label }) { tab = it }
        when {
            active == null -> Note("Cargando perfiles…")
            tab == Tab.TUNE -> Tune(vm, profiles, active, sens.firstOrNull { it.profileId == active.id }, askAi)
            tab == Tab.TRAIN -> {
                Choices(profiles, active, { it.name }) { vm.select(it.id) }
                DragTrainer(active, scores) { points, heads -> vm.recordDrag(active.id, points, heads) }
            }
            tab == Tab.DPI -> {
                Choices(profiles, active, { it.name }) { vm.select(it.id) }
                DpiPanel(active, widths.firstOrNull { it.profileId == active.id }?.width) { vm.saveWidth(active.id, it) }
            }
            tab == Tab.COMPARE -> Compare(profiles, results)
            else -> TouchDiagnostics()
        }
    }
}

@Composable
private fun Tune(vm: TouchViewModel, profiles: List<TouchProfile>, active: TouchProfile, sens: GameSens?, askAi: (String) -> Unit) {
    var x by remember(active.id, active.x) { mutableIntStateOf(active.x) }
    var y by remember(active.id, active.y) { mutableIntStateOf(active.y) }
    // Cambiar un valor invalida la tanda: no se mezclan intentos de ajustes distintos.
    val attempts = remember(active.id, x, y) { mutableStateListOf<AimAttempt>() }
    var newName by rememberSaveable { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    val default = TouchMath.defaults.firstOrNull { it.id == active.id }
    val dirty = x != active.x || y != active.y

    Choices(profiles, active, { it.name }) { vm.select(it.id) }
    if (DragTraining.weapons.any { w -> profiles.none { it.name == w.name } }) {
        NeonButton("Añadir perfiles por arma", { vm.addWeapons() }, icon = Glyph.Plus, primary = false)
    }

    HudPanel(title = active.name, highlighted = true) {
        if (active.hint.isNotEmpty()) Note(active.hint)
        AxisControl("Sensibilidad X", x) { x = it }
        AxisControl("Sensibilidad Y", y) { y = it }
        ButtonFlow {
            NeonButton("Guardar", { vm.save(active, x, y) }, icon = Glyph.Save, enabled = dirty)
            NeonButton(
                "Restablecer",
                {
                    x = default?.x ?: 500
                    y = default?.y ?: 500
                },
                icon = Glyph.Reset,
                primary = false,
            )
            if (!active.builtIn) NeonButton("Eliminar", { confirmDelete = true }, primary = false)
        }
        Note("Estos valores solo actúan en la prueba de abajo. Ninguna app normal puede cambiar la sensibilidad interna de Free Fire ni la del panel táctil.", NoteKind.WARN)
    }

    HudPanel(title = "Prueba de puntería") {
        Note("Arrastra desde cualquier punto hasta llevar la mira blanca al círculo rojo y suelta. Haz al menos ${TouchMath.MIN_ATTEMPTS} intentos.")
        AimZone(x, y) { attempts.add(it) }
        val s = TouchMath.summarize(attempts, HIT_RADIUS_DP)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Aciertos", "${s.hits}/${s.total}", Modifier.weight(1f))
            MetricTile("Error", if (s.total == 0) "—" else "${s.avgError.toInt()} dp", Modifier.weight(1f))
            MetricTile("Tiempo", if (s.total == 0) "—" else "${s.avgMillis} ms", Modifier.weight(1f))
        }
        val rec = TouchMath.recommend(x, y, attempts)
        if (rec != null) {
            Note("Recomendación calculada con tus ${s.total} intentos: X ${rec.x}, Y ${rec.y}. ${rec.reason}", NoteKind.GOOD)
            ButtonFlow {
                NeonButton("Guardar resultado", {
                    vm.record(active, x, y, attempts.toList())
                    attempts.clear()
                }, icon = Glyph.Save)
                NeonButton("Probar X ${rec.x}, Y ${rec.y}", {
                    vm.record(active, x, y, attempts.toList())
                    x = rec.x
                    y = rec.y
                }, primary = false)
                NeonButton("Preguntar a la IA", {
                    askAi(
                        "En mi prueba de puntería con X $x e Y $y (escala 0-1000) acerté ${s.hits} de ${s.total}, " +
                            "con ${s.avgError.toInt()} dp de error y ${s.avgMillis} ms por arrastre. ${rec.reason} " +
                            "¿Cómo ajusto la sensibilidad dentro de Free Fire y qué debería entrenar?",
                    )
                }, icon = Glyph.Ai, primary = false)
            }
        }
    }

    HudPanel(title = "Valores para Free Fire") {
        val v = sens?.values ?: GameValues.startingFrom(active.x, active.y)
        Note("Cópialos a mano en Free Fire: Ajustes > Sensibilidad. El panel flotante te los muestra encima del juego con el botón Sensi.")
        ValueRow("General", v.general) { vm.saveValues(active.id, v.copy(general = it)) }
        ValueRow("Punto rojo", v.redDot) { vm.saveValues(active.id, v.copy(redDot = it)) }
        ValueRow("Mira 2x", v.scope2) { vm.saveValues(active.id, v.copy(scope2 = it)) }
        ValueRow("Mira 4x", v.scope4) { vm.saveValues(active.id, v.copy(scope4 = it)) }
        ValueRow("Mira AWM", v.sniper) { vm.saveValues(active.id, v.copy(sniper = it)) }
        if (sens != null) NeonButton("Calcular de nuevo desde X/Y", { vm.recalculate(active.id) }, icon = Glyph.Reset, primary = false)
        Note("Son un punto de partida, no valores oficiales. Cambia uno a la vez, de 5 en 5, y prueba en el entrenamiento del juego.")
    }

    HudPanel(title = "Guardar como perfil nuevo") {
        HudField(newName, { newName = it.take(20) }, "Nombre del perfil")
        NeonButton("Crear perfil", {
            vm.create(newName, x, y)
            newName = ""
        }, icon = Glyph.Plus, enabled = newName.isNotBlank())
    }

    if (confirmDelete) {
        ConfirmDialog("¿Eliminar ${active.name}?", "También se borran sus resultados.", "Eliminar", { vm.delete(active) }) { confirmDelete = false }
    }
}

@Composable
private fun ValueRow(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = Palette.White)
        NeonButton("-5", { onChange((value - 5).coerceIn(0, GameValues.MAX)) }, primary = false)
        Text("$value".padStart(3), style = MaterialTheme.typography.titleLarge.copy(fontFamily = Mono), color = fx.accent)
        NeonButton("+5", { onChange((value + 5).coerceIn(0, GameValues.MAX)) }, primary = false)
    }
}

@Composable
private fun AxisControl(label: String, value: Int, onChange: (Int) -> Unit) {
    val f = fx
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = Palette.White)
        Text("$value", style = MaterialTheme.typography.headlineMedium.copy(fontFamily = Mono), color = f.accent)
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(TouchMath.clamp(it.toInt())) },
        valueRange = 0f..1000f,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        colors = SliderDefaults.colors(thumbColor = Palette.White, activeTrackColor = f.accent, inactiveTrackColor = Palette.Metal),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-10, -1, 1, 10).forEach { step ->
            NeonButton(if (step > 0) "+$step" else "$step", { onChange(TouchMath.clamp(value + step)) }, Modifier.weight(1f), primary = false)
        }
    }
}

@Composable
private fun Compare(profiles: List<TouchProfile>, results: List<AimResult>) {
    var a by rememberSaveable { mutableStateOf(1L) }
    var b by rememberSaveable { mutableStateOf(2L) }
    val first = profiles.firstOrNull { it.id == a } ?: profiles.first()
    val second = profiles.firstOrNull { it.id == b } ?: profiles.last()

    HudPanel(title = "Perfil A") { Choices(profiles, first, { it.name }) { a = it.id } }
    HudPanel(title = "Perfil B") { Choices(profiles, second, { it.name }) { b = it.id } }
    HudPanel(title = "${first.name} frente a ${second.name}", highlighted = true) {
        // Solo resultados medidos con los valores actuales de cada perfil.
        val ra = results.filter { it.profileId == first.id && it.x == first.x && it.y == first.y }
        val rb = results.filter { it.profileId == second.id && it.x == second.x && it.y == second.y }
        CompareRow("Eje X", "${first.x}", "${second.x}")
        CompareRow("Eje Y", "${first.y}", "${second.y}")
        CompareRow("Aciertos", hitRate(ra), hitRate(rb))
        CompareRow("Error medio", mean(ra, { Format.one(it) + " dp" }) { it.avgError }, mean(rb, { Format.one(it) + " dp" }) { it.avgError })
        CompareRow("Tiempo medio", mean(ra, { "${it.toInt()} ms" }) { it.avgMillis.toFloat() }, mean(rb, { "${it.toInt()} ms" }) { it.avgMillis.toFloat() })
        CompareRow("Tandas guardadas", "${ra.size}", "${rb.size}")
        if (ra.isEmpty() || rb.isEmpty()) Note("Guarda al menos una tanda de puntería con cada perfil. Solo cuentan las hechas con los valores guardados.")
    }
}

private fun hitRate(list: List<AimResult>): String {
    val total = list.sumOf { it.total }
    return if (total == 0) "—" else "${list.sumOf { it.hits } * 100 / total} %"
}

/** Media ponderada por el número de intentos de cada tanda. */
private fun mean(list: List<AimResult>, format: (Float) -> String, pick: (AimResult) -> Float): String {
    val total = list.sumOf { it.total }
    if (total == 0) return "—"
    return format((list.sumOf { (pick(it) * it.total).toDouble() } / total).toFloat())
}

@Composable
private fun CompareRow(label: String, left: String, right: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium, color = Palette.MetalLight)
        Text(left, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono), color = Palette.White)
        Text(right, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono), color = fx.accent)
    }
}
