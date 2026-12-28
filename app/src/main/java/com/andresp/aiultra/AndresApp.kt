package com.andresp.aiultra

import android.app.Application
import android.content.Context
import com.andresp.aiultra.data.AiClient
import com.andresp.aiultra.data.AppDatabase
import com.andresp.aiultra.data.AppsRepository
import com.andresp.aiultra.data.DisplayTuner
import com.andresp.aiultra.data.ImageRepository
import com.andresp.aiultra.data.LabRepository
import com.andresp.aiultra.data.SettingsRepository
import com.andresp.aiultra.data.StorageRepository
import com.andresp.aiultra.data.SystemRepository
import com.andresp.aiultra.data.TouchProfile
import com.andresp.aiultra.domain.TouchMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AndresApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.scope.launch {
            // IGNORE: no pisa los valores que el usuario haya cambiado.
            container.db.touch().seed(TouchMath.defaults.map { TouchProfile(it.id, it.name, it.x, it.y, it.hint, builtIn = true) })
        }
    }
}

/** Inyección de dependencias manual: una sola instancia de cada repositorio. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AppDatabase.create(context)
    val settings = SettingsRepository(context)
    val system = SystemRepository(context)
    val apps = AppsRepository(context)
    val storage = StorageRepository(context)
    val ai = AiClient(settings)
    val images = ImageRepository(context, db.creations())
    val tuner = DisplayTuner(context, settings, scope)
    val lab = LabRepository(context)
}
