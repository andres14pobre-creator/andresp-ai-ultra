package com.andresp.aiultra.ui.hacklab

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.ApkReport
import com.andresp.aiultra.data.RunResult
import com.andresp.aiultra.domain.CodeTools
import com.andresp.aiultra.domain.HackLabContent
import com.andresp.aiultra.domain.Lab
import com.andresp.aiultra.domain.Lesson
import com.andresp.aiultra.domain.TokenKind
import com.andresp.aiultra.ui.components.ButtonFlow
import com.andresp.aiultra.ui.components.Choice
import com.andresp.aiultra.ui.components.Choices
import com.andresp.aiultra.ui.components.ConfirmDialog
import com.andresp.aiultra.ui.components.DataRow
import com.andresp.aiultra.ui.components.HudField
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Mono
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HackLabViewModel(private val c: AppContainer) : ViewModel() {
    private val _code = MutableStateFlow(HackLabContent.examples.first().code)
    val code = _code.asStateFlow()
    private val _name = MutableStateFlow("")
    val name = _name.asStateFlow()
    private val _saved = MutableStateFlow<List<String>>(emptyList())
    val saved = _saved.asStateFlow()
    private val _result = MutableStateFlow<RunResult?>(null)
    val result = _result.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _report = MutableStateFlow<Result<ApkReport>?>(null)
    val report = _report.asStateFlow()
    private val _net = MutableStateFlow<Result<List<Pair<String, String>>>?>(null)
    val net = _net.asStateFlow()

    init {
        refresh()
    }

    private fun refresh() = viewModelScope.launch { _saved.value = c.lab.listSnippets() }

    fun edit(value: String) { _code.value = value.take(50_000) }
    fun rename(value: String) { _name.value = value.take(40) }

    fun open(code: String) {
        _code.value = code
        _name.value = ""
        _result.value = null
    }

    fun openSaved(name: String) = viewModelScope.launch {
        _code.value = c.lab.readSnippet(name)
        _name.value = name
        _result.value = null
    }

    fun save() = viewModelScope.launch {
        _name.value = c.lab.saveSnippet(_name.value, _code.value)
        refresh()
    }

    fun delete() = viewModelScope.launch {
        c.lab.deleteSnippet(_name.value)
        _name.value = ""
        refresh()
    }

    fun run() = busyTask { _result.value = c.lab.runJavaScript(_code.value) }
    fun analyzeSelf() = busyTask { _report.value = c.lab.analyzeSelf() }
    fun analyze(uri: Uri) = busyTask { _report.value = c.lab.analyzeApk(uri) }
    fun dns(host: String) = busyTask { _net.value = c.lab.resolveDns(cleanHost(host)).map { list -> list.map { "Dirección" to it } } }
    fun tls(host: String) = busyTask { _net.value = c.lab.inspectTls(cleanHost(host)) }

    private fun cleanHost(input: String) = input.trim().substringAfter("://").substringBefore("/").substringBefore(":")

    private fun busyTask(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                _busy.value = false
            }
        }
    }
}

private enum class LabTab(val label: String) { CODE("Código"), ANALYZE("Analizar"), NETWORK("Redes"), SECURITY("Seguridad"), LABS("Retos") }

@Composable
fun HackLabScreen(onBack: () -> Unit) {
    val vm = appViewModel { HackLabViewModel(it) }
    var tab by rememberSaveable { mutableStateOf(LabTab.CODE) }
    ModuleScreen(Module.HACK_LAB.title, Module.HACK_LAB.icon, onBack) {
        Choices(LabTab.entries, tab, { it.label }) { tab = it }
        when (tab) {
            LabTab.CODE -> Editor(vm)
            LabTab.ANALYZE -> Analyzer(vm)
            LabTab.NETWORK -> Network(vm)
            LabTab.SECURITY -> {
                Note("Practica solo con dispositivos, cuentas y apps que sean tuyos o que tengas permiso para probar.")
                HackLabContent.security.forEach { LessonPanel(it) }
            }
            LabTab.LABS -> HackLabContent.labs.forEach { key(it.title) { LabPanel(it) } }
        }
    }
}

@Composable
private fun Editor(vm: HackLabViewModel) {
    val code by vm.code.collectAsStateWithLifecycle()
    val name by vm.name.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val result by vm.result.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    val highlight = remember { Highlighter() }
    val codeStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono, color = Palette.White)

    Row(
        Modifier.fillMaxWidth().background(Palette.Panel, Cuts.Panel).border(1.dp, Palette.Metal, Cuts.Panel).padding(vertical = 14.dp),
    ) {
        Text(
            (1..code.count { it == '\n' } + 1).joinToString("\n"),
            Modifier.widthIn(min = 40.dp).padding(start = 12.dp, end = 8.dp),
            style = codeStyle.copy(color = Palette.MetalLight, textAlign = TextAlign.End),
        )
        BasicTextField(
            value = code,
            onValueChange = vm::edit,
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .heightIn(min = 200.dp)
                .widthIn(min = 260.dp)
                .padding(end = 12.dp)
                .semantics { contentDescription = "Editor de código JavaScript" },
            textStyle = codeStyle,
            cursorBrush = SolidColor(fx.accent),
            visualTransformation = highlight,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
            ),
        )
    }
    NeonButton(if (busy) "Ejecutando…" else "Ejecutar JavaScript", { vm.run() }, Modifier.fillMaxWidth(), Glyph.Play, enabled = !busy)
    result?.let { r ->
        HudPanel(title = if (r.failed) "Error" else "Consola") {
            SelectionContainer { Text(r.output, style = codeStyle, color = if (r.failed) Palette.Warn else Palette.Good) }
        }
    }
    HudPanel(title = "Guardar") {
        HudField(name, vm::rename, "Nombre del archivo")
        ButtonFlow {
            NeonButton("Guardar", { vm.save() }, icon = Glyph.Save, enabled = name.isNotBlank())
            if (name in saved) NeonButton("Eliminar", { confirmDelete = true }, primary = false)
        }
        if (saved.isNotEmpty()) ButtonFlow { saved.forEach { s -> Choice(s, s == name, { vm.openSaved(s) }) } }
    }
    HudPanel(title = "Ejemplos") {
        Note("Abrir uno sustituye lo que hay en el editor.")
        ButtonFlow { HackLabContent.examples.forEach { e -> Choice(e.title, false, { vm.open(e.code) }) } }
    }
    Note("El código corre aislado: sin red, sin tus archivos y con un límite de 5 segundos.")
    if (confirmDelete) ConfirmDialog("¿Eliminar $name?", "No se puede deshacer.", "Eliminar", { vm.delete() }) { confirmDelete = false }
}

