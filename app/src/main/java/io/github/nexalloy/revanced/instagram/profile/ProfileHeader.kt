package io.github.nexalloy.revanced.instagram.profile

import android.view.View
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.MetaFieldAccessor
import io.github.nexalloy.revanced.shared.metaFieldAccessor
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

internal object ProfileHeader {
    private const val VIEW_MODEL = "com.instagram.profile.fragment.UserDetailViewModel"
    private const val SESSION = "com.instagram.common.session.UserSession"
    private const val ID_HASH = 3355

    class Bound(val header: View, val user: Any, val isViewer: Boolean, val viewModel: Any)

    private val listeners = CopyOnWriteArrayList<(Bound) -> Unit>()
    private val usersById = ConcurrentHashMap<String, WeakReference<Any>>()

    @Volatile
    private var last: WeakReference<Any>? = null

    @Volatile var userClass: Class<*>? = null
    @Volatile var userIdAccessor: MetaFieldAccessor? = null
    @Volatile var biographyAccessor: MetaFieldAccessor? = null
    @Volatile var hdPictureAccessor: MetaFieldAccessor? = null
    @Volatile var userCacheInstanceGetter: Method? = null
    @Volatile var userCacheLookups: List<Method> = emptyList()
    @Volatile var treeIdMethod: Method? = null

    val lastUser: Any? get() = last?.get()

    fun onBound(listener: (Bound) -> Unit) {
        listeners += listener
    }

    fun recordUser(user: Any?) {
        val target = userClass ?: return
        if (user == null || !target.isInstance(user)) return
        last = WeakReference(user)
        val id = userId(user) ?: return
        usersById[id] = WeakReference(user)
    }

    fun valueOfType(host: Any?, typeName: String): Any? {
        var type: Class<*>? = host?.javaClass ?: return null
        while (type != null && type != Any::class.java) {
            for (f in type.declaredFields) {
                if (Modifier.isStatic(f.modifiers) || f.type.name != typeName) continue
                return runCatching { f.isAccessible = true; f.get(host) }.getOrNull()
            }
            type = type.superclass
        }
        return null
    }

    private fun userId(obj: Any?): String? =
        (userIdAccessor?.get(obj) as? String)
            ?: runCatching { obj?.javaClass?.getMethod("getUserId")?.invoke(obj) as? String }.getOrNull()

    private fun treeIdFromModel(root: Any?, depth: Int = 2): String? {
        val reader = treeIdMethod ?: return null
        val treeType = reader.declaringClass
        if (root == null || depth < 0) return null
        if (treeType.isInstance(root)) {
            return runCatching { reader.invoke(root, ID_HASH) as? String }.getOrNull()?.takeIf { it.isNotBlank() }
        }
        var cls: Class<*>? = root.javaClass
        while (cls != null && cls != Any::class.java) {
            val n = cls.name
            if (n.startsWith("java.") || n.startsWith("android.") || n.startsWith("kotlin.")) break
            for (f in cls.declaredFields) {
                if (Modifier.isStatic(f.modifiers) || f.type.isPrimitive || View::class.java.isAssignableFrom(f.type)) continue
                val v = runCatching { f.isAccessible = true; f.get(root) }.getOrNull() ?: continue
                if (treeType.isInstance(v)) {
                    val id = runCatching { reader.invoke(v, ID_HASH) as? String }.getOrNull()?.takeIf { it.isNotBlank() }
                    if (id != null) return id
                } else if (depth > 0) {
                    treeIdFromModel(v, depth - 1)?.let { return it }
                }
            }
            cls = cls.superclass
        }
        return null
    }

    private fun lookupUser(session: Any?, profileUserId: String?): Any? {
        val target = userClass ?: return null
        if (profileUserId != null) {
            usersById[profileUserId]?.get()?.takeIf { target.isInstance(it) }?.let { return it }
            val cache = userCacheInstanceGetter?.let { runCatching { it.invoke(null, session) }.getOrNull() }
            if (cache != null) {
                for (lookup in userCacheLookups) {
                    val found = runCatching { lookup.invoke(cache, profileUserId) }.getOrNull()
                    if (target.isInstance(found)) return found
                }
            }
        }
        return lastUser?.takeIf { target.isInstance(it) && (profileUserId == null || userId(it) == profileUserId) }
    }

    fun bound(binder: Any?, args: Array<Any?>) {
        val header = args.firstOrNull { it is View } as? View ?: return
        val targetUserClass = userClass ?: return
        val vm = args.firstNotNullOfOrNull { valueOfType(it, VIEW_MODEL) }
        if (vm != null) {
            val user = valueOfType(vm, targetUserClass.name) ?: return
            last = WeakReference(user)
            val viewerId = userId(valueOfType(vm, SESSION))
            val bound = Bound(header, user, viewerId != null && viewerId == userId(user), vm)
            listeners.forEach { runCatching { it(bound) } }
            return
        }
        val session = valueOfType(binder, SESSION) ?: args.firstNotNullOfOrNull { valueOfType(it, SESSION) }
        val profileUserId = args.filterNot { it is View || it == null }.firstNotNullOfOrNull { treeIdFromModel(it) }
        val user = lookupUser(session, profileUserId) ?: return
        recordUser(user)
        val viewerId = userId(session)
        val resolvedId = profileUserId ?: userId(user)
        val isViewer = viewerId != null && resolvedId != null && viewerId == resolvedId
        val bound = Bound(header, user, isViewer, args.firstOrNull { it != null && it !is View } ?: header)
        listeners.forEach { runCatching { it(bound) } }
    }
}

internal val ProfileHeaderHook = patch(name = "<ProfileHeaderHook>") {
    val binder = ::profileHeaderBinderFingerprint.method
    val resolvedUserClass = ::profileUserClassFingerprint.clazz
    val userPojo = ::profileUserPojoFieldFingerprint.fieldOrNull
    ProfileHeader.userClass = resolvedUserClass
    ProfileHeader.userIdAccessor = MetaFieldAccessor(userPojo, ::userIdFieldFingerprint.fieldOrNull, null)
    ProfileHeader.biographyAccessor = metaFieldAccessor(userPojo, ::userBiographyFieldFingerprint, ::userBiographyGetterFingerprint)
    ProfileHeader.hdPictureAccessor = metaFieldAccessor(userPojo, ::userHdProfilePicFieldFingerprint, ::userHdProfilePicGetterFingerprint)
    ProfileHeader.treeIdMethod = ::userTreeIdMethodFingerprint.methodOrNull?.apply { isAccessible = true }
    ::userCacheClassFingerprint.clazzOrNull?.let { cacheCls ->
        ProfileHeader.userCacheInstanceGetter = cacheCls.declaredMethods.firstOrNull {
            Modifier.isStatic(it.modifiers) && it.parameterCount == 1 && it.parameterTypes[0].name == "com.instagram.common.session.UserSession" && it.returnType == cacheCls
        }?.apply { isAccessible = true }
        ProfileHeader.userCacheLookups = cacheCls.methods.filter {
            !Modifier.isStatic(it.modifiers) && it.parameterCount == 1 && it.parameterTypes[0] == String::class.java && it.returnType == resolvedUserClass
        }.onEach { it.isAccessible = true }
    }
    ::userUpdatedCallbackFingerprint.methodOrNull?.hookMethod {
        before { param ->
            val user = param.args.firstOrNull { resolvedUserClass.isInstance(it) } ?: return@before
            ProfileHeader.recordUser(user)
        }
    }
    binder.hookMethod { after { param -> runCatching { ProfileHeader.bound(param.thisObject, param.args) } } }
}
