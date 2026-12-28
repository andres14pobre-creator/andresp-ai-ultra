package com.andresp.aiultra.ui.nav

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.ui.ai.AiScreen
import com.andresp.aiultra.ui.androidpro.AndroidProScreen
import com.andresp.aiultra.ui.cleaner.CleanerScreen
import com.andresp.aiultra.ui.gaming.GamingScreen
import com.andresp.aiultra.ui.hacklab.HackLabScreen
import com.andresp.aiultra.ui.home.HomeScreen
import com.andresp.aiultra.ui.performance.PerformanceScreen
import com.andresp.aiultra.ui.profiles.ProfilesScreen
import com.andresp.aiultra.ui.settings.SettingsScreen
import com.andresp.aiultra.ui.studio.StudioScreen
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import com.andresp.aiultra.ui.touch.TouchScreen

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("Falta AppContainer") }

/** Crea un ViewModel con acceso a los repositorios. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (AppContainer) -> VM): VM {
    val container = LocalContainer.current
    return viewModel(factory = viewModelFactory { initializer { create(container) } })
}

/** Cambia cada vez que se vuelve a la app. Sirve para releer permisos concedidos en Ajustes. */
@Composable
fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    return tick
}

enum class Module(val route: String, val title: String, val subtitle: String, val icon: ImageVector) {
    AI("ai", "ANDRES AI", "Asistente gamer y Android", Glyph.Ai),
    GAMING("gaming", "GAMING CONTROL", "Juegos y panel flotante", Glyph.Gaming),
    TOUCH("touch", "TOUCH FLOW X/Y", "Mide y compara tu pulso", Glyph.Touch),
    PROFILES("profiles", "GAME PROFILES", "Un ajuste para cada juego", Glyph.Profiles),
    PERFORMANCE("performance", "PERFORMANCE MONITOR", "RAM, CPU, batería y red", Glyph.Performance),
    ANDROID_PRO("androidpro", "ANDROID PRO", "Diagnóstico y ADB", Glyph.AndroidPro),
    HACK_LAB("hacklab", "HACK LAB", "Código y ciberseguridad", Glyph.HackLab),
    CLEANER("cleaner", "SYSTEM CLEANER", "Espacio y archivos", Glyph.Cleaner),
    STUDIO("studio", "IMAGE STUDIO", "Crea imágenes con IA", Glyph.Studio),
    SETTINGS("settings", "SETTINGS", "Tema, panel y backend", Glyph.Settings),
}

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val animate = fx.animations
    val open: (Module) -> Unit = { nav.navigate(it.route) { launchSingleTop = true } }
    val askAi: (String) -> Unit = { nav.navigate("ai?q=" + Uri.encode(it)) }
    // Un doble toque rápido no debe vaciar la pila y dejar la pantalla en negro.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }

    NavHost(
        navController = nav,
        startDestination = "home",
        modifier = Modifier.background(Palette.Void),
        enterTransition = { if (animate) slideInHorizontally(tween(240)) { it / 5 } + fadeIn(tween(240)) else EnterTransition.None },
        exitTransition = { if (animate) fadeOut(tween(160)) else ExitTransition.None },
        popEnterTransition = { if (animate) fadeIn(tween(200)) else EnterTransition.None },
        popExitTransition = { if (animate) slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(200)) else ExitTransition.None },
    ) {
        composable("home") { HomeScreen(open) }
        composable(
            "ai?q={q}",
            arguments = listOf(
                navArgument("q") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry -> AiScreen(entry.arguments?.getString("q").orEmpty(), back) { open(Module.SETTINGS) } }
        composable(Module.GAMING.route) { GamingScreen(back, open) }
        composable(Module.TOUCH.route) { TouchScreen(back, askAi) }
        composable(Module.PROFILES.route) { ProfilesScreen(back) }
        composable(Module.PERFORMANCE.route) { PerformanceScreen(back, askAi) }
        composable(Module.ANDROID_PRO.route) { AndroidProScreen(back) }
        composable(Module.HACK_LAB.route) { HackLabScreen(back) }
        composable(Module.CLEANER.route) { CleanerScreen(back) }
        composable(Module.STUDIO.route) { StudioScreen(back) { open(Module.SETTINGS) } }
        composable(Module.SETTINGS.route) { SettingsScreen(back) }
    }
}
