package com.arrivaldesk.capture

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.TorchState
import androidx.camera.view.PreviewView
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** All camera-control requests run on the Android main thread. Recognition stays independent. */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
class CameraTuning(private val preview:PreviewView,private val ui:Executor,private val changed:()->Unit) {
    private var camera:Camera?=null
    private var front=false
    var autofocusSupported=false;private set
    private var operation=0L
    @Volatile var mode="Continuous";private set
    @Volatile var outcome="Waiting for camera";private set
    @Volatile var lastFocusMs=0L;private set
    var minZoom=1f;private set
    var maxZoom=1f;private set
    var exposureMin=0;private set
    var exposureMax=0;private set
    var exposureStep=0f;private set
    var torchSupported=false;private set
    var manualMax=0f;private set
    var manualFraction=0.5f;private set
    val manualSupported get()=manualMax>0f
    val zoom get()=camera?.cameraInfo?.zoomState?.value?.zoomRatio?:1f
    val exposure get()=camera?.cameraInfo?.exposureState?.exposureCompensationIndex?:0
    val torch get()=camera?.cameraInfo?.torchState?.value==TorchState.ON
    val ready get()=camera!=null

    fun attach(c:Camera,isFront:Boolean=false){
        camera=c;front=isFront;operation++;mode="Continuous";manualFraction=.5f;outcome="Continuous autofocus requested"
        autofocusSupported=runCatching{
            val info=Camera2CameraInfo.from(c.cameraInfo)
            val modes=info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?:intArrayOf()
            val regions=info.getCameraCharacteristic(CameraCharacteristics.CONTROL_MAX_REGIONS_AF)?:0
            regions>0 && modes.any{it==CaptureRequest.CONTROL_AF_MODE_AUTO||it==CaptureRequest.CONTROL_AF_MODE_MACRO||
                it==CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE||it==CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO}
        }.getOrDefault(false)
        if(!autofocusSupported){mode="No tap AF";outcome="Fixed focus or tap autofocus not supported"}
        val z=c.cameraInfo.zoomState.value
        minZoom=z?.minZoomRatio?:1f;maxZoom=z?.maxZoomRatio?:1f
        val e=c.cameraInfo.exposureState
        exposureMin=e.exposureCompensationRange.lower;exposureMax=e.exposureCompensationRange.upper;exposureStep=e.exposureCompensationStep.toFloat().takeIf{it.isFinite()}?:0f
        torchSupported=c.cameraInfo.hasFlashUnit()
        manualMax=runCatching{
            val info=Camera2CameraInfo.from(c.cameraInfo)
            val af=info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?:intArrayOf()
            val caps=info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?:intArrayOf()
            val dist=info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)?:0f
            if(CaptureRequest.CONTROL_AF_MODE_OFF in af&&CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in caps)dist else 0f
        }.getOrDefault(0f).coerceAtLeast(0f)
        changed()
    }
    fun detach(){operation++;camera=null;autofocusSupported=false;manualMax=0f;torchSupported=false;minZoom=1f;maxZoom=1f;exposureMin=0;exposureMax=0;exposureStep=0f;mode="Continuous";outcome="Camera stopped";changed()}
    private fun report(message:String){outcome=message;changed()}
    private fun <T> wait(f:ListenableFuture<T>,id:Long,success:(T)->Unit){
        f.addListener({
            if(id!=operation||camera==null)return@addListener
            try{success(f.get())}catch(_:Exception){report("Camera request interrupted or unavailable")}
        },ui)
    }
    /** Clear only this app's Camera2 overrides, then restore CameraX automatic metering. */
    private fun restoreAutomatic(c:Camera,id:Long,after:()->Unit){
        if(mode!="Manual"){after();return}
        val f=try{Camera2CameraControl.from(c.cameraControl).clearCaptureRequestOptions()}catch(_:Exception){report("Unable to leave manual focus");return}
        wait(f,id){after()}
    }
    fun continuous(){
        val c=camera?:return;val id=++operation;lastFocusMs=SystemClock.elapsedRealtime()
        restoreAutomatic(c,id){
            mode=if(autofocusSupported)"Continuous"else"No tap AF";report("Returning to automatic camera settings…")
            wait(c.cameraControl.cancelFocusAndMetering(),id){report(if(autofocusSupported)"Continuous autofocus requested"else"Tap autofocus unavailable")}
        }
    }
    fun focus(x:Float=.5f,y:Float=.5f,lock:Boolean=false){
        val c=camera?:return
        if(!autofocusSupported){report("Tap autofocus unavailable; adjust document distance");return}
        if(preview.width<=0||preview.height<=0||preview.previewStreamState.value!=PreviewView.StreamState.STREAMING){report("Preview not ready");return}
        val id=++operation;lastFocusMs=SystemClock.elapsedRealtime()
        restoreAutomatic(c,id){
            mode=if(lock)"Locking"else"Refocusing"
            report(if(lock)"Focusing to hold this distance…"else"Refocusing…")
            try{
                val native=PreviewOrientation.nativeMetering(UnitPoint(x.coerceIn(0f,1f),y.coerceIn(0f,1f)),front)
                val point=preview.meteringPointFactory.createPoint(native.x*preview.width,native.y*preview.height,.16f)
                fun action(flags:Int)=FocusMeteringAction.Builder(point,flags).apply{
                    if(lock)disableAutoCancel()else setAutoCancelDuration(3,TimeUnit.SECONDS)
                }.build()
                val afOnly=action(FocusMeteringAction.FLAG_AF)
                if(!c.cameraInfo.isFocusMeteringSupported(afOnly)){mode="Continuous";report("Autofocus region unsupported by this camera");return@restoreAutomatic}
                val afAe=action(FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                val a=if(c.cameraInfo.isFocusMeteringSupported(afAe))afAe else afOnly
                val f=c.cameraControl.startFocusAndMetering(a)
                f.addListener({
                    if(id!=operation||camera!==c)return@addListener
                    try {
                        val ok=f.get().isFocusSuccessful
                        mode=if(lock&&ok)"Locked"else"Continuous"
                        if(lock&&!ok)c.cameraControl.cancelFocusAndMetering()
                        report(if(ok)if(lock)"Focus locked" else "Autofocus confirmed" else "Autofocus not confirmed · reposition or refocus")
                    }catch(_:Exception){mode="Continuous";report("Autofocus interrupted or unavailable")}
                },ui)
            }catch(_:Exception){mode="Continuous";report("Unable to meter focus")}
        }
    }
    fun manual(fraction:Float){
        val c=camera?:return
        if(!manualSupported){report("Manual lens distance not supported");return}
        val id=++operation
        val desired=fraction.coerceIn(0f,1f)
        lastFocusMs=SystemClock.elapsedRealtime()
        // Mark the transition so intervening autofocus requests also clear Camera2 overrides.
        val wasManual=mode=="Manual"
        mode="Manual";report("Setting manual lens focus…")
        fun apply(){
            if(id!=operation||camera!==c)return
            try {
                val options=CaptureRequestOptions.Builder()
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF)
                    .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE,desired*manualMax).build()
                wait(Camera2CameraControl.from(c.cameraControl).setCaptureRequestOptions(options),id){
                    manualFraction=desired;report("Manual focus · ${(desired*100).roundToInt()}% near")
                }
            }catch(_:Exception){report("Manual focus request unavailable")}
        }
        if(wasManual)apply()else wait(c.cameraControl.cancelFocusAndMetering(),id){apply()}
    }
    fun zoom(value:Float){
        val c=camera?:return;if(!value.isFinite())return
        val f=c.cameraControl.setZoomRatio(value.coerceIn(minZoom,maxZoom))
        f.addListener({runCatching{f.get()};changed()},ui)
    }
    fun ev(index:Int){
        val c=camera?:return
        val f=c.cameraControl.setExposureCompensationIndex(index.coerceIn(exposureMin,exposureMax))
        f.addListener({runCatching{f.get()};changed()},ui)
    }
    fun torch(on:Boolean){
        val c=camera?:return;if(!torchSupported)return
        val f=c.cameraControl.enableTorch(on)
        f.addListener({runCatching{f.get()};changed()},ui)
    }
}
