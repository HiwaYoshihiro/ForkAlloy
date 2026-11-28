package io.github.nexalloy.activity

import android.content.Context

/**
 * UI-only preferences. Kept apart from the per-app patch switches, which live in the module's
 * remote store keyed by target package.
 */
internal object GlassPrefs {
    private const val STORE = "forkalloy-ui"
    private const val KEY_REDUCE = "reduce_transparency"

    fun reduceTransparency(context: Context): Boolean =
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            .getBoolean(KEY_REDUCE, false)

    fun setReduceTransparency(context: Context, value: Boolean) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_REDUCE, value).commit()
    }
}
