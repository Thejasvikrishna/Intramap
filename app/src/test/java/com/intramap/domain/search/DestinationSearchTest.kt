package com.intramap.domain.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationSearchTest {
    private fun place(id: String, name: String, category: String = "ROOM", keywords: List<String> = emptyList()) =
        MapDestination("node:$id", id, "f1", name, category, keywords = keywords)

    private val all = listOf(
        place("a", "Computer Lab"),
        place("b", "Labour Office"),
        place("c", "Caf\u00e9 Central", "FOOD"),
        place("d", "Main Entrance", "ENTRANCE"),
        place("e", "Room 204", keywords = listOf("physics", "seminar"))
    )

    private fun names(query: String) = rankedDestinationSearch(all, query).map { it.name }

    @Test fun `blank query returns nothing`() = assertTrue(names("   ").isEmpty())

    @Test fun `word order does not matter`() = assertEquals(listOf("Computer Lab"), names("lab computer"))

    @Test fun `whole word beats prefix match`() = assertEquals(listOf("Computer Lab", "Labour Office"), names("lab"))

    @Test fun `accents and case are ignored`() = assertEquals(listOf("Caf\u00e9 Central"), names("CAFE"))

    @Test fun `punctuation is ignored`() = assertEquals(listOf("Room 204"), names("room-204"))

    @Test fun `keywords and category are searchable`() {
        assertEquals(listOf("Room 204"), names("physics"))
        assertEquals(listOf("Main Entrance"), names("entrance"))
    }

    @Test fun `every word must match`() = assertTrue(names("computer zebra").isEmpty())

    @Test fun `limit is applied`() = assertEquals(1, rankedDestinationSearch(all, "lab", 1).size)
}
