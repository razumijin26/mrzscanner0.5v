package com.arrivaldesk.capture

import org.junit.Assert.*
import org.junit.Test

class OrientationTest{
    @Test fun allDisplayTransformsRoundTrip(){
        for(r in listOf(0,90,180,270))for(m in listOf(false,true))for(f in listOf(false,true)){
            val o=PreviewOrientation(m,f,r)
            for(p in listOf(UnitPoint(0f,0f),UnitPoint(1f,1f),UnitPoint(.17f,.83f),UnitPoint(.75f,.25f),UnitPoint(.5f,.5f))){
                val q=o.inverse(o.forward(p));assertEquals(p.x,q.x,1e-6f);assertEquals(p.y,q.y,1e-6f)
                val b=o.bounds(1776f,1080f);val d=b.toDisplay(o.forward(p));val back=o.inverse(b.fromDisplay(d.x,d.y)!!)
                assertEquals(p.x,back.x,1e-5f);assertEquals(p.y,back.y,1e-5f)
            }
        }
    }
    @Test fun expectedCornersAndFrontMetering(){
        val p=UnitPoint(.1f,.2f)
        val r=PreviewOrientation(rotation=90).forward(p)
        assertEquals(.8f,r.x,1e-6f);assertEquals(.1f,r.y,1e-6f)
        val flip=PreviewOrientation(mirror=true,flip=true).forward(p)
        assertEquals(.9f,flip.x,1e-6f);assertEquals(.8f,flip.y,1e-6f)
        assertEquals(.9f,PreviewOrientation.nativeMetering(p,true).x,1e-6f)
        assertEquals(.1f,PreviewOrientation.nativeMetering(p,false).x,1e-6f)
        assertEquals(-1f,PreviewOrientation().nativeScaleX(true),0f)
        assertEquals(1f,PreviewOrientation(mirror=true).nativeScaleX(true),0f)
        assertEquals(-1f,PreviewOrientation(mirror=true).nativeScaleX(false),0f)
    }
    @Test fun quarterTurnFitsAndRejectsBlackBars(){
        val b=PreviewOrientation(rotation=90).bounds(1600f,900f)
        assertEquals(900f,b.height,.01f);assertEquals(506.25f,b.width,.01f)
        assertNull(b.fromDisplay(0f,450f))
        val c=b.fromDisplay(800f,450f)!!;assertEquals(.5f,c.x,1e-6f);assertEquals(.5f,c.y,1e-6f)
    }
    @Test fun schedulePreservesAllReadersAndTagsBothExports(){
        val order=RecognitionSchedule.mrzOrder(true)
        assertEquals("ML Kit",order.first());assertEquals(setOf("ML Kit","OCR-B","Grid","Grid flat"),order.toSet())
        assertTrue(RecognitionSchedule.fallbackDelay("Auto")>RecognitionSchedule.fallbackDelay("Barcode"))
        val stamp=FrameStamp("front",12,345)
        val scan=ScanMetrics();scan.record("Auto","ML Kit",24,true,stamp=stamp)
        val quality=QualityMetrics();quality.record("Auto",640,480,FrameQuality(12.0,23.0,45),"Continuous",1f,0,stamp)
        for(csv in listOf(scan.csv(),quality.csv())){assertTrue(csv.lines()[0].endsWith("camera,frame_id,frame_elapsed_ms"));assertTrue(csv.lines()[1].endsWith(",front,12,345"))}
    }
}
