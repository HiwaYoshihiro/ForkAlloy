package io.github.nexalloy.revanced.threads.tracking

import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.revanced.shared.metaMediaClass
import io.github.nexalloy.revanced.shared.metaPojoFieldOrNull
import io.github.nexalloy.revanced.shared.metaSerializerField
import io.github.nexalloy.revanced.shared.metaUserClass
import io.github.nexalloy.revanced.shared.metaUserUsernameGetter
import io.github.nexalloy.revanced.shared.pandoGetterOrNull
import io.github.nexalloy.revanced.shared.usesSerializedField

val mediaClassFingerprint = findClassDirect { metaMediaClass() }

val mediaPojoFieldFingerprint = findFieldDirect {
    metaPojoFieldOrNull(metaMediaClass().name)!!
}

val permalinkResponseParserFingerprint = findMethodDirect {
    findMethod {
        matcher {
            name = "unsafeParseFromJson"
            returnType = "java.lang.Object"
            usingEqStrings("permalink", "XDTPermalinkResponse")
        }
    }.single()
}

val permalinkFetchesFingerprint = findMethodListDirect {
    val media = metaMediaClass().name
    val repos = listOf(
        "com.instagram.barcelona.share.permalink.data.PermalinkRepository",
        "com.instagram.barcelona.share.permalink.data.PermalinkUrlRepository",
    )
    repos.flatMap { repo ->
        findMethod { matcher { declaredClass = repo } }
    }.filter { it.paramTypeNames.contains(media) }.also { check(it.isNotEmpty()) }
}

val mediaCodeMethodFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "code", "java.lang.String") ?: usesSerializedField(mediaCodeFieldFingerprint())
}

val mediaCodeFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)!!
    metaSerializerField(pojo.typeName, "code", "java.lang.String")
}

val mediaUserMethodFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "user", metaUserClass().name) ?: usesSerializedField(mediaUserFieldFingerprint())
}

val mediaUserFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)!!
    metaSerializerField(pojo.typeName, "user", metaUserClass().name)
}

val userNameFingerprint = findMethodDirect {
    metaUserUsernameGetter(metaUserClass().name)
}
