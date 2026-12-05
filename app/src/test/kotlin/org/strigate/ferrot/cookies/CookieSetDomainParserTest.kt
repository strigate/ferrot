package org.strigate.ferrot.cookies

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CookieSetDomainParserTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val parser = CookieSetDomainParser()

    @Test
    fun parseDomainList_normalizesCommaSeparatedDomains() {
        val result = parser.parseDomainList(
            rawDomains = "https://X.com/login, .twitter.com, invalid",
            includeSubdomains = true,
        )

        assertEquals(
            listOf(
                ParsedCookieDomain("x.com", includeSubdomains = true),
                ParsedCookieDomain("twitter.com", includeSubdomains = true),
            ),
            result,
        )
    }

    @Test
    fun parseDomainList_deduplicatesNewlineSeparatedDomains() {
        val result = parser.parseDomainList(
            rawDomains = "Example.com\n.example.com, other.com",
            includeSubdomains = false,
        )

        assertEquals(
            listOf(
                ParsedCookieDomain("example.com", includeSubdomains = false),
                ParsedCookieDomain("other.com", includeSubdomains = false),
            ),
            result,
        )
    }

    @Test
    fun parseNetscapeDomains_returnsEmptyListForMissingFile() {
        val file = temporaryFolder.root.resolve("missing-cookies.txt")

        assertEquals(emptyList<ParsedCookieDomain>(), parser.parseNetscapeDomains(file))
    }

    @Test
    fun parseDomainList_removesPortAndPath() {
        val result = parser.parseDomainList(
            rawDomains = "https://Example.com:8443/login",
            includeSubdomains = true,
        )

        assertEquals(listOf(ParsedCookieDomain("example.com", includeSubdomains = true)), result)
    }

    @Test
    fun parseNetscapeDomains_ignoresCommentsAndIncompleteRows() {
        val file = temporaryFolder.newFile("cookies.txt").apply {
            writeText(
                text = """
                # Comment
                example.com TRUE / TRUE 0
                valid.example FALSE / TRUE 0 name value
                """.trimIndent(),
            )
        }

        assertEquals(
            listOf(ParsedCookieDomain("valid.example", includeSubdomains = false)),
            parser.parseNetscapeDomains(file),
        )
    }

    @Test
    fun parseNetscapeDomains_readsNormalAndHttpOnlyCookieDomains() {
        val file = temporaryFolder.newFile("cookies.txt").apply {
            writeText(
                text = """
                # Netscape HTTP Cookie File
                .x.com	TRUE	/	TRUE	0	auth	one
                #HttpOnly_.instagram.com	TRUE	/	TRUE	0	sessionid	two
                twitter.com	FALSE	/	TRUE	0	ct0	three
                """.trimIndent(),
            )
        }

        val result = parser.parseNetscapeDomains(file)

        assertEquals(
            listOf(
                ParsedCookieDomain("x.com", includeSubdomains = true),
                ParsedCookieDomain("instagram.com", includeSubdomains = true),
                ParsedCookieDomain("twitter.com", includeSubdomains = false),
            ),
            result,
        )
    }

    @Test
    fun parseNetscapeDomains_mergesDuplicateDomainsWithSubdomainsEnabled() {
        val file = temporaryFolder.newFile("cookies.txt").apply {
            writeText(
                text = """
                # Netscape HTTP Cookie File
                example.com	FALSE	/	TRUE	0	auth	one
                .example.com	TRUE	/	TRUE	0	ct0	two
                """.trimIndent(),
            )
        }

        val result = parser.parseNetscapeDomains(file)

        assertEquals(
            listOf(ParsedCookieDomain("example.com", includeSubdomains = true)),
            result,
        )
    }
}
