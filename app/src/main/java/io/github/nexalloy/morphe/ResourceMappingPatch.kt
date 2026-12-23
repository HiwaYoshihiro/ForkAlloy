package io.github.nexalloy.morphe

import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.matchers.MethodMatcher
import org.luckypray.dexkit.result.InstructionData
import org.luckypray.dexkit.result.MethodData
import java.util.concurrent.ConcurrentHashMap

enum class ResourceType(val value: String) {
    ANIM("anim"),
    ANIMATOR("animator"),
    ARRAY("array"),
    ATTR("attr"),
    BOOL("bool"),
    COLOR("color"),
    DIMEN("dimen"),
    DRAWABLE("drawable"),
    FONT("font"),
    FRACTION("fraction"),
    ID("id"),
    INTEGER("integer"),
    INTERPOLATOR("interpolator"),
    LAYOUT("layout"),
    MENU("menu"),
    MIPMAP("mipmap"),
    NAVIGATION("navigation"),
    PLURALS("plurals"),
    RAW("raw"),
    STRING("string"),
    STYLE("style"),
    STYLEABLE("styleable"),
    TRANSITION("transition"),
    VALUES("values"),
    XML("xml");

    companion object {
        private val VALUE_MAP: Map<String, ResourceType> = entries.associateBy { it.value }

        fun fromValue(value: String) =
            VALUE_MAP[value] ?: throw IllegalArgumentException("Unknown resource type: $value")
    }
}

interface ResourceFinder {
    operator fun get(type: String, name: String): Int

    fun findOrNull(type: String, name: String): Int? = runCatching { get(type, name) }.getOrNull()
}

/**
 * Thread-safe memoizing [ResourceFinder] that caches both hits and missing-resource misses (`0`)
 * to avoid repeated linear `Resources.getIdentifier` scans during fingerprint matching and hooks.
 */
class CachingResourceFinder(
    private val initialLoader: ((String) -> Int?)? = null,
    private val onResolved: ((String, Int) -> Unit)? = null,
    private val lookup: (type: String, name: String) -> Int,
) : ResourceFinder {
    constructor(lookup: (type: String, name: String) -> Int) : this(null, null, lookup)

    private val cache = ConcurrentHashMap<String, Int>()

    private fun resolve(type: String, name: String): Int {
        val key = "$type/$name"
        cache[key]?.let { return it }
        initialLoader?.invoke(key)?.let { persisted ->
            cache[key] = persisted
            return persisted
        }
        val resolved = lookup(type, name)
        cache[key] = resolved
        onResolved?.invoke(key, resolved)
        return resolved
    }

    override fun findOrNull(type: String, name: String): Int? =
        resolve(type, name).takeIf { it != 0 }

    override operator fun get(type: String, name: String): Int {
        val id = resolve(type, name)
        if (id == 0) throw Exception("Could not find resource type: $type name: $name")
        return id
    }
}

lateinit var resourceMappings: ResourceFinder

/**
 * @return A resource id of the given resource type and name.
 * @throws PatchException if the resource is not found.
 */
fun getResourceId(type: ResourceType, name: String) = resourceMappings[type.value, name]


/**
 * @return If the resource exists.
 */
fun hasResourceId(type: ResourceType, name: String) =
    resourceMappings.findOrNull(type.value, name) != null


class ResourceLiteralFilter(
    private val type: ResourceType,
    private val name: String,
    private val exceptionIfResourceNotFound: Boolean = true,
    location: InstructionLocation
) : OpcodesFilter(null as List<Opcode>?, location) {

    private val literalValue: Long? get() {
        return if (exceptionIfResourceNotFound) {
            getResourceId(type, name).toLong()
        } else {
            resourceMappings.findOrNull(type.value, name)?.toLong()
        }
    }

    context(bridge: DexKitBridge)
    override fun matches(
        enclosingMethod: MethodData,
        instruction: InstructionData
    ): Boolean {
        if (!super.matches(enclosingMethod, instruction)) {
            return false
        }

        val instrLiteral = instruction.literal ?: return false
        val expected = literalValue ?: return false
        return instrLiteral == expected
    }

    context(bridge: DexKitBridge, matcher: MethodMatcher)
    override fun addQuery() {
        literalValue?.let { matcher.addUsingNumber(it) }
    }
}

/**
 * Identical to [LiteralFilter] except uses a decoded resource literal value.
 *
 * Any patch with fingerprints of this filter must
 * also declare [resourceMappingPatch] as a dependency.
 *
 * @param exceptionIfResourceNotFound If false and the resource does not exist,
 *   then this filter effectively never matches anything. This should only be used
 *   with [app.morphe.patcher.anyInstruction] where one of the resource filters
 *   may not exist in all app versions.
 */
fun resourceLiteral(
    type: ResourceType,
    name: String,
    exceptionIfResourceNotFound: Boolean = true,
    location: InstructionLocation = InstructionLocation.MatchAfterAnywhere()
) = ResourceLiteralFilter(type, name, exceptionIfResourceNotFound, location)
