package io.github.nexalloy.community.spotify

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData
import java.io.ByteArrayOutputStream
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.regex.Matcher
import java.util.regex.Pattern

const val SPOTIFY_PACKAGE_NAME = "com.spotify.music"

private const val OP_IGET_OBJECT = 0x54
private const val OP_INVOKE_DIRECT = 0x70
private const val PREMIUM_SIGNAL_TYPE = 1
private const val NAV_TAB_COUNT = 5
private const val PREMIUM_TAB_FLAGS = 8 or 16
private const val EMBEDDED_AD_NPV_PLUGIN = "EmbeddedAdNpvPlugin"

private val PRIMITIVES = setOf(
    "void", "boolean", "byte", "char", "short", "int", "long", "float", "double",
)

private fun DexKitBridge.findSectionGetters(suffixes: List<String>): List<MethodData> =
    findClass {
        matcher { addField { name = "sections_" } }
    }.filter { cls ->
        suffixes.any { cls.name.endsWith(it) }
    }.flatMap { cls ->
        cls.methods.filter { m ->
            !Modifier.isAbstract(m.modifiers) &&
                m.paramCount == 0 &&
                m.instructions.any { insn ->
                    insn.opcode == OP_IGET_OBJECT &&
                        insn.fieldRef?.name == "sections_" &&
                        (m.returnTypeName == "java.util.List" || m.returnTypeName == insn.fieldRef?.typeName)
                }
        }
    }

// region Fingerprints

private const val HOME_PROTO = "com.spotify.casita.v1.resolved"
private const val BROWSE_PROTO = "com.spotify.browsita.v1.resolved"

// Inlined getters on 9.2.10. Resolve the lambda capturing ResolvedHome or the
// mapper taking ResolvedBrowse, never a process-wide List method.
private fun DexKitBridge.sectionReaders(proto: String, page: String): List<MethodData> {
    val cls = getClassData("$proto.${page}Structure") ?: return emptyList()
    val sections = cls.fields.single { !Modifier.isStatic(it.modifiers) }
    return findMethod { matcher { addUsingField(sections.descriptor) } }.filter {
        !it.isConstructor && if (page == "Home") {
            it.name == "invoke" && it.paramCount == 0 &&
                it.usingFields.any { read -> read.field.typeName == "$proto.HomeStructure" }
        } else it.paramTypeNames.firstOrNull() == "$proto.ResolvedBrowse"
    }
}

private fun DexKitBridge.sectionCase(proto: String) =
    getClassData("$proto.Section")!!.methods.single { it.isConstructor && it.paramCount == 0 }
        .instructions.mapNotNull { it.fieldRef }.single { it.typeName == "int" && it.declaredClassName == "$proto.Section" }

internal val spotifyHomeSectionCase = findFieldDirect { sectionCase(HOME_PROTO) }
internal val spotifyBrowseSectionCase = findFieldDirect { sectionCase(BROWSE_PROTO) }

internal val spotifyHomeSectionSources = findMethodListDirect {
    findSectionGetters(listOf("casita.v1.resolved.HomeStructure", "homeapi.proto.HomeStructure"))
        .ifEmpty { sectionReaders(HOME_PROTO, "Home") }
}

internal val spotifyBrowseSectionSources = findMethodListDirect {
    findSectionGetters(listOf("browsita.v1.resolved.BrowseStructure"))
        .ifEmpty { sectionReaders(BROWSE_PROTO, "Browse") }
}

internal val spotifyEmbeddedAdPlaylistCtorFingerprint = findMethodDirect {
    val cls = findClass {
        matcher { usingEqStrings("android-embeddedadplaylist", "embedded_ad_placement") }
    }.single()
    cls.methods.single { it.name == "<init>" && it.paramCount > 2 }
}

internal val spotifyNpvPluginEntryCtorsFingerprint = findMethodListDirect {
    val callers = findMethod {
        matcher { usingEqStrings(EMBEDDED_AD_NPV_PLUGIN) }
    }
    callers.flatMap { m ->
        m.instructions.mapNotNull { insn ->
            if (insn.opcode != OP_INVOKE_DIRECT) return@mapNotNull null
            insn.methodRef?.takeIf { ref ->
                ref.name == "<init>" &&
                    ref.paramCount == 3 &&
                    ref.paramTypeNames[0] == "java.lang.String" &&
                    ref.paramTypeNames[2] == "boolean"
            }
        }
    }.distinctBy { it.descriptor }
}

