package personal.flow

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*

@Composable internal fun FlowId(g:Guard) {
    val host=g.host
    val enroll=!g.locked
    var granted by remember { mutableStateOf(host.checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted=it }
    var message by remember { mutableStateOf("Подготовка камеры…") }
    var failed by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    BackHandler { g.scanning=false }
    Column(Modifier.fillMaxSize().background(Color(0xff101113)).safeDrawingPadding()
        .verticalScroll(rememberScrollState()).padding(26.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(24.dp)) {
        Text("FlowID",fontSize=24.sp,color=Color.White)
        if(!granted) {
            Text("Для сканирования лица разрешите доступ к фронтальной камере.",color=Color.White)
            Button(onClick={request.launch(Manifest.permission.CAMERA)}) { Text("Разрешить камеру") }
        } else if(!failed) {
            val view=remember { PreviewView(host).apply { implementationMode=PreviewView.ImplementationMode.COMPATIBLE } }
            var ready by remember { mutableStateOf(false) }
            DisposableEffect(view) {
                val controller=LifecycleCameraController(host)
                runCatching {
                    controller.setEnabledUseCases(0)
                    controller.cameraSelector=CameraSelector.DEFAULT_FRONT_CAMERA
                    view.controller=controller
                    controller.bindToLifecycle(host)
                    ready=true
                }.onFailure { message="Камера недоступна"; failed=true }
                onDispose { view.controller=null; controller.unbind() }
            }
            Box(Modifier.widthIn(max=280.dp).fillMaxWidth().aspectRatio(1f),contentAlignment=Alignment.Center) {
                AndroidView({view},Modifier.fillMaxSize().padding(9.dp).clip(CircleShape))
                CircularProgressIndicator(progress={progress/5f},modifier=Modifier.fillMaxSize(),color=Color.White,
                    trackColor=Color(0xff414349),strokeWidth=3.dp)
            }
            LaunchedEffect(ready) {
                if(!ready) return@LaunchedEffect
                try {
                    val camera=host.getSystemService(android.hardware.camera2.CameraManager::class.java)
                    val facing=android.hardware.camera2.CameraCharacteristics.LENS_FACING
                    if(camera.cameraIdList.none { camera.getCameraCharacteristics(it)[facing]==android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT }) {
                        message="Фронтальная камера недоступна"; failed=true; return@LaunchedEffect
                    }
                    val ref=if(enroll) null else Vault.decrypt(requireNotNull(g.prefs.getString("face",null)))
                        .split(',').map { it.toFloat() }.toFloatArray()
                    val check=FaceCheck(ref,if(java.security.SecureRandom().nextBoolean()) 1 else -1)
                    withContext(Dispatchers.IO) { FaceEngine.prepare(host) }
                    var received=false
                    val until=SystemClock.elapsedRealtime()+35000
                    while(isActive && SystemClock.elapsedRealtime()<until) {
                        delay(120)
                        val raw=view.bitmap ?: continue
                        received=true
                        val small=Bitmap.createScaledBitmap(raw,320,320,true)
                        if(raw!==small) raw.recycle()
                        val sample=try { withContext(Dispatchers.Default) { FaceEngine.read(small) } }
                            finally { small.recycle() }
                        if(!g.scanning || enroll==g.locked) return@LaunchedEffect
                        if(sample==null) {
                            message="Поместите лицо в центр круга"
                            check.reset();progress=0
                            continue
                        }
                        if(check.accept(sample)) {
                            if(enroll) {
                                val sealed=Vault.encrypt(check.template!!.joinToString(","))
                                check(g.prefs.edit().putString("face",sealed).commit())
                                g.face=true
                                g.panel=""
                            } else {
                                g.clearFaceTries()
                                g.faceSession=true
                                g.locked=false
                            }
                            g.scanning=false
                            return@LaunchedEffect
                        }
                        progress=check.step
                        message=when(check.direction) {
                            1 -> "Слегка поверните голову вправо →"
                            -1 -> "← Слегка поверните голову влево"
                            else -> "Смотрите прямо в камеру"
                        }
                    }
                    message=if(!received) "Камера не передаёт изображение" else "Лицо не подтверждено. Повторите попытку или используйте PIN."
                    failed=true
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { message="Не удалось запустить FlowID. Используйте PIN."; failed=true }
            }
        }
        if(granted) Text(message,color=Color.White,textAlign=TextAlign.Center)
        TextButton(onClick={g.scanning=false}) { Text(if(enroll) "Отмена" else "Ввести PIN",color=Color.White) }
    }
}
