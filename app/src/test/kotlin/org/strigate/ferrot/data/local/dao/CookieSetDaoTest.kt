package org.strigate.ferrot.data.local.dao

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.strigate.ferrot.data.local.Database
import org.strigate.ferrot.data.local.entity.CookieSetDomainEntity
import org.strigate.ferrot.data.local.entity.CookieSetEntity

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CookieSetDaoTest {
    private lateinit var database: Database

    private lateinit var dao: CookieSetDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<Database>(RuntimeEnvironment.getApplication())
            .setDriver(AndroidSQLiteDriver())
            .build()
        dao = database.cookieSetDao()
    }

    @Test
    fun duplicateDomainReplacesOnlyTheMatchingSetDomain() = runTest {
        val first = insertSet("first", 10L)
        val second = insertSet("second", 20L)
        dao.insertDomains(
            domains = listOf(domain(first, "example.com"), domain(second, "example.com")),
        )

        dao.insertDomains(listOf(domain(first, "example.com").copy(includeSubdomains = false)))

        assertEquals(
            listOf(false),
            dao.getByIdWithDomains(first)!!.domains.map { it.includeSubdomains })
        assertEquals(
            listOf(true),
            dao.getByIdWithDomains(second)!!.domains.map { it.includeSubdomains })
    }

    @Test
    fun deletingSetCascadesDomainsAndPreservesOtherSets() = runTest {
        val first = insertSet("first", 10L)
        val second = insertSet("second", 20L)
        dao.insertDomains(listOf(domain(first, "example.com"), domain(second, "example.com")))

        assertEquals(1, dao.deleteCookieSetById(first))

        assertNull(dao.getByIdWithDomains(first))
        assertEquals(listOf(second), dao.getCookieSetIdsByDomains(listOf("example.com")))
        assertEquals(1, dao.getByIdWithDomains(second)!!.domains.size)
        assertEquals(0, dao.deleteCookieSetById(first))
    }

    @Test
    fun matchingMultipleDomainsReturnsDistinctSetIds() = runTest {
        val first = insertSet("first", 10L)
        val second = insertSet("second", 20L)
        val unrelated = insertSet("unrelated", 30L)
        dao.insertDomains(
            domains = listOf(
                domain(first, "example.com"),
                domain(first, "www.example.com"),
                domain(second, "example.com"),
                domain(unrelated, "other.com"),
            ),
        )

        assertEquals(
            setOf(first, second),
            dao.getCookieSetIdsByDomains(listOf("example.com", "www.example.com")).toSet(),
        )
        assertEquals(2, dao.getCookieSetIdsByDomains(listOf("example.com", "www.example.com")).size)
        assertEquals(emptyList<Long>(), dao.getCookieSetIdsByDomains(listOf("missing.com")))
    }

    @Test
    fun flowReflectsDomainChangesAndUpdatedSetOrdering() = runTest {
        val first = insertSet("first", 10L)
        val second = insertSet("second", 20L)
        val updates = dao.getAllWithDomainsAsFlow().produceIn(backgroundScope)
        assertEquals(listOf(second, first), updates.receive().map { it.cookieSet.id })

        dao.insertDomains(listOf(domain(first, "example.com")))

        val withDomain = updates.receiveAsFlow().first { sets ->
            sets.any { it.cookieSet.id == first && it.domains.isNotEmpty() }
        }
        assertEquals(
            "example.com",
            withDomain.single { it.cookieSet.id == first }.domains.single().domain
        )
        assertEquals(1, dao.updateCookieFilePathById(first, "/new.txt", 30L))
        val updated = updates.receiveAsFlow().first { it.first().cookieSet.id == first }
        assertEquals(listOf(first, second), updated.map { it.cookieSet.id })
        assertEquals("/new.txt", updated.first().cookieSet.cookieFilePath)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun insertSet(name: String, updatedAtMillis: Long): Long = dao.insertCookieSet(
        cookieSet = CookieSetEntity(
            name = name,
            source = "IMPORTED_FILE",
            cookieFilePath = "/$name.txt",
            createdAtMillis = 1L,
            updatedAtMillis = updatedAtMillis,
        ),
    )

    private fun domain(setId: Long, domain: String) = CookieSetDomainEntity(
        cookieSetId = setId,
        domain = domain,
        createdAtMillis = 1L,
    )
}