internal val spotifyPendragonRequestsFingerprint = findMethodListDirect {
    findMethod {
        matcher { name = "apply" }
    }.filter { m ->
        !Modifier.isAbstract(m.modifiers) &&
            m.returnTypeName !in PRIMITIVES &&
            m.invokes.any { ref ->
                ref.name == "<init>" &&
                    (ref.declaredClassName.endsWith("FetchMessageRequest") ||
                        ref.declaredClassName.endsWith("FetchMessageListRequest"))
            }
    }
}

internal val spotifyNavTabSetCtorFingerprint = findMethodDirect {
    val tabEnum = findMethod {
        matcher {
            name = "<clinit>"
            usingEqStrings("HOME", "SEARCH", "YOUR_LIBRARY", "PREMIUM", "CREATE")
            declaredClass { superClass = "java.lang.Enum" }
        }
    }.single().declaredClass!!.name

    val tabTypes = findClass {
        matcher { addField { type = tabEnum } }
    }.filter { cls ->
        cls.fields.any { it.typeName == tabEnum && !Modifier.isStatic(it.modifiers) }
    }.map { it.name }.toSet()

    findMethod {
        matcher {
            name = "<init>"
            paramCount = NAV_TAB_COUNT + 1
        }
    }.single { m ->
        m.paramTypeNames.last() == "int" &&
            m.paramTypeNames.dropLast(1).distinct().singleOrNull() in tabTypes
    }
}

internal val spotifyContextMenuCtorsFingerprint = findMethodListDirect {
    val vmClass = findMethod {
        matcher { usingEqStrings("ContextMenuViewModel(header=") }
    }.firstOrNull()?.declaredClass
        ?: findMethod {
            matcher {
                name = "<init>"
                paramCount = 3
                usingEqStrings("ContextMenuViewModel cannot contain items with duplicate itemResId. id=")
            }
        }.single { it.paramTypeNames[1] == "java.util.List" && it.paramTypeNames[2] == "boolean" }
            .declaredClass!!

    vmClass.methods.filter { m ->
        m.name == "<init>" && m.paramTypeNames.any { it == "java.util.List" }
    }
}

internal val spotifySignallingStorageKeyFingerprint = findMethodDirect {
    findMethod {
        matcher {
            modifiers = Modifier.PUBLIC or Modifier.STATIC
            paramCount = 2
            usingEqStrings("signalling_", "_")
        }
    }.single { it.paramTypeNames[1] == "java.lang.String" }
}

internal val spotifySignalTypeFieldFingerprint = findFieldDirect {
    val signalClassName = spotifySignallingStorageKeyFingerprint().paramTypeNames[0]
    val signalClass = getClassData(signalClassName)
        ?: error("Spotify signal class $signalClassName not found")
    signalClass.fields.single { it.typeName == "int" && !Modifier.isStatic(it.modifiers) }
}

internal val spotifyShareCopyUrlFingerprint = findMethodDirect {
    findMethod {
        matcher {
            name = "invokeSuspend"
            returnType = "java.lang.Object"
            paramTypes("java.lang.Object")
            usingEqStrings("clipboard", "Spotify Link")
        }
    }.firstOrNull()
        ?: findMethod {
            matcher {
                name = "apply"
                returnType = "java.lang.Object"
                paramTypes("java.lang.Object")
                usingEqStrings("clipboard", "createNewSession failed")
            }
        }.single()
}

internal val spotifyCoroutineClientBaseCtorFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = "com.spotify.esperanto.esperanto.CoroutineClientBase"
            name = "<init>"
            paramTypes("com.spotify.esperanto.esperanto.CoroutineTransport")
        }
    }.single()
}

// endregion

// region Patches

