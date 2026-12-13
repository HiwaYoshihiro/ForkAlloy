package io.github.nexalloy.revanced.messenger.media

import io.github.nexalloy.PatchExecutor

internal class StorySaveNumbers(val id: Int, val label: Int, val saveable: List<Class<*>>) {
    companion object {
        @Volatile
        private var loaded: StorySaveNumbers? = null

        fun get(): StorySaveNumbers? = loaded

        fun load(executor: PatchExecutor) {
            val cl = executor.classLoader
            executor.loadAsyncDexValue(
                key = "story_save",
                parse = { raw ->
                    val parsed = parse(raw, cl)
                    if (parsed != null) {
                        loaded = parsed
                        true
                    } else false
                },
                query = { it.storySaveNumbersValue() },
            )
        }

        private fun parse(value: String, classLoader: ClassLoader): StorySaveNumbers? = runCatching {
            val (id, label, types) = value.split(';')
            StorySaveNumbers(id.toInt(), label.toInt(), types.split(',').map { classLoader.loadClass(it) })
        }.getOrNull()
    }
}
