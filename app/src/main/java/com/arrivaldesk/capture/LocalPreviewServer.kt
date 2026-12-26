package com.arrivaldesk.capture

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Pure JVM protocol, deliberately local and lab-only. Never stores a JPEG on disk. */
data class PreviewFrame(val sequence:Long,val width:Int,val height:Int,val jpeg:ByteArray,val cameraGeneration:Int=0)

data class RemoteCommand(val name:String,val value:String="",val x:Float=0.5f,val y:Float=0.5f,val cameraGeneration:Int?=null) {
    companion object {
        fun parse(input:String):RemoteCommand? {
            val p=input.trim().split(',')
            fun number(s:String)=s.toFloatOrNull()?.takeIf{it.isFinite()}
            return when(p.firstOrNull()){
                "focus" -> if(p.size==3||p.size==4) {
                    val x=number(p[1]);val y=number(p[2])
                    val g=if(p.size==4)p[3].toIntOrNull()?.takeIf{it>=0}else null
                    if(x!=null&&y!=null&&x in 0f..1f&&y in 0f..1f&&(p.size==3||g!=null))RemoteCommand("focus",x=x,y=y,cameraGeneration=g)else null
                }else null
                "refocus","lock","auto","next","disconnect","publish","retake" -> if(p.size==1)RemoteCommand(p[0])else null
                "zoom","manual","ev" -> if(p.size==2&&number(p[1])!=null)RemoteCommand(p[0],p[1])else null
                "torch","assist" -> if(p.size==2&&p[1] in listOf("on","off"))RemoteCommand(p[0],p[1])else null
                "camera" -> if(p.size==2&&p[1] in listOf("rear","front"))RemoteCommand("camera",p[1])else null
                "scan" -> if(p.size==2&&p[1] in listOf("start","pause"))RemoteCommand(p[0],p[1])else null
                "mode" -> if(p.size==2&&p[1] in listOf("Auto","TD3","TD2","TD1","Barcode","Portrait"))RemoteCommand(p[0],p[1])else null
                "engine" -> if(p.size==2&&p[1] in listOf("Adaptive","Grid","Grid flat","OCR-B","ML Kit"))RemoteCommand(p[0],p[1])else null
                else->null
            }
        }
    }
}

