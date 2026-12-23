package personal.flow

import android.hardware.biometrics.*
import android.os.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import java.security.MessageDigest

internal val LocalGuard=staticCompositionLocalOf<Guard> { error("Guard missing") }

internal class Guard(val host:MainActivity) {
    val prefs=host.getSharedPreferences("lock",0)
    var active by mutableStateOf(prefs.contains("pin"))
    var face by mutableStateOf(prefs.contains("face"))
    var faceTries by mutableIntStateOf(prefs.getInt("faceTries",0))
    fun clearFaceTries() {
        faceTries=0
        prefs.edit().remove("faceTries").apply()
    }
    var foreground by mutableStateOf(false)
    var showMatch by mutableStateOf(false)
    var loginScan by mutableStateOf(false)
    fun beginFace() {
        if(!foreground || !locked || !face || faceSession || panel.isNotEmpty() || faceTries>=3 ||
            prefs.getLong("until",0)>System.currentTimeMillis() || loginScan) return
        if(host.checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED) return
        faceTries++
        loginScan=prefs.edit().putInt("faceTries",faceTries).commit()
    }
    var scanning by mutableStateOf(false)
    var faceSession by mutableStateOf(false)
    var locked by mutableStateOf(active)
    var biometric by mutableStateOf(prefs.getBoolean("bio",false))
    var delay by mutableIntStateOf(prefs.getInt("delay",0))
    var notice by mutableStateOf("")
    var panel by mutableStateOf("")
    var restoreUri by mutableStateOf<android.net.Uri?>(null)
    private var stopped:Long?=null
    private var prompt:CancellationSignal?=null
    fun stop() {
        showMatch=false
        foreground=false
        loginScan=false
        if(active && delay==0 && !locked) faceSession=false
        scanning=false
        prompt?.cancel()
        prompt=null
        stopped=SystemClock.elapsedRealtime()
        if(active && delay==0) locked=true
    }
    fun start() {
        foreground=true
        stopped?.let { if(active && SystemClock.elapsedRealtime()-it>=delay*1000L && !locked) { faceSession=false; locked=true } }
        stopped=null
    }
    fun set(pin:String) {
        require(pin.isEmpty() || PinPolicy.complete(pin))
        val edit=prefs.edit().clear()
        if(pin.isNotEmpty()) edit.putString("pin",Vault.pin(pin))
        check(edit.commit())
        faceTries=0
        face=false
        active=pin.isNotEmpty()
        biometric=false
        delay=0
    }
    fun verify(pin:String):String? {
        if(!PinPolicy.complete(pin)) return "Введите 4 цифры"
        val now=System.currentTimeMillis()
        val left=prefs.getLong("until",0)-now
        if(left>0) return "Повторите через "+((left+999)/1000)+" с"
        if(MessageDigest.isEqual(Vault.pin(pin).toByteArray(),prefs.getString("pin","")!!.toByteArray())) {
            clearFaceTries()
            prefs.edit().remove("fails").remove("until").apply()
            return null
        }
        val count=prefs.getInt("fails",0)+1
        val edit=prefs.edit().putInt("fails",count%3)
        if(count>=3) edit.putLong("until",now+60000)
        edit.commit()
        return if(count>=3) "Три ошибки. Подождите минуту" else "Неверный PIN"
    }
    fun authenticate(enable:Boolean=false,fail:(String)->Unit) {
        val strong=BiometricManager.Authenticators.BIOMETRIC_STRONG
        if(host.getSystemService(BiometricManager::class.java).canAuthenticate(strong)!=BiometricManager.BIOMETRIC_SUCCESS) {
            fail("Настройте поддерживаемую биометрию в Android")
            return
        }
        val signal=CancellationSignal()
        prompt=signal
        BiometricPrompt.Builder(host).setTitle("FLOW Personal").setAllowedAuthenticators(strong)
            .setNegativeButton("Отмена",host.mainExecutor) { _,_-> }.build()
            .authenticate(signal,host.mainExecutor,object:BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult) {
                    if(signal!==prompt || signal.isCanceled) return
                    if(enable) {
                        biometric=true
                        prefs.edit().putBoolean("bio",true).apply()
                    } else { clearFaceTries(); faceSession=false; locked=false }
                }
                override fun onAuthenticationError(code:Int,message:CharSequence) { fail(message.toString()) }
            })
    }
}

@Composable internal fun Secret(label:String,value:String,pin:Boolean=false,change:(String)->Unit) {
    OutlinedTextField(value,{ if(!pin || PinPolicy.accepts(it)) change(it) },
        label={Text(label)},singleLine=true,visualTransformation=PasswordVisualTransformation(),
        keyboardOptions=KeyboardOptions(keyboardType=if(pin) KeyboardType.NumberPassword else KeyboardType.Password))
}

@Composable internal fun GuardPage(g:Guard) {
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    Text("Безопасность",style=MaterialTheme.typography.headlineSmall)
    Secret("PIN · 4 цифры",pin,true) { pin=it }
    if(!g.active) Secret("Повторите PIN",repeat,true) { repeat=it }
    if(error.isNotBlank()) Text(error)
    Button(enabled=PinPolicy.complete(pin) && (g.active || PinPolicy.complete(repeat)),onClick={
        if(!g.active) {
            if(pin!=repeat) error="PIN не совпадает"
            else { g.set(pin); pin=""; repeat=""; error="" }
        } else {
            val issue=g.verify(pin)
            pin=""
            if(issue!=null) error=issue

            else { g.set(""); g.panel="" }
        }
    }) { Text(if(g.active) "Отключить защиту по PIN" else "Установить PIN") }

    if(g.active) {
        Text("FlowID · экспериментальный вход")
        Text("На экране входа фронтальная камера запускается автоматически без видеопревью. Сравнение с зашифрованным шаблоном выполняется на устройстве. Фото не сохраняются. Защита от подмены фото или видео не проверена. Для изменения введите PIN выше.")
        OutlinedButton(enabled=PinPolicy.complete(pin),onClick={
            val issue=g.verify(pin)
            pin="";error=issue.orEmpty()
            if(issue==null) {
                if(g.face) {
                    if(g.prefs.edit().remove("face").commit()) g.face=false
                } else g.scanning=true
            }
        }) { Text(if(g.face) "Удалить шаблон FlowID" else "Настроить FlowID") }
        Text("Системная биометрия")
        Switch(g.biometric,onCheckedChange={
            if(it) g.authenticate(true) { error=it }
            else { g.biometric=false; g.prefs.edit().putBoolean("bio",false).apply() }
        })
        Text("Блокировка после ухода из FLOW")
        listOf(0,30,300).forEach { seconds ->
            TextButton(onClick={ g.delay=seconds; g.prefs.edit().putInt("delay",seconds).apply() }) {
                Text((if(g.delay==seconds) "✓ " else "")+when(seconds){0->"Сразу";30->"Через 30 секунд";else->"Через 5 минут"})
            }
        }
    }
    Text("Забытый PIN нельзя восстановить. Сохраните резервную копию с отдельным паролем.")
}
