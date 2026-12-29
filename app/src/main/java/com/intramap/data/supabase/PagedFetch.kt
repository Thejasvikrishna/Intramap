package com.intramap.data.supabase

/**
 * PostgREST caps the rows returned by one request (1000 by default on Supabase) without
 * reporting an error, so large tables must be read in ranges. Stops only on an empty page,
 * which stays correct when the server cap is lower than [pageSize].
 */
internal suspend fun <T> fetchAllRows(pageSize: Long = 1000, fetch: suspend (from: Long, to: Long) -> List<T>): List<T> {
    val rows = ArrayList<T>()
    while (true) {
        val page = fetch(rows.size.toLong(), rows.size + pageSize - 1)
        if (page.isEmpty()) return rows
        rows.addAll(page)
    }
}
