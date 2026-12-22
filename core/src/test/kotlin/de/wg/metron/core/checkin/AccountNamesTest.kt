// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.checkin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** All names here are invented. */
class AccountNamesTest {
    private val sync = "com.example.provider/com.example"

    @Test
    fun theAccountIsCutFromSyncsTheirWakelocksAndJobs() {
        val account = "person@example.org"
        val dirty = listOf(
            """9,10101,l,sy,"$sync/$account",12,1,-1,-1""",
            """9,1000,l,wl,*sync*/$sync/$account,0,f,0,0,0,0,12,p,1,0,0,0""",
            """9,1000,l,jb,"@SyncManager@$sync/$account:android",12,1,-1,-1""",
            """9,1000,l,jbc,"@SyncManager@$sync/$account:android",0,1,0,0""",
            """9,1000,l,wl,*job*/@SyncManager@$sync/$account:android#4711,0,f,0,0,0,0,12,p,1,0,0,0""",
        )
        val clean = listOf(
            """9,10101,l,sy,"$sync",12,1,-1,-1""",
            """9,1000,l,wl,*sync*/$sync,0,f,0,0,0,0,12,p,1,0,0,0""",
            """9,1000,l,jb,"@SyncManager@$sync:android",12,1,-1,-1""",
            """9,1000,l,jbc,"@SyncManager@$sync:android",0,1,0,0""",
            """9,1000,l,wl,*job*/@SyncManager@$sync:android#4711,0,f,0,0,0,0,12,p,1,0,0,0""",
        )
        assertEquals(clean.joinToString("\n"), withoutAccountNames(dirty.joinToString("\n")))
    }

    @Test
    fun anAccountNameWithCommasQuotesAndSlashesGoesAsAWhole() {
        val line = """9,10101,l,sy,"$sync/Doe, "Jo" /home <jo@example.org>",12,1,-1,-1"""
        val clean = withoutAccountNames(line)
        assertEquals("""9,10101,l,sy,"$sync",12,1,-1,-1""", clean)
        assertFalse("example.org" in clean)
    }

    @Test
    fun namesWithoutAnAccountStayAsTheyAre() {
        val text = listOf(
            """9,10101,l,sy,"$sync",12,1,-1,-1""",
            """9,1000,l,wl,*sync*/$sync,0,f,0,0,0,0,12,p,1,0,0,0""",
            """9,10102,l,jb,"com.example.app/.UploadService",12,1,-1,-1""",
            """9,10102,l,wl,*job*/com.example.app/.UploadService#3,0,f,0,0,0,0,12,p,1,0,0,0""",
            """9,10102,l,wl,com.example/a/b/c,0,f,0,0,0,0,12,p,1,0,0,0""",
            """9,0,i,uid,10101,org.example.app""",
            "",
        ).joinToString("\n")
        assertEquals(text, withoutAccountNames(text))
    }
}
