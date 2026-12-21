package io.github.nexalloy.community.appsflyer

import io.github.nexalloy.morphe.findMethodDirect
import java.lang.reflect.Modifier

internal val appsFlyerEvent = findMethodDirect {
    findMethod {
        matcher {
            declaredClass { superClass = "com.appsflyer.AppsFlyerLib" }
            name = "logEvent"
            paramTypes("android.content.Context", "java.lang.String", "java.util.Map")
            returnType = "void"
        }
    }.single { !Modifier.isAbstract(it.modifiers) }
}
