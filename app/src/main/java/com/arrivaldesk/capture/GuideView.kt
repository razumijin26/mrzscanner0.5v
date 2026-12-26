package com.arrivaldesk.capture

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.min

object GuideSpec {
    fun rect(width: Int,height:Int,format:String):RectF{
        val w=width*0.92f
        val ratio=when(format){"TD1"->4.1f;"TD2"->6f;"TD3"->7f;else->4.6f}
        val h=min(height*0.86f,w/ratio)
        return if(format=="Barcode"||format=="Portrait") RectF(width*.09f,height*.12f,width*.91f,height*.88f)
        else RectF((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2)
    }
}
class GuideView(context:Context):View(context){
    var format="Auto";set(value){field=value;invalidate()}
    var ready=false;set(value){field=value;invalidate()}
    var orientation=PreviewOrientation();set(value){field=value;invalidate()}
    var crosshair=true;set(value){field=value;invalidate()}
    fun analysisPoint(x:Float,y:Float):UnitPoint?=orientation.bounds(width.toFloat(),height.toFloat()).fromDisplay(x,y)?.let(orientation::inverse)
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private var focusX=.5f;private var focusY=.5f;private var focusUntil=0L
    fun markFocus(x:Float,y:Float){focusX=x;focusY=y;focusUntil=android.os.SystemClock.elapsedRealtime()+1600;invalidate();postInvalidateDelayed(1610)}
    override fun onDraw(c:Canvas){
        super.onDraw(c)
        if(width<=0||height<=0)return
        val bounds=orientation.bounds(width.toFloat(),height.toFloat())
        val raw=GuideSpec.rect(width,height,format)
        val vertices=listOf(UnitPoint(raw.left/width,raw.top/height),UnitPoint(raw.right/width,raw.top/height),
            UnitPoint(raw.left/width,raw.bottom/height),UnitPoint(raw.right/width,raw.bottom/height))
            .map{bounds.toDisplay(orientation.forward(it))}
        val r=RectF(vertices.minOf{it.x},vertices.minOf{it.y},vertices.maxOf{it.x},vertices.maxOf{it.y})
        p.color=0x66000000;p.style=Paint.Style.FILL
        c.drawRect(0f,0f,width.toFloat(),r.top,p);c.drawRect(0f,r.bottom,width.toFloat(),height.toFloat(),p)
        c.drawRect(0f,r.top,r.left,r.bottom,p);c.drawRect(r.right,r.top,width.toFloat(),r.bottom,p)
        p.style=Paint.Style.STROKE;p.strokeWidth=3f*resources.displayMetrics.density
        p.color=if(ready)Color.rgb(45,224,140)else Color.rgb(255,190,72)
        c.drawRoundRect(r,8f,8f,p)
        p.style=Paint.Style.FILL;p.textSize=14f*resources.displayMetrics.scaledDensity
        val label=if(format=="Portrait")"Center one document portrait" else if(format=="Barcode")"Place QR / barcode in view" else if(ready)"Candidate ready — verify" else "Align all MRZ lines · $format"
        c.drawText(label,r.left+6f,(r.top-8f).coerceAtLeast(p.textSize),p)
        if(crosshair){
            p.style=Paint.Style.STROKE;p.strokeWidth=2f*resources.displayMetrics.density;p.color=0xBBFFFFFF.toInt()
            val center=bounds.toDisplay(UnitPoint(.5f,.5f));val d=10f*resources.displayMetrics.density
            c.drawLine(center.x-d,center.y,center.x+d,center.y,p);c.drawLine(center.x,center.y-d,center.x,center.y+d,p)
        }
        if(android.os.SystemClock.elapsedRealtime()<focusUntil){
            p.style=Paint.Style.STROKE;p.strokeWidth=2f*resources.displayMetrics.density;p.color=Color.YELLOW
            val f=24f*resources.displayMetrics.density
            val point=bounds.toDisplay(orientation.forward(UnitPoint(focusX,focusY)));val x=point.x;val y=point.y
            c.drawRect(x-f,y-f,x+f,y+f,p)
        }
    }
}