class LocalPreviewServer(
    address:InetAddress, port:Int,
    private val assets:Map<String,Pair<String,ByteArray>>,
    private val control:(RemoteCommand)->Boolean,
    private val clock:()->Long={System.nanoTime()/1_000_000L},
    private val lifetimeMs:Long=30*60_000L,
    private val idleMs:Long=120_000L
):AutoCloseable {
    private val server=ServerSocket().apply { reuseAddress=true;bind(InetSocketAddress(address,port),8);soTimeout=1000 }
    val host="${address.hostAddress}:${server.localPort}"
    val url="http://$host"
    // 12 independent base32 characters (~60 bits); expires, with a global invalid-auth limit.
    val code:String=SecureRandom().let{r->(1..12).map{"ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[r.nextInt(32)]}.joinToString("")}
    private val started=clock()
    private val lastContact=AtomicLong(0)
    private val client=AtomicReference<InetAddress?>(null)
    private val badAuth=AtomicInteger(0)
    private val sockets=ConcurrentHashMap.newKeySet<Socket>()
    private val workers=ThreadPoolExecutor(3,3,0L,TimeUnit.MILLISECONDS,ArrayBlockingQueue(4))
    val outbox=ProfileOutbox()
    private val sequence=AtomicLong()
    private val latest=AtomicReference<PreviewFrame?>()
    private val crop=AtomicReference<PreviewFrame?>()
    private val state=AtomicReference("{}".toByteArray(Charsets.UTF_8))
    @Volatile private var closed=false
    val running:Boolean get()=!closed&&clock()-started<lifetimeMs
    val connected:Boolean get()=running&&client.get()!=null&&clock()-lastContact.get()<idleMs
    private val acceptor=Thread({acceptLoop()},"arrival-preview-listener").apply{isDaemon=true}
    fun start(){acceptor.start()}
    fun updateState(json:String){if(!closed)state.set(json.toByteArray(Charsets.UTF_8))}
    fun updateFrame(bytes:ByteArray,width:Int,height:Int,isCrop:Boolean=false,cameraGeneration:Int=0){
        if(!connected||bytes.isEmpty()||bytes.size>2_000_000)return
        val packet=PreviewFrame(sequence.incrementAndGet(),width,height,bytes,cameraGeneration)
        val target=if(isCrop)crop else latest
        target.set(packet)
        if(closed)target.compareAndSet(packet,null)
    }
    fun clearCrop(){crop.set(null)}
    fun clearFrames(){latest.set(null);crop.set(null)}
    private fun acceptLoop(){
        try{
            while(running){
                if(client.get()!=null&&clock()-lastContact.get()>=idleMs)break
                val s=try{server.accept()}catch(_:java.net.SocketTimeoutException){continue}
                s.soTimeout=1800
                sockets.add(s)
                try{workers.execute{try{s.use{serve(it)}}catch(_:Exception){}finally{sockets.remove(s)}}}
                catch(_:java.util.concurrent.RejectedExecutionException){runCatching{s.close()};sockets.remove(s)}
            }
        }catch(_:Exception){}finally{close()}
    }
    private fun line(input:BufferedInputStream):String?{
        val b=ByteArrayOutputStream()
        while(b.size()<4096){
            val c=input.read()
            if(c==-1)return if(b.size()==0)null else throw IllegalArgumentException("truncated")
            if(c==10)return b.toString("US-ASCII").removeSuffix("\r")
            if(c<32&&c!=13&&c!=9||c>126)throw IllegalArgumentException("invalid bytes")
            b.write(c)
        }
        throw IllegalArgumentException("line too long")
    }
    private fun serve(s:Socket){
        val input=BufferedInputStream(s.getInputStream())
        val request=line(input)?.split(' ')?:return
        if(request.size!=3||request[2] !in listOf("HTTP/1.1","HTTP/1.0")){respond(s,400);return}
        val method=request[0];val target=request[1]
        val headers=mutableMapOf<String,String>()
        var total=0
        for(i in 0..40){
            val h=line(input)?:return
            if(h.isEmpty())break
            total+=h.length
            if(i==40||total>12_000){respond(s,400);return}
            val colon=h.indexOf(':')
            if(colon<=0){respond(s,400);return}
            val name=h.substring(0,colon).lowercase(Locale.ROOT)
            if(headers.put(name,h.substring(colon+1).trim())!=null){respond(s,400);return}
        }
        if(!running||(client.get()!=null&&clock()-lastContact.get()>=idleMs)){respond(s,410);return}
        if(headers["host"]!=host||headers.containsKey("transfer-encoding")){
            respond(s,400);return
        }
        val origin=headers["origin"]
        if(origin!=null&&origin!=url){respond(s,403);return}
        if(headers["sec-fetch-site"]=="cross-site"){respond(s,403);return}
        if(method=="GET"&&assets.containsKey(target)){
            val (type,bytes)=assets.getValue(target);respond(s,200,type,bytes);return
        }
        if(!target.startsWith("/api/")){respond(s,404);return}
        if(badAuth.get()>=12){respond(s,429);return}
        val supplied=headers["authorization"]?.removePrefix("Bearer ")?.takeIf{headers["authorization"]?.startsWith("Bearer ")==true} ?: ""
        if(!MessageDigest.isEqual(supplied.toByteArray(Charsets.UTF_8),code.toByteArray(Charsets.UTF_8))){
            badAuth.incrementAndGet();respond(s,401);return
        }
        if(client.get()==null)client.compareAndSet(null,s.inetAddress)
        if(client.get()!=s.inetAddress){respond(s,403);return}
        lastContact.set(clock())
        when{
            method=="GET"&&target=="/api/profile"->{
                val json=outbox.json()
                if(json==null)respond(s,204)else respond(s,200,"application/json; charset=utf-8",json)
            }
            method=="GET"&&target.startsWith("/api/profile-portrait?id=")->{
                val id=target.substringAfter("?id=")
                val bytes=outbox.portrait(id)
                if(bytes==null)respond(s,404)else respond(s,200,"image/jpeg",bytes)
            }
            method=="POST"&&target=="/api/profile-ack"->{
                if(headers["content-type"]?.startsWith("text/plain")!=true){respond(s,415);return}
                val n=headers["content-length"]?.toIntOrNull()
                if(n==null||n !in 1..80){respond(s,400);return}
                val bytes=ByteArray(n);var offset=0
                while(offset<n){val got=input.read(bytes,offset,n-offset);if(got<0)return;offset+=got}
                if(outbox.acknowledge(bytes.toString(Charsets.UTF_8)))respond(s,200,"text/plain","ACK".toByteArray())else respond(s,409)
            }
            method=="GET"&&target=="/api/state"->respond(s,200,"application/json; charset=utf-8",state.get())
            method=="GET"&&(target=="/api/frame"||target.startsWith("/api/frame?after="))->sendFrame(s,target,latest.get())
            method=="GET"&&(target=="/api/crop"||target.startsWith("/api/crop?after="))->sendFrame(s,target,crop.get())
            method=="POST"&&target=="/api/control"->{
                if(headers["content-type"]?.startsWith("text/plain")!=true){respond(s,415);return}
                val n=headers["content-length"]?.toIntOrNull()
                if(n==null||n !in 1..128){respond(s,400);return}
                val bytes=ByteArray(n);var offset=0
                while(offset<n){val got=input.read(bytes,offset,n-offset);if(got<0)return;offset+=got}
                val cmd=RemoteCommand.parse(bytes.toString(Charsets.UTF_8))
                if(cmd==null){respond(s,400);return}
                if(control(cmd))respond(s,202,"text/plain", "Queued".toByteArray())else respond(s,409)
            }
            else->respond(s,404)
        }
    }
    private fun sendFrame(s:Socket,target:String,frame:PreviewFrame?){
        val after=if(target.contains('?'))target.substringAfter("?after=").toLongOrNull()?:-1 else -1
        if(frame==null){respond(s,204,extra="X-Frame-Cleared: 1\r\n");return}
        if(frame.sequence<=after){respond(s,204);return}
        respond(s,200,"image/jpeg",frame.jpeg,"X-Frame-Seq: ${frame.sequence}\r\nX-Frame-Width: ${frame.width}\r\nX-Frame-Height: ${frame.height}\r\nX-Camera-Generation: ${frame.cameraGeneration}\r\n")
    }
    private fun respond(s:Socket,status:Int,type:String="text/plain; charset=utf-8",bytes:ByteArray=ByteArray(0),extra:String=""){
        val reason=when(status){200->"OK";202->"Accepted";204->"No Content";400->"Bad Request";401->"Unauthorized";403->"Forbidden";404->"Not Found";409->"Conflict";410->"Gone";415->"Unsupported Media Type";429->"Too Many Requests";else->"Error"}
        val out=s.getOutputStream()
        out.write(("HTTP/1.1 $status $reason\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\nCache-Control: no-store, max-age=0\r\nPragma: no-cache\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' blob:; connect-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'none'\r\n$extra\r\n").toByteArray(Charsets.US_ASCII))
        if(!closed)out.write(bytes)
        out.flush()
    }
    @Synchronized override fun close(){
        if(closed)return
        closed=true;outbox.clear();clearFrames();state.set("{}".toByteArray());client.set(null)
        runCatching{server.close()};sockets.forEach{runCatching{it.close()}};sockets.clear();workers.shutdownNow()
    }
}
