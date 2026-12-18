package com.priceraahi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductLinkParserTest {
    @Test fun amazonDpLinkInSharedText() {
        val info = ProductLinkParser.parse("Look at this! https://www.amazon.in/Samsung-Galaxy-Storage/dp/B0CS5XW6TN/ref=sr_1_3?keywords=x&th=1 via app")!!
        assertEquals(Store.AMAZON, info.store)
        assertEquals("B0CS5XW6TN", info.externalId)
        assertEquals("https://www.amazon.in/dp/B0CS5XW6TN", info.canonicalUrl)
        assertFalse(info.needsResolution)
    }

    @Test fun amazonGpProductAndMobileHost() {
        assertEquals("B07XJ8C8F5", ProductLinkParser.parse("https://m.amazon.in/gp/product/b07xj8c8f5?psc=1")!!.externalId)
    }

    @Test fun amazonShortLinkNeedsResolution() {
        val info = ProductLinkParser.parse("https://amzn.in/d/abc123")!!
        assertEquals(Store.AMAZON, info.store)
        assertTrue(info.needsResolution)
        assertNull(info.externalId)
    }

    @Test fun flipkartPidAndItemId() {
        val info = ProductLinkParser.parse("https://www.flipkart.com/apple-iphone-15/p/itm6ac6485515ae4?pid=MOBGTAGPTB3VS24W&lid=LST&marketplace=FLIPKART")!!
        assertEquals(Store.FLIPKART, info.store)
        assertEquals("MOBGTAGPTB3VS24W", info.externalId)
        assertEquals("https://www.flipkart.com/apple-iphone-15/p/itm6ac6485515ae4?pid=MOBGTAGPTB3VS24W", info.canonicalUrl)
        assertEquals("itm6ac6485515ae4", ProductLinkParser.parse("https://www.flipkart.com/x/p/itm6ac6485515ae4")!!.externalId)
        assertTrue(ProductLinkParser.parse("https://dl.flipkart.com/s/AbCd12NNNN")!!.needsResolution)
    }

    @Test fun myntraMeeshoAjioTataNykaa() {
        assertEquals("24719448", ProductLinkParser.parse("https://www.myntra.com/tshirts/roadster/roadster-men-tshirt/24719448/buy")!!.externalId)
        assertEquals("https://www.myntra.com/24719448", ProductLinkParser.parse("https://www.myntra.com/tshirts/x/24719448/buy")!!.canonicalUrl)
        assertEquals("2xyz9a", ProductLinkParser.parse("https://www.meesho.com/stylish-kurti/p/2XYZ9A")!!.externalId)
        assertEquals("469581234_black", ProductLinkParser.parse("https://www.ajio.com/men-shirt/p/469581234_black")!!.externalId)
        assertEquals("MP000000017551217", ProductLinkParser.parse("https://www.tatacliq.com/boat-airdopes/p-mp000000017551217")!!.externalId)
        assertEquals("11447", ProductLinkParser.parse("https://www.nykaa.com/lakme-lipstick/p/11447?skuId=1")!!.externalId)
    }

    @Test fun unsupportedAndGarbage() {
        val info = ProductLinkParser.parse("https://example.com/item/1")!!
        assertNull(info.store)
        assertFalse(info.isSupported)
        assertNull(ProductLinkParser.parse("no link here"))
    }

    @Test fun identityKeys() {
        assertEquals("amazon:id:B0CS5XW6TN", ProductLinkParser.identityKey(Store.AMAZON, "B0CS5XW6TN", "x"))
        assertEquals("myntra:title:roadster men cotton t shirt", ProductLinkParser.identityKey(Store.MYNTRA, null, "Roadster Men Cotton T-Shirt!"))
    }
}
