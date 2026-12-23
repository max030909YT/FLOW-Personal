package personal.flow

import android.security.keystore.*
import java.security.KeyStore
import java.util.Base64
import javax.crypto.*

internal object Vault {
    private val store by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }
    @Synchronized private fun key(alias:String,mac:Boolean=false):SecretKey {
        (store.getKey(alias,null) as? SecretKey)?.let { return it }
        val generator=KeyGenerator.getInstance(if(mac) "HmacSHA256" else "AES","AndroidKeyStore")
        val builder=KeyGenParameterSpec.Builder(alias,if(mac) KeyProperties.PURPOSE_SIGN else
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setKeySize(256)
        if(mac) builder.setDigests(KeyProperties.DIGEST_SHA256)
        else builder.setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        generator.init(builder.build())
        return generator.generateKey()
    }
    private val dbKey by lazy { key("flow.state.1") }
    fun encrypt(text:String)="F1:"+Base64.getEncoder().encodeToString(Archive.seal(dbKey,text.toByteArray()))
    fun decrypt(text:String)=Archive.open(dbKey,Base64.getDecoder().decode(text.substring(3))).decodeToString()
    fun pin(value:String):String {
        val mac=Mac.getInstance("HmacSHA256")
        mac.init(key("flow.pin.1",true))
        return Base64.getEncoder().encodeToString(mac.doFinal(value.toByteArray()))
    }
}
