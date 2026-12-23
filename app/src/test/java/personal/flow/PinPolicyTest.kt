package personal.flow

import org.junit.Assert.*
import org.junit.Test

class PinPolicyTest {
    @Test fun leadingZerosAreDigits() {
        assertTrue(PinPolicy.complete("0000"))
        assertTrue(PinPolicy.complete("0123"))
        assertTrue(PinPolicy.complete("9876"))
    }
    @Test fun partialInputCannotUnlock() {
        for (value in listOf("", "0", "01", "123")) {
            assertTrue(PinPolicy.accepts(value))
            assertFalse(PinPolicy.complete(value))
        }
    }
    @Test fun rejectsLongOrMixedInput() {
        for (value in listOf("12345","123456","1a23","-123"," 123","12.3","123\n")) {
            assertFalse(PinPolicy.accepts(value))
            assertFalse(PinPolicy.complete(value))
        }
    }
}