val HideAdSections = patch(
    name = "Hide ad sections",
    description = "Removes brand ad sections from the Spotify home and browse pages.",
) {
    val home = ::spotifyHomeSectionSources.dexMethodList
    val browse = ::spotifyBrowseSectionSources.dexMethodList
    check(home.isNotEmpty() || browse.isNotEmpty()) { "No Spotify section sources found" }
    for ((isHome, sources) in listOf(true to home, false to browse)) {
        for (source in sources) {
            val method = source.toMethod()
            if (List::class.java.isAssignableFrom(method.returnType)) {
                method.hookMethod {
                    after { param ->
                        val list = param.result as? MutableList<*> ?: return@after
                        if (isHome) SpotifyAdSectionsFilter.removeHomeSections(list)
                        else SpotifyAdSectionsFilter.removeBrowseSections(list)
                    }
                }
                continue
            }
            val proto = if (isHome) HOME_PROTO else BROWSE_PROTO
            val page = if (isHome) "Home" else "Browse"
            val response = classLoader.loadClass("$proto.Resolved$page")
            val structure = classLoader.loadClass("$proto.${page}Structure")
            val pageField = response.declaredFields.single { it.type == structure }.apply { isAccessible = true }
            val items = structure.declaredFields.single { !Modifier.isStatic(it.modifiers) }.apply { isAccessible = true }
            val case = if (isHome) ::spotifyHomeSectionCase.field else ::spotifyBrowseSectionCase.field
            case.isAccessible = true
            val captures = method.declaringClass.declaredFields.filter {
                !Modifier.isStatic(it.modifiers) && it.type.isAssignableFrom(response)
            }.onEach { it.isAccessible = true }
            method.hookMethod {
                before { param ->
                    runCatching {
                        val model = if (isHome) captures.firstNotNullOfOrNull {
                            it.get(param.thisObject)?.takeIf(response::isInstance)
                        } else param.args.firstOrNull()
                        val data = pageField.get(model ?: return@before) ?: return@before
                        val list = items.get(data) as? MutableList<*> ?: return@before
                        SpotifyAdSectionsFilter.removeByCase(list, case, isHome)
                    }
                }
            }
        }
    }
}

val HidePlaylistAds = patch(
    name = "Hide playlist ads",
    description = "Removes ads embedded into playlists by forcing ad placement enums to NONE.",
) {
    ::spotifyEmbeddedAdPlaylistCtorFingerprint.constructor.hookMethod {
        before { param ->
            for (index in param.args.indices) {
                val value = param.args[index]
                if (value is Enum<*>) {
                    SpotifyReflection.enumConstant(value.declaringJavaClass, "NONE")?.let { none ->
                        param.args[index] = none
                    }
                }
            }
        }
    }
}

val HideVideoAds = patch(
    name = "Hide video ads",
    description = "Disables the EmbeddedAdNpvPlugin video ad plugin in the now playing view.",
) {
    val ctors = ::spotifyNpvPluginEntryCtorsFingerprint.dexMethodList
    check(ctors.isNotEmpty()) { "Could not find Spotify now playing view plugin entry constructors" }
    ctors.forEach { ctor ->
        ctor.hookMethod {
            before { param ->
                if (EMBEDDED_AD_NPV_PLUGIN == param.args.getOrNull(0)) {
                    param.args[2] = false
                }
            }
        }
    }
}

val BlockPopupAds = patch(
    name = "Block popup ads",
    description = "Blocks fullscreen Pendragon promotion popups shown when opening Spotify.",
) {
    val requests = ::spotifyPendragonRequestsFingerprint.dexMethodList
    check(requests.isNotEmpty()) { "Could not find Spotify Pendragon message requests" }
    requests.forEach { req ->
        req.hookMethod {
            after { param ->
                val single = param.result ?: return@after
                param.result = SpotifyPopupBlocker.replaceRequest(single)
            }
        }
    }
}

val HidePremiumTab = patch(
    name = "Hide Premium tab",
    description = "Removes the Premium tab from Spotify's bottom navigation bar.",
) {
    ::spotifyNavTabSetCtorFingerprint.constructor.hookMethod {
        before { param ->
            if (param.args.size != NAV_TAB_COUNT + 1) return@before
            val kept = ArrayList<Any?>(NAV_TAB_COUNT)
            var removed = false
            for (i in 0 until NAV_TAB_COUNT) {
                val tab = param.args[i] ?: continue
                if (SpotifyTabFilter.isPremiumTab(tab)) {
                    removed = true
                } else {
                    kept.add(tab)
                }
            }
            if (!removed) return@before
            for (i in 0 until NAV_TAB_COUNT) {
                param.args[i] = kept.getOrNull(i)
            }
            val flags = param.args[NAV_TAB_COUNT] as? Int ?: return@before
            param.args[NAV_TAB_COUNT] = flags and PREMIUM_TAB_FLAGS.inv()
        }
    }
}

