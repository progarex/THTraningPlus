package dev.trainingplus.feature.share

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

internal fun Context.withShareLocale(localeTag: String): Context =
    createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(localeTag)) })

internal fun shareResources(
    context: Context,
    spanish: Boolean,
): Resources {
    val configuration = Configuration(context.resources.configuration)
    val selected = configuration.locales[0]
    configuration.setLocale(
        if (selected.language in setOf("ca", "it")) {
            selected
        } else {
            Locale.forLanguageTag(if (spanish) "es" else "en")
        },
    )
    return context.createConfigurationContext(configuration).resources
}
