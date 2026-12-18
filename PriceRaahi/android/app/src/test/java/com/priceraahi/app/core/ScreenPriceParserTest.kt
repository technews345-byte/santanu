package com.priceraahi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenPriceParserTest {
    @Test fun amazonStyleLabelledMrpAndOffersIgnored() {
        val r = ScreenPriceParser.parse(listOf(
            "Deliver to Santanu - Kolkata 700001",
            "Samsung Galaxy M35 5G (Daybreak Blue, 6GB RAM, 128GB Storage)",
            "4.1 out of 5 stars 2,345 ratings",
            "-27%",
            "₹14,999",
            "M.R.P.: ₹20,499",
            "EMI from ₹727/month",
            "Bank Offer: 10% instant discount up to ₹1,500 on HDFC cards",
            "FREE delivery Sunday",
            "In stock",
        ))
        assertEquals(14999.0, r.sellingPrice!!, 0.0)
        assertEquals(20499.0, r.mrp!!, 0.0)
        assertEquals(27, r.discountPercent)
        assertEquals(Availability.IN_STOCK, r.availability)
        assertEquals("Samsung Galaxy M35 5G (Daybreak Blue, 6GB RAM, 128GB Storage)", r.title)
    }

    @Test fun flipkartStyleSeparateStrikePrice() {
        val r = ScreenPriceParser.parse(listOf(
            "Wishlist", "boAt Airdopes 141 with 42H Playtime Bluetooth Headset (Bold Black, True Wireless)",
            "Special price", "₹1,099", "₹4,490", "75% off", "Buy at ₹999 with coupon", "Add to cart", "Buy now",
        ))
        assertEquals(1099.0, r.sellingPrice!!, 0.0)
        assertEquals(4490.0, r.mrp!!, 0.0)
        assertEquals(75, r.discountPercent)
    }

    @Test fun mrpLabelInSeparateNodeAndRsFormat() {
        val r = ScreenPriceParser.parse(listOf("Roadster Men Cotton Pure T-shirt Black", "Rs. 599", "MRP", "Rs. 1,299", "(54% OFF)", "ADD TO BAG"))
        assertEquals(599.0, r.sellingPrice!!, 0.0)
        assertEquals(1299.0, r.mrp!!, 0.0)
    }

    @Test fun outOfStockAndNoPrice() {
        val r = ScreenPriceParser.parse(listOf("Some Brand Wireless Mouse With Silent Click", "Currently unavailable", "Notify me"))
        assertNull(r.sellingPrice)
        assertEquals(Availability.OUT_OF_STOCK, r.availability)
    }

    @Test fun mrpBelowPriceIsDiscarded() {
        val r = ScreenPriceParser.parse(listOf("₹2,000 ₹1,500"))
        assertEquals(2000.0, r.sellingPrice!!, 0.0)
        assertNull(r.mrp)
    }

    @Test fun indianGroupingAmounts() {
        assertEquals(listOf(124999.0, 1.5), ScreenPriceParser.amounts("₹1,24,999 and INR 1.50"))
    }
}