val HideContextMenuUpsells = patch(
    name = "Hide context menu upsells",
    description = "Removes Premium upsell entries from song, album, and playlist context menus.",
    use = false,
) {
    val ctors = ::spotifyContextMenuCtorsFingerprint.dexMethodList
    check(ctors.isNotEmpty()) { "Could not find Spotify ContextMenuViewModel constructors" }
    val signalTypeField = ::spotifySignalTypeFieldFingerprint.field.apply { isAccessible = true }
    val signalClass = signalTypeField.declaringClass

    ctors.forEach { dexCtor ->
        val listParamIndices = dexCtor.paramTypeNames.mapIndexedNotNull { idx, type ->
            if (type == "java.util.List") idx else null
        }
        dexCtor.hookMethod {
            before { param ->
                for (idx in listParamIndices) {
                    val items = param.args.getOrNull(idx) as? List<*> ?: continue
                    val filtered = SpotifyContextMenuFilter.filter(items, signalClass, signalTypeField)
                    if (filtered !== items) param.args[idx] = filtered
                }
            }
        }
    }
}

val MuteAudioAds = patch(
    name = "Mute audio ads",
    description = "Mutes the music stream while an audio ad plays and restores volume afterwards.",
) {
    SpotifyAudioAdMuter.initialize(appContext)
    MediaSession::class.java
        .getDeclaredMethod("setMetadata", MediaMetadata::class.java)
        .hookMethod {
            after { param ->
                SpotifyAudioAdMuter.onMetadataChanged(param.args.getOrNull(0) as? MediaMetadata)
            }
        }
}

val SanitizeSharingLinks = patch(
    name = "Sanitize sharing links",
    description = "Removes si and utm tracking parameters from copied and shared Spotify links.",
) {
    layer("spotify:share:copy-link") {
        val newPlainText = ClipData::class.java.getDeclaredMethod(
            "newPlainText",
            CharSequence::class.java,
            CharSequence::class.java,
        )
        ::spotifyShareCopyUrlFingerprint.hookMethod(
            scopedHook(newPlainText) {
                before { param ->
                    val text = param.args.getOrNull(1) as? CharSequence ?: return@before
                    val cleaned = SpotifyLinkSanitizer.sanitizeCharSequence(text)
                    if (cleaned !== text) param.args[1] = cleaned
                }
            },
        )
    }

    ClipboardManager::class.java
        .getDeclaredMethod("setPrimaryClip", ClipData::class.java)
        .hookMethod {
            before { param ->
                val clip = param.args.getOrNull(0) as? ClipData ?: return@before
                if (clip.itemCount == 0) return@before
                val text = clip.getItemAt(0)?.text?.toString() ?: return@before
                if (!text.contains("spotify.com/")) return@before
                val cleaned = SpotifyLinkSanitizer.sanitizeText(text)
                if (cleaned != text) {
                    param.args[0] = ClipData.newPlainText(clip.description?.label ?: "Spotify Link", cleaned)
                }
            }
        }

    Intent::class.java
        .getDeclaredMethod("putExtra", String::class.java, String::class.java)
        .hookMethod {
            before { param ->
                if (Intent.EXTRA_TEXT != param.args.getOrNull(0)) return@before
                val text = param.args.getOrNull(1) as? String ?: return@before
                if (!text.contains("spotify.com/")) return@before
                val cleaned = SpotifyLinkSanitizer.sanitizeText(text)
                if (cleaned != text) param.args[1] = cleaned
            }
        }
}

val DisableAdBreaks = patch(
    name = "Disable ad breaks",
    description = "Periodically disables Spotify's stream and preroll Esperanto ad slots (experimental).",
    use = false,
) {
    ::spotifyCoroutineClientBaseCtorFingerprint.constructor.hookMethod {
        before { param ->
            SpotifyAdBreakDisabler.onTransportCreated(param.args.getOrNull(0))
        }
    }
}

