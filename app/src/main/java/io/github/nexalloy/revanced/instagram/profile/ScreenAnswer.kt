package io.github.nexalloy.revanced.instagram.profile

import app.morphe.extension.shared.Logger
import io.github.nexalloy.FingerprintNotApplicableException
import io.github.nexalloy.PatchExecutor
import java.lang.reflect.Field
import java.lang.reflect.Method

internal class ScreenAnswer private constructor(
    private val answer: Field,
    private val value: Method,
    private val tree: Field,
    private val reinterpret: Method,
    private val retype: Method,
    private val subtree: Method,
    private val flag: Method,
    private val type: Int,
    private val client: String,
) {
    fun friendship(viewModel: Any): Any? = runCatching {
        val holder = value.invoke(answer.get(viewModel) ?: return null) ?: return null
        if (!tree.declaringClass.isInstance(holder)) return null
        val root = tree.get(holder) ?: return null
        val user = reinterpret.invoke(root, type) ?: return null
        val typed = retype.invoke(user, client, type) ?: return null
        subtree.invoke(typed, FRIENDSHIP_STATUS)
    }.getOrNull()

    fun flag(status: Any, key: Int): Boolean? = runCatching { flag.invoke(status, key) as? Boolean }.getOrNull()

    companion object {
        private const val BOUND_USER = "bound_user"
        private val FRIENDSHIP_STATUS = "friendship_status".hashCode()
        val FOLLOWED_BY = "followed_by".hashCode()
        val FOLLOWING = "following".hashCode()

        @Volatile
        private var loaded: ScreenAnswer? = null

        fun get(): ScreenAnswer? = loaded

        fun load(executor: PatchExecutor) {
            val cl = executor.classLoader
            executor.loadAsyncDexValue(
                key = "screen_answer",
                parse = { raw ->
                    if (raw == BOUND_USER) return@loadAsyncDexValue true
                    val parsed = parse(raw, cl)
                    if (parsed != null) {
                        loaded = parsed
                        true
                    } else false
                },
                query = {
                    try {
                        it.screenAnswerValue()
                    } catch (_: FingerprintNotApplicableException) {
                        BOUND_USER
                    }
                },
            )
        }

        private fun parse(value: String, classLoader: ClassLoader): ScreenAnswer? = runCatching {
            val p = value.split(';')
            val viewModel = classLoader.loadClass("com.instagram.profile.fragment.UserDetailViewModel")
            val answer = viewModel.getDeclaredField(p[0]).apply { isAccessible = true }
            val getValue = answer.type.getMethod("getValue").apply { isAccessible = true }
            val tree = classLoader.loadClass(p[1]).getDeclaredField(p[2]).apply { isAccessible = true }
            val t = tree.type
            val int = Int::class.javaPrimitiveType!!
            ScreenAnswer(
                answer, getValue, tree,
                t.getMethod(p[3], int), t.getMethod(p[4], String::class.java, int), t.getMethod(p[5], int), t.getMethod(p[6], int),
                p[7].toInt(), p[8],
            )
        }.onFailure { Logger.printInfo { "Instagram: profile screen answer unusable: $it" } }.getOrNull()
    }
}
