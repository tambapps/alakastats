package com.tambapps.pokemon.alakastats.macos

import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore

/**
 * Stores small secrets (the Showdown session) in the Mac's keychain, as the iOS app does in the iOS one.
 *
 * macOS lets the app that saved a secret read it, and asks the user for any other one. The .app isn't signed with a
 * certificate: each new build is another app to macOS, which asks once ("Always Allow")
 */
internal class MacKeychainStore(private val service: String) : SecureStore {

    private val security = ObjC.loadFramework("Security")

    override fun get(key: String): String? = ObjC.autoreleasePool {
        val query = itemQuery(key)
        query["kSecReturnData"] = ObjC.send(ObjC.classOf("NSNumber"), "numberWithBool:", ObjC.bool(true))
        query["kSecMatchLimit"] = constant("kSecMatchLimitOne")
        val result = PointerByReference()
        val status = security.getFunction("SecItemCopyMatching").invokeInt(arrayOf(query.dictionary, result))
        if (status != ERR_SEC_SUCCESS) return@autoreleasePool null
        val data = result.value ?: return@autoreleasePool null
        try {
            val length = Pointer.nativeValue(ObjC.send(data, "length")).toInt()
            ObjC.send(data, "bytes")?.getByteArray(0, length)?.decodeToString().orEmpty()
        } finally {
            ObjC.release(data)
        }
    }

    override fun set(key: String, value: String) {
        delete(key)
        ObjC.autoreleasePool {
            val bytes = value.encodeToByteArray()
            val query = itemQuery(key)
            query["kSecValueData"] = ObjC.send(ObjC.classOf("NSData"), "dataWithBytes:length:", bytes, bytes.size.toLong())
            security.getFunction("SecItemAdd").invokeInt(arrayOf(query.dictionary, null))
        }
    }

    override fun delete(key: String) = ObjC.autoreleasePool {
        security.getFunction("SecItemDelete").invokeInt(arrayOf(itemQuery(key).dictionary))
        Unit
    }

    private fun itemQuery(key: String) = Query().also {
        it["kSecClass"] = constant("kSecClassGenericPassword")
        it["kSecAttrService"] = ObjC.string(service)
        it["kSecAttrAccount"] = ObjC.string(key)
    }

    // the Security framework's constants are NSStrings
    private fun constant(name: String): Pointer = security.getGlobalVariableAddress(name).getPointer(0)

    private inner class Query {
        val dictionary: Pointer = checkNotNull(ObjC.send(ObjC.classOf("NSMutableDictionary"), "dictionary"))

        operator fun set(constantName: String, value: Pointer?) {
            ObjC.send(dictionary, "setObject:forKey:", checkNotNull(value), constant(constantName))
        }
    }

    private companion object {
        const val ERR_SEC_SUCCESS = 0
    }
}