val SpotifyPatches = arrayOf<Patch>(
    HideAdSections,
    HidePlaylistAds,
    HideVideoAds,
    BlockPopupAds,
    HidePremiumTab,
    MuteAudioAds,
    SanitizeSharingLinks,
    HideContextMenuUpsells,
    DisableAdBreaks,
)

// endregion

// region Runtime Helpers

internal object SpotifyReflection {
    private val sentinelField: Field = SpotifyReflection::class.java.declaredFields.first()
    private val fieldsByName = ConcurrentHashMap<Pair<Class<*>, String>, Field>()
    private val fieldsByType = ConcurrentHashMap<Pair<Class<*>, Class<*>>, Field>()

    fun findFieldOrNull(clazz: Class<*>, name: String): Field? {
        val key = clazz to name
        fieldsByName[key]?.let { cached -> return if (cached === sentinelField) null else cached }
        var cur: Class<*>? = clazz
        while (cur != null) {
            try {
                val found = cur.getDeclaredField(name).apply { isAccessible = true }
                fieldsByName.putIfAbsent(key, found)
                return found
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            }
        }
        fieldsByName.putIfAbsent(key, sentinelField)
        return null
    }

    fun findFirstFieldByType(clazz: Class<*>, type: Class<*>): Field? {
        val key = clazz to type
        fieldsByType[key]?.let { cached -> return if (cached === sentinelField) null else cached }
        var cur: Class<*>? = clazz
        while (cur != null) {
            cur.declaredFields.firstOrNull {
                it.type == type && !Modifier.isStatic(it.modifiers)
            }?.let { found ->
                found.isAccessible = true
                fieldsByType.putIfAbsent(key, found)
                return found
            }
            cur = cur.superclass
        }
        fieldsByType.putIfAbsent(key, sentinelField)
        return null
    }

    fun makeProtobufListMutable(list: Any) {
        runCatching {
            findFirstFieldByType(list.javaClass, Boolean::class.javaPrimitiveType!!)?.setBoolean(list, true)
        }
    }

    fun enumConstant(enumClass: Class<*>, name: String): Any? =
        enumClass.enumConstants?.firstOrNull { (it as? Enum<*>)?.name == name }
}

internal object SpotifyAdSectionsFilter {
    private val HOME_AD_FEATURE_TYPES = intArrayOf(20, 21)
    private val BROWSE_AD_SECTION_TYPES = intArrayOf(6)

    fun removeByCase(sections: MutableList<*>, case: Field, home: Boolean) {
        val ads = if (home) HOME_AD_FEATURE_TYPES else BROWSE_AD_SECTION_TYPES
        fun isAd(item: Any?) = case.declaringClass.isInstance(item) && case.getInt(item) in ads
        if (sections.none(::isAd)) return
        SpotifyReflection.makeProtobufListMutable(sections)
        val iterator = sections.iterator()
        while (iterator.hasNext()) if (isAd(iterator.next())) iterator.remove()
    }

    fun removeHomeSections(sections: MutableList<*>) {
        if (sections.isEmpty()) return
        val first = sections[0] ?: return
        if (SpotifyReflection.findFieldOrNull(first.javaClass, "featureTypeCase_") == null) return
        runCatching {
            SpotifyReflection.makeProtobufListMutable(sections)
            val it = sections.iterator()
            while (it.hasNext()) {
                val item = it.next() ?: continue
                if (isHomeAd(item)) it.remove()
            }
        }
    }

    private fun isHomeAd(section: Any): Boolean {
        val caseField = SpotifyReflection.findFieldOrNull(section.javaClass, "featureTypeCase_") ?: return false
        if (caseField.getInt(section) in HOME_AD_FEATURE_TYPES) return true
        val featureType = SpotifyReflection.findFieldOrNull(section.javaClass, "featureType_")?.get(section)
            ?: return false
        return SpotifyReflection.findFieldOrNull(featureType.javaClass, "adMetadata_")?.get(featureType) != null
    }

    fun removeBrowseSections(sections: MutableList<*>) {
        if (sections.isEmpty()) return
        runCatching {
            SpotifyReflection.makeProtobufListMutable(sections)
            val it = sections.iterator()
            while (it.hasNext()) {
                val item = it.next() ?: continue
                val caseField = SpotifyReflection.findFieldOrNull(item.javaClass, "sectionTypeCase_") ?: continue
                if (caseField.getInt(item) in BROWSE_AD_SECTION_TYPES) it.remove()
            }
        }
    }
}

