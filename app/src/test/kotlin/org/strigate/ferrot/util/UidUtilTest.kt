package org.strigate.ferrot.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UidUtilTest {
    @Test
    fun acceptsGeneratedUidsAndRejectsMalformedDirectoryNames() {
        val uid = UidUtil.generateUid()

        assertTrue(UidUtil.isValid(uid))
        assertFalse(UidUtil.isValid(""))
        assertFalse(UidUtil.isValid("../$uid"))
        assertFalse(UidUtil.isValid(uid.replaceFirst('-', '/')))
        assertFalse(UidUtil.isValid(uid.take(36)))
    }
}
