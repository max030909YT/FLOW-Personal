package personal.flow
import org.junit.Assert.*
import org.junit.Test

class ArchiveTest {
    private val password="long test password"
    @Test fun roundTrip() {
        val text="тестовая копия"
        val bytes=Archive.pack(password,text)
        assertEquals(text,Archive.unpack(password,bytes))
        assertFalse(bytes.contentEquals(Archive.pack(password,text)))
    }
    @Test fun invalidInput() {
        val bytes=Archive.pack(password,"data")
        assertThrows(javax.crypto.AEADBadTagException::class.java) { Archive.unpack("another password",bytes) }
        bytes[30]=(bytes[30].toInt() xor 1).toByte()
        assertThrows(javax.crypto.AEADBadTagException::class.java) { Archive.unpack(password,bytes) }
        assertThrows(IllegalArgumentException::class.java) { Archive.unpack(password,bytes.take(12).toByteArray()) }
    }
}
