package com.vaaikanakku.app

import androidx.compose.ui.test.*
import org.junit.Test
import kotlin.test.assertEquals

/** Who buys, what is taken off, and goods sold both by weight and by the piece. */
class OffersJourneyTest : Screens() {
    @Test fun `customers, discounts, coconuts and two prices`() {
        val w = desk.words
        ui.waitUntil(5000) { desk.items?.isNotEmpty() == true }
        ui.runOnUiThread { desk.settings.shopName = "முருகன் ஸ்டோர்ஸ்"; desk.settings.place = "மதுரை"; desk.signedIn("9876543210"); desk.page = Page.Slip }
        fun tick() { ui.onNode(hasText("சர்க்கரை") and SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Checkbox)).performClick(); ui.waitForIdle() }
        fun item(en: String) = desk.items!!.values.first { it.en == en }

        // a new customer, then the same number again
        tap(w.walkIn); picture("40-customer")
        type(w.customerMobile, "98765"); tap(w.saveCustomer); see(w.badNumber)
        type(w.customerMobile, "+91 98765 43210"); tap(w.saveCustomer); see(w.needCustomerName)
        type(w.customerName, "செல்வி"); tap(w.saveCustomer); ui.waitUntil(5000) { desk.customer?.customer?.name == "செல்வி" }
        ui.runOnUiThread { desk.setCustomer(null); desk.sheet = Sheet.Who }
        type(w.customerMobile, "9876543210"); see(w.knownCustomer); picture("41-known")
        type(w.customerMobile, "9876543211"); ui.waitForIdle(); ui.onNode(hasSetTextAction() and hasContentDescription(w.customerName)).assertTextEquals("")
        type(w.customerMobile, "9876543210"); see(w.knownCustomer); tap(w.useCustomer); ui.waitUntil(5000) { desk.customer != null }
        assertEquals(1, desk.customers.size)

        // coconut by the kilo, and two of them by the piece
        say("தேங்காய் ரெண்டு"); see(w.weight); picture("42-coconut")
        tap(w.pieces("2")); tap(w.priceFor(com.vaaikanakku.core.Base.PC)); picture("43-coconut-price"); type("விலை / ஒன்று", "30"); tap(w.done); ui.waitUntil(5000) { total() == 60L }
        ui.waitUntil(5000) { item("Coconut").otherPrice == 3000L }
        say("தேங்காய் ஒன்றரை கிலோ"); tap(w.priceAsk); type("விலை / கிலோ", "70"); tap(w.done); ui.waitUntil(5000) { total() == 165L }
        say("தேங்காய் மூணு"); tap(w.pieces("3")); ui.waitUntil(5000) { total() == 255L }; ui.runOnUiThread { desk.remove(desk.slip.lines.last()) }
        ui.runOnUiThread { desk.sheet = Sheet.EditItem(item("Coconut")) }; picture("44-two-prices"); ui.runOnUiThread { desk.back() }

        // off one row, off everything, in rupees
        say("சர்க்கரை ரெண்டு கிலோ"); tap(w.priceAsk); type("விலை / கிலோ", "50"); tap(w.done); ui.waitUntil(5000) { total() == 265L }
        ui.onNodeWithContentDescription(w.discount).performClick(); ui.waitForIdle()
        type(w.discount, "10"); picture("45-discount"); tap(w.everything); tap("${w.apply}"); see(w.chooseItems)
        tick(); picture("46-discount-one"); tap("${w.apply}  ₹255"); assertEquals(255, total()); picture("47-two-columns")
        ui.onNodeWithContentDescription(w.discount).performClick(); ui.waitForIdle(); tap("₹"); type(w.discount, "15"); tap("${w.apply}  ₹240"); assertEquals(240, total())
        tap(w.makeBill); see(w.youSave("₹25")); picture("48-pay"); tap(w.cash); type(w.received, "240"); tap(w.makeBill); see(w.nextBill); picture("49-receipt"); tap(w.nextBill)

        // one that stays: the whole shop, and sugar on its own
        ui.runOnUiThread { desk.page = Page.Offers }; picture("50-offers"); tap(w.wholeShop); type(w.discount, "5"); tap(w.save); picture("51-whole-shop")
        tap(w.someItems); type(w.find, "sugar"); ui.waitForIdle(); tick(); type(w.discount, "10"); tap("${w.save}  (${w.items(1)})"); picture("52-some-items")
        ui.runOnUiThread { desk.page = Page.Slip }; say("சர்க்கரை ரெண்டு கிலோ தேங்காய் ஒரு கிலோ"); assertEquals(90 + 67, total())
        ui.runOnUiThread { desk.sheet = Sheet.Discount() }; tap(w.noDiscount); assertEquals(170, total())
        ui.runOnUiThread { desk.keepDiscount(null, null) }; assertEquals(null, desk.shopOff)
        ui.runOnUiThread { desk.sheet = Sheet.Who }; type(w.customerMobile, "9876543210"); see(w.visits(1, "").take(5)); picture("53-came-before")
        ui.runOnUiThread { desk.back(); desk.switchLanguage() }; picture("54-english")
    }
}
