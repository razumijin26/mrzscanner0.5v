package com.arrivaldesk.capture

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.Socket
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class PreviewServerTest {
    data class Response(val status:Int,val headers:Map<String,String>,val body:ByteArray)
    private fun call(s:LocalPreviewServer,path:String,auth:String?=s.code,body:String?=null,extra:String="",host:String=s.host):Response{
        return Socket("127.0.0.1",s.host.substringAfterLast(':').toInt()).use{socket->
            socket.soTimeout=3000
            val msg=buildString{
                append(if(body==null)"GET " else "POST ");append("$path HTTP/1.1\r\nHost: $host\r\n")
                if(auth!=null)append("Authorization: Bearer $auth\r\n")
                if(body!=null)append("Content-Type: text/plain\r\nContent-Length: ${body.toByteArray().size}\r\n")
                append(extra);append("\r\n");if(body!=null)append(body)
            }
            socket.getOutputStream().write(msg.toByteArray());socket.getOutputStream().flush()
            val response=socket.getInputStream().readBytes()
            val raw=response.toString(Charsets.ISO_8859_1);val cut=raw.indexOf("\r\n\r\n");check(cut>=0)
            val lines=raw.substring(0,cut).split("\r\n")
            Response(lines[0].split(" ")[1].toInt(),lines.drop(1).associate{it.substringBefore(':').lowercase() to it.substringAfter(':').trim()},response.copyOfRange(cut+4,response.size))
        }
    }
    private fun server(control:(RemoteCommand)->Boolean={true})=LocalPreviewServer(
        InetAddress.getByName("127.0.0.1"),0,mapOf("/" to ("text/html" to "Lab".toByteArray())),control)
    @Test fun pairingAndFrameDelivery(){
        server().use{s->
            s.start();assertEquals(12,s.code.length)
            assertEquals(200,call(s,"/",null).status)
            assertEquals(401,call(s,"/api/frame",null).status)
            s.updateFrame(byteArrayOf(1),1,1)
            assertFalse(s.connected)
            assertEquals(204,call(s,"/api/frame").status)
            assertTrue(s.connected)
            s.updateState("{\"mode\":\"TD3\"}")
            assertEquals("{\"mode\":\"TD3\"}",call(s,"/api/state").body.toString(Charsets.UTF_8))
            // A real, independently decoded 16x16 synthetic JPEG. No desktop-only APIs.
            val bytes=Base64.getDecoder().decode(
                "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAYEBQYFBAYGBQYHBwYIChAKCgkJChQODwwQFxQYGBcUFhYaHSUfGhsjHBYWICwgIyYnKSopGR8tMC0oMCUoKSj/wAALCAAQABABAREA/8QAFQABAQAAAAAAAAAAAAAAAAAAAAH/xAAeEAABAgcBAAAAAAAAAAAAAAASERMVIThBYWaEk//aAAgBAQAAPwCVD67Aet9/zEWcqVkmqH12A9b7/mIs5UrJNUPrsB633/MRZypWSaofXYD1vv8AmIs5UrJP/9k="
            )
            assertEquals(0xFF,bytes[0].toInt() and 0xFF)
            assertEquals(0xD8,bytes[1].toInt() and 0xFF)
            s.updateFrame(bytes,16,16,cameraGeneration=7)
            val r=call(s,"/api/frame")
            assertEquals(200,r.status);assertArrayEquals(bytes,r.body)
            assertEquals("16",r.headers["x-frame-width"])
            assertEquals("16",r.headers["x-frame-height"])
            assertEquals("7",r.headers["x-camera-generation"])
            assertEquals("image/jpeg",r.headers["content-type"])
            assertEquals("no-store, max-age=0",r.headers["cache-control"])
            assertEquals(204,call(s,"/api/frame?after=${r.headers["x-frame-seq"]}").status)
            s.updateFrame(bytes,16,16,true)
            val crop=call(s,"/api/crop")
            assertEquals(200,crop.status);assertArrayEquals(bytes,crop.body)
            s.clearCrop();assertEquals("1",call(s,"/api/crop").headers["x-frame-cleared"])
            s.clearFrames();assertEquals(204,call(s,"/api/frame").status)
        }
    }
    @Test fun remoteCommandsAndRejections(){
        val last=AtomicReference<RemoteCommand>()
        server{last.set(it);true}.use{s->
            s.start()
            assertEquals(401,call(s,"/api/control",null,"focus,.2,.8").status)
            assertNull(last.get())
            assertEquals(202,call(s,"/api/control",body="focus,.2,.8").status)
            assertEquals(RemoteCommand("focus",x=.2f,y=.8f),last.get())
            assertEquals(400,call(s,"/api/control",body="focus,NaN,1").status)
            assertEquals(400,call(s,"/api/control",body="focus,2,1").status)
            assertEquals(400,call(s,"/api/control",body="shell,command").status)
            assertEquals(403,call(s,"/api/control",body="auto",extra="Origin: https://other.example\r\n").status)
            assertEquals(400,call(s,"/api/state",host="evil.example").status)
            assertEquals(RemoteCommand("focus",x=.2f,y=.8f),last.get())
            assertEquals(202,call(s,"/api/control",body="focus,.2,.8,7").status)
            assertEquals(RemoteCommand("focus",x=.2f,y=.8f,cameraGeneration=7),last.get())
            assertEquals(400,call(s,"/api/control",body="focus,.2,.8,-1").status)
            assertEquals(400,call(s,"/api/control",body="camera,side").status)
            for(c in listOf("camera,front","camera,rear","lock","auto","zoom,2","ev,-1","manual,.5","torch,on","assist,off","mode,Portrait","engine,OCR-B","scan,pause","next","disconnect")){
                assertEquals(c,202,call(s,"/api/control",body=c).status)
            }
        }
    }
    @Test fun invalidPairAttemptsAreBounded(){
        server().use{s->s.start();repeat(12){assertEquals(401,call(s,"/api/state","wrong").status)}
            assertEquals(429,call(s,"/api/state").status);assertFalse(s.connected)}
    }
    @Test fun expirationAndClose(){
        val tick=AtomicLong(1)
        LocalPreviewServer(InetAddress.getByName("127.0.0.1"),0,emptyMap(),{true},{tick.get()},100,20).use{s->
            s.start();assertEquals(200,call(s,"/api/state").status);assertTrue(s.connected)
            tick.set(22);assertFalse(s.connected);tick.set(102);assertFalse(s.running)
        }
        val s=server();s.start();s.close();assertFalse(s.running)
        assertTrue(runCatching{call(s,"/api/state")}.isFailure)
    }
    @Test fun profileTransferAndAck(){
        server().use{s->
            s.start()
            assertEquals(401,call(s,"/api/profile",null).status)
            assertEquals(204,call(s,"/api/profile").status)
            val json="{\"schema_version\":\"1.1\",\"profile_id\":\"synthetic-1\"}".toByteArray()
            val jpeg=byteArrayOf(0xff.toByte(),0xd8.toByte(),0xff.toByte(),0xd9.toByte())
            assertTrue(s.outbox.offer(ProfileOutbox.Snapshot("synthetic-1",json,jpeg)))
            assertArrayEquals(json,call(s,"/api/profile").body)
            assertArrayEquals(json,call(s,"/api/profile").body)
            assertEquals(401,call(s,"/api/profile-portrait?id=synthetic-1",null).status)
            assertEquals(404,call(s,"/api/profile-portrait?id=other").status)
            assertArrayEquals(jpeg,call(s,"/api/profile-portrait?id=synthetic-1").body)
            assertEquals(403,call(s,"/api/profile-ack",body="synthetic-1",extra="Origin: https://other.example\r\n").status)
            assertEquals(409,call(s,"/api/profile-ack",body="other").status)
            assertEquals(200,call(s,"/api/profile-ack",body="synthetic-1").status)
            assertEquals(200,call(s,"/api/profile-ack",body="synthetic-1").status)
            assertEquals(204,call(s,"/api/profile").status)
            assertEquals(404,call(s,"/api/profile-portrait?id=synthetic-1").status)
            assertEquals(202,call(s,"/api/control",body="publish").status)
            assertEquals(202,call(s,"/api/control",body="retake").status)
        }
    }
}
