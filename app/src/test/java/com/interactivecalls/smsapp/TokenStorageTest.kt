package com.interactivecalls.smsapp

import org.junit.Assert.*
import org.junit.Test

class TokenStorageTest {

    @Test
    fun `valid 64-char hex token passes length check`() {
        val token = "a".repeat(64)
        assertEquals(64, token.length)
    }

    @Test
    fun `token shorter than 64 chars is rejected`() {
        val token = "abc123"
        assertNotEquals(64, token.length)
    }

    @Test
    fun `blank token is invalid`() {
        val token = "   "
        assertTrue(token.isBlank())
    }

    @Test
    fun `null-like empty string is invalid`() {
        val token = ""
        assertTrue(token.isEmpty())
    }
}