internal object SpotifyPopupBlocker {
    private const val RX_FUNCTION = "io.reactivex.rxjava3.functions.Function"
    private const val RX_SINGLE = "io.reactivex.rxjava3.core.Single"

    fun replaceRequest(single: Any): Any {
        if (!single.javaClass.name.endsWith("SingleOnErrorReturn")) return single
        return runCatching {
            val loader = single.javaClass.classLoader
            val functionClass = Class.forName(RX_FUNCTION, false, loader)
            val fallbackField = SpotifyReflection.findFirstFieldByType(single.javaClass, functionClass)
                ?: return single
            val singleClass = Class.forName(RX_SINGLE, false, loader)
            val just = singleClass.getMethod("just", Any::class.java)
            just.invoke(null, fallbackField.get(single)) ?: single
        }.getOrDefault(single)
    }
}

internal object SpotifyTabFilter {
    private val tabTypeFields = ConcurrentHashMap<Class<*>, Field>()

    fun isPremiumTab(tab: Any): Boolean = runCatching {
        val field = tabTypeFields.getOrPut(tab.javaClass) {
            var cur: Class<*>? = tab.javaClass
            var found: Field? = null
            while (cur != null && found == null) {
                found = cur.declaredFields.firstOrNull { f ->
                    f.type.enumConstants?.any { (it as? Enum<*>)?.name == "PREMIUM" } == true
                }
                cur = cur.superclass
            }
            (found ?: throw NoSuchFieldException("No PREMIUM enum field on ${tab.javaClass.name}"))
                .apply { isAccessible = true }
        }
        (field.get(tab) as? Enum<*>)?.name == "PREMIUM"
    }.getOrDefault(false)
}

internal object SpotifyContextMenuFilter {
    private val signalAccessorCache = ConcurrentHashMap<Class<*>, (Any) -> Any?>()

    fun filter(items: List<*>, signalClass: Class<*>, signalTypeField: Field): List<*> {
        if (items.isEmpty()) return items
        return runCatching {
            val filtered = ArrayList<Any?>(items.size)
            for (item in items) {
                if (item != null && isPremiumUpsell(item, signalClass, signalTypeField)) continue
                filtered.add(item)
            }
            if (filtered.size == items.size) items else filtered
        }.getOrDefault(items)
    }

    private fun isPremiumUpsell(item: Any, signalClass: Class<*>, signalTypeField: Field): Boolean {
        val accessor = signalAccessorCache.getOrPut(item.javaClass) {
            buildAccessor(item.javaClass, signalClass)
        }
        val signal = accessor(item) ?: return false
        return runCatching { signalTypeField.getInt(signal) == PREMIUM_SIGNAL_TYPE }.getOrDefault(false)
    }

    private fun buildAccessor(itemClass: Class<*>, signalClass: Class<*>): (Any) -> Any? {
        var cur: Class<*>? = itemClass
        while (cur != null && cur != Any::class.java) {
            cur.declaredFields.firstOrNull {
                it.type == signalClass && !Modifier.isStatic(it.modifiers)
            }?.let { f ->
                f.isAccessible = true
                return { obj -> runCatching { f.get(obj) }.getOrNull() }
            }
            cur.declaredMethods.firstOrNull {
                it.returnType == signalClass && it.parameterTypes.isEmpty() && !Modifier.isStatic(it.modifiers)
            }?.let { m ->
                m.isAccessible = true
                return { obj -> runCatching { m.invoke(obj) }.getOrNull() }
            }
            cur = cur.superclass
        }
        return { null }
    }
}

internal object SpotifyAudioAdMuter {
    private const val ACTION_METADATA_CHANGED = "com.spotify.music.metadatachanged"
    private const val ACTION_PLAYBACK_STATE_CHANGED = "com.spotify.music.playbackstatechanged"

    private val AD_ID_MARKERS = arrayOf("spotify:ad", "spotifyad:", ":ad:", "/ad/", "audio-ad", "video-ad")
    private val AD_TITLES = arrayOf("Advertisement", "Werbung", "Publicité", "Anuncio", "Advertentie", "Reklama", "Quảng cáo")

