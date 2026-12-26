package com.arrivaldesk.capture

import android.graphics.Bitmap
import java.util.Locale
import kotlin.math.roundToInt

data class FrameQuality(val sharpness:Double,val brightness:Double,val contrast:Int) {
    companion object {
        /** Contrast-dependent variance of Laplacian; relative diagnostic, not a universal focus test. */
        fun measure(gray:IntArray,w:Int,h:Int):FrameQuality{
            if(w<3||h<3||gray.size!=w*h)return FrameQuality(0.0,0.0,0)
            val hist=IntArray(256);var sum=0.0
            for(v in gray){val x=v.coerceIn(0,255);hist[x]++;sum+=x}
            fun percentile(n:Int):Int{var count=0;for(i in hist.indices){count+=hist[i];if(count>=n)return i};return 255}
            var lapSum=0.0;var squared=0.0;var count=0
            for(y in 1 until h-1)for(x in 1 until w-1){
                val i=y*w+x;val lap=4*gray[i]-gray[i-1]-gray[i+1]-gray[i-w]-gray[i+w]
                lapSum+=lap;squared+=lap.toDouble()*lap;count++
            }
            return FrameQuality((squared/count-(lapSum/count)*(lapSum/count)).coerceAtLeast(0.0),sum/gray.size,
                percentile((gray.size*.98).roundToInt().coerceAtLeast(1))-percentile((gray.size*.02).roundToInt().coerceAtLeast(1)))
        }
        fun fromBitmap(b:Bitmap,format:String):FrameQuality{
            val r=GuideSpec.rect(b.width,b.height,format)
            val x=r.left.toInt().coerceIn(0,b.width-1);val y=r.top.toInt().coerceIn(0,b.height-1)
            val w=r.width().roundToInt().coerceIn(1,b.width-x);val h=r.height().roundToInt().coerceIn(1,b.height-y)
            val crop=Bitmap.createBitmap(b,x,y,w,h)
            val sw=160;val sh=(h.toFloat()/w*sw).roundToInt().coerceIn(12,160)
            val scaled=Bitmap.createScaledBitmap(crop,sw,sh,true)
            val pixels=IntArray(sw*sh);scaled.getPixels(pixels,0,sw,0,0,sw,sh)
            for(i in pixels.indices){val p=pixels[i];pixels[i]=((p shr 16 and 255)*77+(p shr 8 and 255)*150+(p and 255)*29) shr 8}
            return measure(pixels,sw,sh)
        }
    }
}
class QualityMetrics{
    private val rows=ArrayDeque<String>()
    @Synchronized fun record(format:String,width:Int,height:Int,q:FrameQuality,focus:String,zoom:Float,ev:Int,stamp:FrameStamp=FrameStamp()){
        if(rows.size>=2000)rows.removeFirst()
        rows.addLast(String.format(Locale.ROOT,"0.5.0,%s,%d,%d,%.2f,%.2f,%d,%s,%.2f,%d,%s,%d,%d",format,width,height,q.sharpness,q.brightness,q.contrast,focus,zoom,ev,stamp.camera,stamp.id,stamp.elapsedMs))
    }
    @Synchronized fun csv()="version,mode,frame_width,frame_height,sharpness,brightness,contrast,focus_mode,zoom_ratio,exposure_index,camera,frame_id,frame_elapsed_ms\n"+rows.joinToString("\n")+"\n"
}
