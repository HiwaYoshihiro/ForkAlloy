package io.github.nexalloy.revanced.messenger.media

import io.github.nexalloy.PatchExecutor

internal class StorySaveNumbers(val id: Int, val label: Int, val canSave: (Any) -> Boolean) {
    companion object {
        @Volatile
        private var loaded: StorySaveNumbers? = null

        fun get(): StorySaveNumbers? = loaded

        fun load(executor: PatchExecutor) {
            val cl = executor.classLoader
            executor.loadAsyncDexValue(
                key = "story_save_v2",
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
            if (types.startsWith("@")) {
                val (owner, name) = types.drop(1).split('#')
                val predicate = classLoader.loadClass(owner).getDeclaredMethod(name).apply { isAccessible = true }
                require(predicate.returnType == Boolean::class.javaPrimitiveType)
                StorySaveNumbers(id.toInt(), label.toInt()) { predicate.invoke(it) == true }
            } else {
                val classes = types.split(',').map { classLoader.loadClass(it) }
                StorySaveNumbers(id.toInt(), label.toInt()) { card -> classes.any { it.isInstance(card) } }
            }
        }.getOrNull()
    }
}
