package com.arrivaldesk.capture

import org.junit.Assert.*
import org.junit.Test

class ProfileOutboxTest {
    @Test fun immutableBoundedAndIdempotent() {
        val o=ProfileOutbox()
        val json="{}".toByteArray()
        val jpeg=byteArrayOf(1,2,3,4)
        assertTrue(o.offer(ProfileOutbox.Snapshot("p1",json,jpeg)))
        json[0]=0;jpeg[0]=0
        assertArrayEquals("{}".toByteArray(),o.json()!!)
        assertArrayEquals(byteArrayOf(1,2,3,4),o.portrait("p1")!!)
        assertFalse(o.offer(ProfileOutbox.Snapshot("p2","{}".toByteArray())))
        assertFalse(o.acknowledge("wrong"))
        assertTrue(o.hasPending())
        assertTrue(o.acknowledge("p1"));assertTrue(o.acknowledge("p1"))
        assertNull(o.json());assertNull(o.portrait("p1"))
        assertFalse(o.offer(ProfileOutbox.Snapshot("p1","{}".toByteArray())))
        assertTrue(o.offer(ProfileOutbox.Snapshot("p2","{}".toByteArray())))
        assertTrue(o.acknowledge("p1"));assertEquals("p2",o.pendingId())
        o.clear();assertFalse(o.hasPending())
        assertFalse(o.offer(ProfileOutbox.Snapshot("p3","{}".toByteArray())))
    }
    @Test fun rejectsInvalidSizeAndIdentifier() {
        val o=ProfileOutbox()
        assertFalse(o.offer(ProfileOutbox.Snapshot("x/y",byteArrayOf(1))))
        assertFalse(o.offer(ProfileOutbox.Snapshot("x",ByteArray(600001))))
        assertFalse(o.offer(ProfileOutbox.Snapshot("x",byteArrayOf(1),ByteArray(2000001))))
    }
}