private class Highlighter : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = buildAnnotatedString {
            append(text.text)
            CodeTools.tokenize(text.text).forEach { t ->
                val color = when (t.kind) {
                    TokenKind.KEYWORD -> Color(0xFFFF6B7A)
                    TokenKind.STRING -> Color(0xFF8FE3B4)
                    TokenKind.COMMENT -> Color(0xFF8A909C)
                    TokenKind.NUMBER -> Color(0xFFFFC98A)
                }
                addStyle(SpanStyle(color = color), t.start, t.end)
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

@Composable
private fun Analyzer(vm: HackLabViewModel) {
    val report by vm.report.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.analyze(uri) }

    HudPanel(title = "Analizar una app") {
        Note("Revisa un APK tuyo o que tengas permiso para examinar. Se lee sin instalarlo ni ejecutarlo.")
        ButtonFlow {
            NeonButton("Elegir APK", { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }, enabled = !busy)
            NeonButton("Analizar esta app", { vm.analyzeSelf() }, enabled = !busy, primary = false)
        }
        if (busy) Note("Analizando…")
    }
    report?.onFailure { Note(it.message ?: "No se pudo analizar.", NoteKind.WARN) }
    report?.onSuccess { r ->
        HudPanel(title = r.label, highlighted = true) {
            DataRow("Paquete", r.packageName)
            DataRow("Versión", r.version)
            DataRow("Android mínimo", "API ${r.minSdk}")
            r.findings.forEach { Note(it.text, if (it.ok) NoteKind.GOOD else NoteKind.WARN) }
            Note("Es una revisión básica. Un resultado limpio no demuestra que la app sea segura.")
        }
        HudPanel(title = "Permisos (${r.permissions.size})") {
            r.permissions.forEach { (name, dangerous) ->
                Text(
                    name.substringAfterLast('.') + if (dangerous) "  (sensible)" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (dangerous) Palette.Warn else Palette.White,
                )
            }
        }
        r.signature?.let { s ->
            HudPanel(title = "Huella SHA-256 de la firma") {
                SelectionContainer { Text(s, style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = Palette.White) }
                Note("Compárala con la que publica el desarrollador para saber si el APK fue modificado.")
            }
        }
    }
}

@Composable
private fun Network(vm: HackLabViewModel) {
    val net by vm.net.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var host by rememberSaveable { mutableStateOf("example.com") }
    HackLabContent.network.forEach { LessonPanel(it) }
    HudPanel(title = "Consultar un dominio", highlighted = true) {
        HudField(host, { host = it.take(200) }, "Dominio")
        ButtonFlow {
            NeonButton("Buscar IP", { vm.dns(host) }, enabled = !busy && host.isNotBlank())
            NeonButton("Ver certificado", { vm.tls(host) }, enabled = !busy && host.isNotBlank(), primary = false)
        }
        if (busy) Note("Consultando…")
        net?.onSuccess { rows -> rows.forEach { (k, v) -> DataRow(k, v) } }
        net?.onFailure { Note("Sin respuesta. Revisa el nombre y tu conexión.", NoteKind.WARN) }
    }
}

@Composable
private fun LessonPanel(lesson: Lesson) = HudPanel(title = lesson.title) {
    Text(lesson.body, style = MaterialTheme.typography.bodyMedium, color = Palette.White)
}

@Composable
private fun LabPanel(lab: Lab) {
    var answer by rememberSaveable { mutableStateOf("") }
    var solved by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var hint by rememberSaveable { mutableStateOf(false) }
    HudPanel(title = lab.title, highlighted = solved == true) {
        Text(lab.goal, style = MaterialTheme.typography.bodyMedium, color = Palette.White)
        HudField(answer, {
            answer = it.take(200)
            solved = null
        }, "Tu respuesta")
        ButtonFlow {
            NeonButton("Comprobar", { solved = lab.check(answer) }, enabled = answer.isNotBlank())
            NeonButton("Pista", { hint = true }, primary = false)
        }
        if (hint) Note(lab.hint)
        when (solved) {
            true -> Note("Correcto.", NoteKind.GOOD)
            false -> Note("Todavía no. Revisa y prueba otra vez.", NoteKind.WARN)
            null -> Unit
        }
    }
}