    @Volatile
    private var audioManager: AudioManager? = null
    @Volatile
    private var initialized = false
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var isAdPlaying = false
    @Volatile
    private var isMuted = false
    @Volatile
    private var wasMutedByUser = false
    @Volatile
    private var volumeBeforeAd = -1

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
            val appCtx = context.applicationContext ?: context
            audioManager = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            registerReceiver(appCtx)
        }
    }

    fun onMetadataChanged(metadata: MediaMetadata?) {
        if (metadata == null) return
        runCatching {
            val id = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_URI)
            onTrackChanged(
                id = id,
                title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE),
                artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST),
                durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION),
            )
        }
    }

    private fun isAd(id: String?, title: String?, artist: String?, durationMs: Long): Boolean {
        val lowerId = id?.lowercase(Locale.ROOT).orEmpty()
        if (AD_ID_MARKERS.any { lowerId.contains(it) }) return true

        val trimmedTitle = title?.trim().orEmpty()
        if (AD_TITLES.any { trimmedTitle.equals(it, ignoreCase = true) }) return true

        val trimmedArtist = artist?.trim().orEmpty()
        return trimmedArtist.equals("Spotify", ignoreCase = true) &&
            durationMs in 1_000L..45_000L &&
            (trimmedTitle.isEmpty() || trimmedTitle.equals("Spotify", ignoreCase = true))
    }

    private fun onTrackChanged(id: String?, title: String?, artist: String?, durationMs: Long) {
        isAdPlaying = isAd(id, title, artist, durationMs)
        handler.post(if (isAdPlaying) ::mute else ::unmute)
    }

    private fun mute() {
        val am = audioManager ?: return
        if (isMuted) return
        wasMutedByUser = runCatching { am.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
        volumeBeforeAd = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (!wasMutedByUser && volumeBeforeAd != 0) {
            runCatching { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0) }
        }
        isMuted = true
    }

    private fun unmute() {
        val am = audioManager ?: return
        if (!isMuted) return
        isMuted = false
        if (wasMutedByUser) return
        runCatching {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            if (volumeBeforeAd > 0 && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, volumeBeforeAd, 0)
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun registerReceiver(context: Context) {
        runCatching {
            val filter = IntentFilter().apply {
                addAction(ACTION_METADATA_CHANGED)
                addAction(ACTION_PLAYBACK_STATE_CHANGED)
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    when (intent.action) {
                        ACTION_METADATA_CHANGED -> onTrackChanged(
                            id = intent.getStringExtra("id"),
                            title = intent.getStringExtra("track"),
                            artist = intent.getStringExtra("artist"),
                            durationMs = intent.getIntExtra("length", -1).toLong(),
                        )
                        ACTION_PLAYBACK_STATE_CHANGED -> {
                            if (!intent.getBooleanExtra("playing", true) && !isAdPlaying) {
                                handler.post(::unmute)
                            }
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        }
    }
}

internal object SpotifyLinkSanitizer {
    private val URL_PATTERN = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE)
    private val EXACT_TRACKERS = setOf("si", "pt", "pi", "nd")

    private fun isTrackingParam(parameter: String): Boolean {
        val eq = parameter.indexOf('=')
        val name = (if (eq < 0) parameter else parameter.substring(0, eq)).lowercase(Locale.ROOT)
        return name in EXACT_TRACKERS || name.startsWith("utm_")
    }

    fun sanitizeUrl(url: String): String {
        val queryStart = url.indexOf('?')
        if (queryStart < 0) return url
        val fragmentStart = url.indexOf('#', queryStart).let { if (it < 0) url.length else it }
        val query = StringBuilder()
        var removed = false
        for (parameter in url.substring(queryStart + 1, fragmentStart).split('&', '?')) {
            if (parameter.isEmpty()) continue
            if (isTrackingParam(parameter)) {
                removed = true
                continue
            }
            if (query.isNotEmpty()) query.append('&')
            query.append(parameter)
        }
        if (!removed) return url
        return buildString(url.length) {
            append(url, 0, queryStart)
            if (query.isNotEmpty()) append('?').append(query)
            append(url, fragmentStart, url.length)
        }
    }

    fun sanitizeText(text: String): String {
        if (!text.contains("://")) return text
        val matcher = URL_PATTERN.matcher(text)
        val out = StringBuffer(text.length)
        while (matcher.find()) {
            matcher.appendReplacement(out, Matcher.quoteReplacement(sanitizeUrl(matcher.group())))
        }
        matcher.appendTail(out)
        return out.toString()
    }

    fun sanitizeCharSequence(text: CharSequence): CharSequence {
        val original = text.toString()
        val sanitized = sanitizeText(original)
        return if (sanitized == original) text else sanitized
    }
}

internal object SpotifyAdBreakDisabler {
    private const val COSMOS_TRANSPORT_CLASS =
        "com.spotify.esperanto.esperantocosmos.CosmosCoroutineTransport"
    private const val RESOLVE_CALLBACK_CLASS = "com.spotify.cosmos.cosmos.ResolveCallback"
    private const val SETTINGS_SERVICE = "spotify.ads.esperanto.proto.Settings"
    private const val UPDATE_SLOT_ENABLED = "updateSlotEnabled"
    private val AD_BREAK_SLOTS = arrayOf("stream", "preroll")

    @Volatile
    private var scheduled = false
    @Volatile
    private var cosmosTransport: Any? = null

    fun onTransportCreated(transport: Any?) {
        if (transport == null || transport.javaClass.name != COSMOS_TRANSPORT_CLASS) return
        cosmosTransport = transport
        if (scheduled) return
        synchronized(this) {
            if (scheduled) return
            scheduled = true
        }
        val executor = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "ForkAlloy-SpotifyAdBreaks").apply { isDaemon = true }
        }
        executor.scheduleWithFixedDelay({ disableSlots(cosmosTransport) }, 10L, 120L, TimeUnit.SECONDS)
    }

    private data class TransportMethods(
        val callbackClass: Class<*>,
        val createRequest: Method,
        val routerField: Field,
    )

    private val transportCache = ConcurrentHashMap<Class<*>, TransportMethods>()
    private val resolveMethodCache = ConcurrentHashMap<Class<*>, Method>()

    private fun disableSlots(transport: Any?) {
        if (transport == null) return
        runCatching {
            val transportClass = transport.javaClass
            val loader = transportClass.classLoader
            val tm = transportCache.getOrPut(transportClass) {
                TransportMethods(
                    callbackClass = Class.forName(RESOLVE_CALLBACK_CLASS, false, loader),
                    createRequest = transportClass.getDeclaredMethod(
                        "access\$createRequest",
                        transportClass,
                        String::class.java,
                        String::class.java,
                        ByteArray::class.java,
                        String::class.java,
                    ).apply { isAccessible = true },
                    routerField = transportClass.getDeclaredField("router").apply { isAccessible = true },
                )
            }
            val router = tm.routerField.get(transport) ?: return
            val resolve = resolveMethodCache.getOrPut(router.javaClass) {
                router.javaClass.methods.firstOrNull {
                    it.name == "resolve" && it.parameterTypes.size == 2
                }?.apply { isAccessible = true } ?: return
            }

            for (slot in AD_BREAK_SLOTS) {
                val req = tm.createRequest.invoke(
                    null,
                    transport,
                    SETTINGS_SERVICE,
                    UPDATE_SLOT_ENABLED,
                    encodeUpdateSlotEnabled(slot, false),
                    "POST",
                )
                val callback = Proxy.newProxyInstance(loader, arrayOf(tm.callbackClass)) { proxy, method, args ->
                    when (method.name) {
                        "hashCode" -> System.identityHashCode(proxy)
                        "equals" -> args != null && proxy === args[0]
                        "toString" -> "ForkAlloyAdBreakCallback($slot)"
                        else -> null
                    }
                }
                resolve.invoke(router, req, callback)
            }
        }
    }

    private fun encodeUpdateSlotEnabled(slotId: String, enabled: Boolean): ByteArray {
        val bytes = slotId.toByteArray(StandardCharsets.UTF_8)
        return ByteArrayOutputStream().apply {
            write(0x0A)
            write(bytes.size)
            write(bytes)
            write(0x10)
            write(if (enabled) 1 else 0)
        }.toByteArray()
    }
}

// endregion
