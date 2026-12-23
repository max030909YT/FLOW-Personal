package personal.flow

import android.content.Context
import android.graphics.Bitmap
import org.opencv.android.*
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import org.opencv.objdetect.*
import java.io.File

internal object FaceEngine {
    private lateinit var detector:FaceDetectorYN
    private lateinit var recognizer:FaceRecognizerSF
    @Synchronized fun prepare(c:Context) {
        if(::recognizer.isInitialized) return
        check(OpenCVLoader.initLocal())
        fun model(name:String):String {
            val file=File(c.cacheDir,name)
            if(!file.exists()) {
                val tmp=File(c.cacheDir,"$name.tmp")
                c.assets.open(name).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                check(tmp.renameTo(file))
            }
            return file.absolutePath
        }
        detector=FaceDetectorYN.create(model("face_detection_yunet_2023mar.onnx"),"",Size(320.0,320.0),.88f,.3f,10)
        recognizer=FaceRecognizerSF.create(model("face_recognition_sface_2021dec.onnx"),"")
    }
    @Synchronized fun read(frame:Bitmap):FaceSample? {
        val rgba=Mat();val bgr=Mat();val faces=Mat();val aligned=Mat();val output=Mat()
        try {
            Utils.bitmapToMat(frame,rgba)
            Imgproc.cvtColor(rgba,bgr,Imgproc.COLOR_RGBA2BGR)
            detector.detect(bgr,faces)
            if(faces.rows()!=1) return null
            val row=FloatArray(15)
            faces.get(0,0,row)
            if(row[2]<110 || row[0]<0 || row[1]<0 || row[2]+row[0]>320 || row[3]+row[1]>320) return null
            val span=row[6]-row[4]
            if(span<35) return null
            val turn=(row[8]-(row[4]+row[6])/2)/span
            recognizer.alignCrop(bgr,faces,aligned)
            recognizer.feature(aligned,output)
            val vector=FloatArray(128)
            output.get(0,0,vector)
            return FaceSample(turn,vector)
        } finally {
            listOf(rgba,bgr,faces,aligned,output).forEach { it.release() }
        }
    }
}
