package com.intramap.data.supabase

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PagedFetchTest {
    @Test
    fun `reads every row even when the server cap is below the page size`() = runBlocking {
        val table = (1..2350).toList()
        val rows = fetchAllRows(pageSize = 1000) { from, to ->
            table.drop(from.toInt()).take(minOf(to - from + 1, 500L).toInt())
        }
        assertEquals(table, rows)
    }
}
