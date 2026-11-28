package io.github.nexalloy.revanced.zalo.story

import io.github.nexalloy.morphe.findMethodDirect

// Zalo 26.11 stopped putting the "storyId" key in these senders. The command numbers did not
// move, so they carry the fingerprint on their own: the code that writes the packet still
// stores the cmd constant before serialising, and no other void (int, String) method in the
// dex uses 1343 or 1356.
private const val CMD_STORY_SEEN = 1343
private const val CMD_STORY_SEEN_SUGGESTED = 1356

val storySeenRequestFingerprint = findMethodDirect {
    findMethod {
        matcher {
            usingNumbers(CMD_STORY_SEEN)
            paramTypes("int", "java.lang.String")
            returnType = "void"
        }
    }.single()
}

val storySeenSuggestedRequestFingerprint = findMethodDirect {
    findMethod {
        matcher {
            usingNumbers(CMD_STORY_SEEN_SUGGESTED)
            paramTypes("int", "int", "java.lang.String")
            returnType = "void"
        }
    }.single()
}
