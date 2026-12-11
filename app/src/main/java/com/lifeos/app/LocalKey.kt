package com.lifeos.app
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
object LocalKey {
    private const val alias = "lifeos.db.wrap.v1"
    @Synchronized fun load(context: Context): ByteArray {
        val prefs = context.getSharedPreferences("local_key", Context.MODE_PRIVATE)
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val wrapped = prefs.getString("wrapped", null)
        if (wrapped != null) {
            val key = ks.getKey(alias, null) as? SecretKey ?: error("Database key unavailable; recovery required")
            val data = Base64.decode(wrapped, Base64.NO_WRAP)
            require(data.size > 12)
            return Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data.copyOfRange(0,12)))
                doFinal(data.copyOfRange(12,data.size))
            }
        }
        check(!context.getDatabasePath("lifeos.db").exists()) { "Missing database key; refusing to overwrite existing data" }
        val key = (ks.getKey(alias, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()); generateKey()
        }
        val pass = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val blob = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE,key); check(iv.size == 12); iv + doFinal(pass)
        }
        check(prefs.edit().putString("wrapped",Base64.encodeToString(blob,Base64.NO_WRAP)).commit())
        return pass
    }
}
