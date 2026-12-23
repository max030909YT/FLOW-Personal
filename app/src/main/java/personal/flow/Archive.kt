package personal.flow

import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*

internal object Archive {
    private val header="FLOWBAK1".toByteArray()
    const val maxSize=32*1024*1024
    private fun key(password:String,salt:ByteArray):SecretKey {
        val spec=PBEKeySpec(password.toCharArray(),salt,600000,256)
        return try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES")
        } finally { spec.clearPassword() }
    }
    fun seal(key:SecretKey,plain:ByteArray):ByteArray {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key)
        require(cipher.iv.size==12)
        return cipher.iv+cipher.doFinal(plain)
    }
    fun open(key:SecretKey,bytes:ByteArray):ByteArray {
        require(bytes.size>=28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes,0,12))
        return cipher.doFinal(bytes,12,bytes.size-12)
    }
    fun pack(password:String,text:String):ByteArray {
        require(password.length>=12)
        val salt=ByteArray(16).also { SecureRandom().nextBytes(it) }
        val payload=text.toByteArray()
        require(payload.size<=maxSize-52)
        return header+salt+seal(key(password,salt),payload)
    }
    fun unpack(password:String,bytes:ByteArray):String {
        require(bytes.size in 52..maxSize && bytes.take(8)==header.toList())
        return open(key(password,bytes.copyOfRange(8,24)),bytes.copyOfRange(24,bytes.size)).decodeToString()
    }
}
