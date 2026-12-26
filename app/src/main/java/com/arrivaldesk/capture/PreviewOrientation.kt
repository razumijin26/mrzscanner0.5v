package com.arrivaldesk.capture

import kotlin.math.min

/** Coordinates belong to upright, unmirrored analysis frames. User orientation is display-only. */
data class UnitPoint(val x:Float,val y:Float)
data class DisplayBounds(val left:Float,val top:Float,val width:Float,val height:Float) {
    fun toDisplay(p:UnitPoint)=UnitPoint(left+p.x*width,top+p.y*height)
    fun fromDisplay(x:Float,y:Float):UnitPoint? {
        if(width<=0||height<=0||x<left||y<top||x>left+width||y>top+height)return null
        return UnitPoint(((x-left)/width).coerceIn(0f,1f),((y-top)/height).coerceIn(0f,1f))
    }
}
data class PreviewOrientation(val mirror:Boolean=false,val flip:Boolean=false,val rotation:Int=0) {
    init { require(rotation in listOf(0,90,180,270)) }
    val quarterTurn get()=rotation==90||rotation==270
    fun forward(p:UnitPoint):UnitPoint{
        val x=if(mirror)1-p.x else p.x
        val y=if(flip)1-p.y else p.y
        return when(rotation){90->UnitPoint(1-y,x);180->UnitPoint(1-x,1-y);270->UnitPoint(y,1-x);else->UnitPoint(x,y)}
    }
    fun inverse(p:UnitPoint):UnitPoint{
        val q=when(rotation){90->UnitPoint(p.y,1-p.x);180->UnitPoint(1-p.x,1-p.y);270->UnitPoint(1-p.y,p.x);else->p}
        return UnitPoint(if(mirror)1-q.x else q.x,if(flip)1-q.y else q.y)
    }
    fun bounds(width:Float,height:Float):DisplayBounds{
        if(width<=0||height<=0)return DisplayBounds(0f,0f,0f,0f)
        val s=scale(width,height)
        val w=(if(quarterTurn)height else width)*s
        val h=(if(quarterTurn)width else height)*s
        return DisplayBounds((width-w)/2,(height-h)/2,w,h)
    }
    fun scale(width:Float,height:Float):Float=if(quarterTurn&&width>0&&height>0)minOf(1f,width/height,height/width)else 1f
    /** CameraX PreviewView's native front image is mirrored; its metering factory already accounts for that. */
    fun nativeScaleX(front:Boolean):Float=if(mirror!=front)-1f else 1f
    companion object {
        fun nativeMetering(p:UnitPoint,front:Boolean)=UnitPoint(if(front)1-p.x else p.x,p.y)
    }
}
data class FrameStamp(val camera:String="rear",val id:Long=0,val elapsedMs:Long=0)
object RecognitionSchedule {
    fun mrzOrder(gridReady:Boolean)=if(gridReady)listOf("ML Kit","OCR-B","ML Kit","Grid flat","ML Kit","Grid")else listOf("ML Kit","OCR-B")
    fun fallbackDelay(mode:String)=if(mode=="Barcode")900L else 2500L
}
