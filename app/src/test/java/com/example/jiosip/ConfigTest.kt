package com.example.jiosip

import org.junit.Assert.assertEquals
import org.junit.Test

class ConfigTest {
    @Test fun prefixesLocalNumber() = assertEquals("+919876543210", normalizeNumber("98765 43210", "+91"))
    @Test fun preservesInternationalNumber() = assertEquals("+441234567890", normalizeNumber("+44 1234-567890", "+91"))
    @Test fun preservesShortCode() = assertEquals("1947", normalizeNumber("1947", "+91"))
    @Test fun preservesSipAddress() = assertEquals("alice@example.org", normalizeNumber("alice@example.org", "+91"))
    @Test fun preservesSipAddressPunctuation() = assertEquals("alice.smith@voice.example.org", normalizeNumber("  alice.smith@voice.example.org  ", "+91"))
    @Test fun removesPhoneNumberPunctuation() = assertEquals("+919876543210", normalizeNumber("(98765) 43210", "+91"))
    @Test fun appendsSipDomainOnce() = assertEquals("alice@example.org", fixUsername("alice", "example.org"))
    @Test fun stripsSipScheme() = assertEquals("alice@example.org", fixUsername("sip:alice@example.org", "example.org"))
}
