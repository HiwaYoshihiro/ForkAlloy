package io.github.nexalloy.activity

import com.google.gson.JsonObject
import com.google.gson.JsonParser

internal val studioPages = listOf("home", "apps", "settings", "detail", "about")
internal val studioSlots = listOf("background") + studioPages + listOf("hero", "font", "music")
internal val studioActions = listOf("apps", "wallpaper", "diagnostics", "about", "theme", "refresh")

internal data class StudioWidget(val title: String, val subtitle: String, val action: String?)
internal data class SurfaceStyle(
    val color: Int? = null,
    val opacity: Float? = null,
    val radius: Float? = null,
    val image: String? = null,
)
internal data class StudioStyle(
    val accent: Int? = null,
    val text: Int? = null,
    val diffusion: Float = .34f,
    val volume: Float = .25f,
    val loop: Boolean = true,
    val surfaces: Map<String, SurfaceStyle> = emptyMap(),
    val widgets: List<StudioWidget> = emptyList(),
) {
    companion object {
        const val LIMIT = 32768
        const val EXAMPLE = """{
  "version": 1,
  "diffusion": 0.34,
  "volume": 0.25,
  "loop": true,
  "surfaces": {
    "card": {"opacity": 0.62, "radius": 24},
    "dock": {"opacity": 0.32},
    "hero": {"radius": 30}
  },
  "widgets": []
}"""

        fun parse(json: String): StudioStyle {
            require(json.length <= LIMIT)
            val root = JsonParser.parseString(json).asJsonObject
            root.only("version", "accent", "text", "diffusion", "volume", "loop", "surfaces", "widgets")
            require(root.number("version", 1f..1f) == 1f)
            val styles = root.getAsJsonObject("surfaces")?.entrySet()?.associate { (id, value) ->
                require(id in studioPages || id in listOf("card", "dock", "hero", "installed", "patches", "system", "widget") ||
                    id.startsWith("patch:") && id.length in 7..186 ||
                    id.matches(Regex("app:[a-zA-Z0-9_.]{1,180}")))
                val obj = value.asJsonObject
                val page = id in studioPages
                if (page) obj.only("color", "opacity", "image")
                else if (id == "dock") obj.only("color", "opacity")
                else obj.only("color", "opacity", "radius", "image")
                val image = obj.string("image")
                require(image == null || image in studioPages || image in listOf("background", "hero"))
                id to SurfaceStyle(obj.color("color"), obj.number("opacity", 0f..1f),
                    obj.number("radius", 0f..42f), image)
            }.orEmpty()
            val widgets = root.getAsJsonArray("widgets")?.also { require(it.size() <= 12) }?.map {
                val obj = it.asJsonObject
                obj.only("title", "subtitle", "action")
                val action = obj.string("action")
                require(action == null || action in studioActions)
                val title = obj.string("title").orEmpty()
                val subtitle = obj.string("subtitle").orEmpty()
                require(title.isNotBlank() && title.length <= 72 && subtitle.length <= 160)
                StudioWidget(title, subtitle, action)
            }.orEmpty()
            return StudioStyle(root.color("accent"), root.color("text"), root.number("diffusion", 0f..1f) ?: .34f,
                root.number("volume", 0f..1f) ?: .25f, root.get("loop")?.let {
                    require(it.asJsonPrimitive.isBoolean)
                    it.asBoolean
                } ?: true, styles, widgets)
        }

        private fun JsonObject.only(vararg keys: String) = require(keySet().all { it in keys })
        private fun JsonObject.string(key: String) = get(key)?.let {
            require(it.asJsonPrimitive.isString)
            it.asString
        }
        private fun JsonObject.color(key: String) = string(key)?.let {
            require(it.matches(Regex("#[0-9A-Fa-f]{6}")))
            it.drop(1).toInt(16) or 0xff000000.toInt()
        }
        private fun JsonObject.number(key: String, range: ClosedFloatingPointRange<Float>) = get(key)?.let {
            require(it.asJsonPrimitive.isNumber && it.asFloat in range)
            it.asFloat
        }
    }
}
