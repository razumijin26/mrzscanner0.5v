package com.arrivaldesk.capture

/** A single bounded immutable pending profile. No files, no camera data in logs. */
class ProfileOutbox {
    data class Snapshot(val id:String,val json:ByteArray,val jpeg:ByteArray?=null)
    private var pending:Snapshot?=null
    private var lastAck:String?=null
    private var closed=false
    private val validId=Regex("[A-Za-z0-9_-]{1,80}")
    @Synchronized fun offer(s:Snapshot):Boolean {
        if (closed||!validId.matches(s.id)||s.json.isEmpty()||s.json.size>600_000||
            (s.jpeg!=null&&(s.jpeg.size !in 4..2_000_000))||pending!=null||lastAck==s.id) return false
        pending=Snapshot(s.id,s.json.copyOf(),s.jpeg?.copyOf())
        return true
    }
    @Synchronized fun json():ByteArray?=pending?.json?.copyOf()
    @Synchronized fun hasPending():Boolean=pending!=null
    @Synchronized fun pendingId():String?=pending?.id
    @Synchronized fun portrait(id:String):ByteArray?=pending?.takeIf{it.id==id}?.jpeg?.copyOf()
    @Synchronized fun acknowledge(id:String):Boolean {
        if(!validId.matches(id))return false
        if(pending?.id==id){pending=null;lastAck=id;return true}
        return lastAck==id
    }
    @Synchronized fun acknowledged(id:String):Boolean=lastAck==id
    @Synchronized fun clear(){closed=true;pending=null;lastAck=null}
}
