package io.github.nexalloy.revanced.threads.links

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier
import java.net.IDN
import java.net.URI
import java.net.URISyntaxException

private const val WEB_LINK_USE_CASE = "com.instagram.barcelona.weblink.WebLinkUseCase"

internal val webLinkUseCaseFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = WEB_LINK_USE_CASE
            usingEqStrings("android.intent.action.VIEW")
            returnType = "java.lang.Object"
        }
    }.single { m ->
        !Modifier.isStatic(m.modifiers) &&
            m.paramCount >= 4 &&
            m.paramTypeNames[0] == "android.content.Context" &&
            m.paramTypeNames.drop(1).any { it == "java.lang.String" }
    }
}

val OpenLinksExternally = patch(
    name = "Open links externally",
    description = "Opens web links in your default browser instead of Threads' in-app browser.",
) {
    val target = ::webLinkUseCaseFingerprint.method
    val urlParamIndex = target.parameterTypes.indexOfFirst { it == String::class.java }
    check(urlParamIndex > 0) { "WebLinkUseCase handler missing String URL parameter" }

    ::webLinkUseCaseFingerprint.hookMethod {
        before { param ->
            val context = param.args.getOrNull(0) as? Context ?: return@before
            val rawUrl = param.args.getOrNull(urlParamIndex) as? String ?: return@before
            if (ExternalLinkOpener.open(context, rawUrl)) {
                param.result = Unit
            }
        }
    }
}

internal object ExternalLinkOpener {
    private fun hasValidHost(uri: URI): Boolean {
        val uriPort = uri.port
        if (uriPort < -1 || uriPort > 65535) return false

        val host = uri.host
        if (host != null) return host.isNotEmpty()

        val authority = uri.rawAuthority
        if (authority.isNullOrEmpty() || authority.indexOf('@') >= 0) return false
        var idnHost = authority
        val colon = authority.lastIndexOf(':')
        if (colon >= 0) {
            if (authority.indexOf(':') != colon) return false
            val port = authority.substring(colon + 1)
            if (port.isEmpty() || port.any { it !in '0'..'9' }) return false
            val portNumber = port.toIntOrNull() ?: return false
            if (portNumber !in 0..65535) return false
            idnHost = authority.substring(0, colon)
        }
        return runCatching {
            IDN.toASCII(idnHost, IDN.USE_STD3_ASCII_RULES).isNotEmpty()
        }.getOrDefault(false)
    }

    fun open(context: Context, rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val validated = URI(trimmed)
            val validatedScheme = validated.scheme
            if (validatedScheme == null ||
                (!validatedScheme.equals("http", ignoreCase = true) &&
                    !validatedScheme.equals("https", ignoreCase = true)) ||
                !hasValidHost(validated)
            ) {
                return false
            }

            val uri = Uri.parse(trimmed)
            val scheme = uri.scheme
            if (scheme == null ||
                (!scheme.equals("http", ignoreCase = true) &&
                    !scheme.equals("https", ignoreCase = true)) ||
                uri.host.isNullOrEmpty()
            ) {
                return false
            }

            val intent = Intent(Intent.ACTION_VIEW, uri)
            val resolved = intent.resolveActivity(context.packageManager)
            if (resolved != null && context.packageName == resolved.packageName) {
                return false
            }
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: URISyntaxException) {
            false
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }
}
