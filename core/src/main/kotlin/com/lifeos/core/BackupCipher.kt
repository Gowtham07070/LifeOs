package com.lifeos.core
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCipher {
    private val magic="LIFEOSB1".toByteArray(Charsets.US_ASCII)
    const val MAX_PLAIN=16*1024*1024
    const val MAX_FILE=MAX_PLAIN+52
    private const val iterations=600_000
    private val random=SecureRandom()
    private fun key(password:CharArray,salt:ByteArray):ByteArray{
        require(password.size in 12..256){"Use a recovery password with at least 12 characters"}
        val spec=PBEKeySpec(password,salt,iterations,256)
        return try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}
    }
    fun encrypt(plain:ByteArray,password:CharArray):ByteArray{
        require(plain.size in 1..MAX_PLAIN)
        val salt=ByteArray(16).also(random::nextBytes)
        val nonce=ByteArray(12).also(random::nextBytes)
        val header=magic+salt+nonce
        val derived=key(password,salt)
        return try{
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,SecretKeySpec(derived,"AES"),GCMParameterSpec(128,nonce))
            cipher.updateAAD(header)
            header+cipher.doFinal(plain)
        }finally{derived.fill(0)}
    }
    fun decrypt(envelope:ByteArray,password:CharArray):ByteArray{
        require(envelope.size in 53..MAX_FILE && envelope.copyOfRange(0,8).contentEquals(magic)){"Unsupported backup file"}
        val header=envelope.copyOfRange(0,36)
        val derived=key(password,header.copyOfRange(8,24))
        return try{
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,SecretKeySpec(derived,"AES"),GCMParameterSpec(128,header.copyOfRange(24,36)))
            cipher.updateAAD(header)
            cipher.doFinal(envelope,36,envelope.size-36)
        }finally{derived.fill(0)}
    }
}
