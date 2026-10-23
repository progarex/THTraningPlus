package dev.trainingplus.feature.share

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

internal fun shareResources(
    context: Context,
    spanish: Boolean,
): Resources {
    val configuration = Configuration(context.resources.configuration)
    configuration.setLocale(Locale.forLanguageTag(if (spanish) "es" else "en"))
    return context.createConfigurationContext(configuration).resources
}
