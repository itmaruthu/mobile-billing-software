package com.vaaikanakku.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.vaaikanakku.core.Base
import com.vaaikanakku.core.PayKind
import com.vaaikanakku.core.Unit_

enum class Lang { TA, EN }

/** Every word on screen, in shop Tamil and English side by side so that they are changed together. */
class Words(val lang: Lang) {
    private fun w(ta: String, en: String) = if (lang == Lang.TA) ta else en
    val other = w("EN", "தமிழ்")

    val otherLanguage = w("Use English", "தமிழில் காட்டு")

    // sign in
    val yourNumber = w("உங்க மொபைல் நம்பர்", "Your mobile number")
    val whyNumber = w("இந்த நம்பரில் உள்ளே போகலாம்", "You sign in with this number")
    val badNumber = w("10 இலக்க மொபைல் நம்பரைச் சரி பாருங்க", "Check the number: 10 digits, starting with 6, 7, 8 or 9")
    val sendOtp = w("OTP அனுப்பு", "Send OTP")
    val enterOtp = w("OTP போடுங்க", "Enter the OTP")
    fun sentTo(n: String) = w("அனுப்பிய நம்பர் $n", "Sent to $n")
    val wrongOtp = w("OTP தப்பு. SMS-ஐப் பார்த்து மறுபடி போடுங்க", "That OTP does not match. Check the SMS and try again")
    val otpOffline = w("இன்டர்நெட் இல்லை. இணைச்சுட்டு மறுபடி அனுப்புங்க", "No internet. Connect and send again")
    val otpNotReady = w("SMS சேவை இன்னும் இணைக்கலை", "The SMS service is not connected yet")
    val otpTest = w("சோதனை ஆப்: SMS வராது. 123456 போடுங்க", "Test app: no SMS is sent. Use 123456")
    val signIn = w("உள்ளே போ", "Sign in")
    val changeNumber = w("நம்பரை மாத்து", "Change number")
    val sendAgain = w("மறுபடி அனுப்பு", "Send again")
    fun againIn(s: Int) = w("மறுபடி 0:%02d", "Send again in 0:%02d").format(s)
    val signOut = w("வெளியேறு", "Sign out")

    // the shop
    val yourShop = w("உங்க கடை", "Your shop")
    val onBill = w("இது பில்லில் அச்சாகும்", "This is printed on the bill")
    val shopName = w("கடை பெயர்", "Shop name")
    val place = w("ஊர்", "Town")
    val upiId = w("UPI ஐடி (இருந்தா)", "UPI ID (if you have one)")
    val badUpi = w("UPI ஐடி name@bank மாதிரி இருக்கணும்", "A UPI ID looks like name@bank")
    val needName = w("கடை பெயரை எழுதுங்க", "Write the shop name")
    val licences = w("உரிமங்கள்", "Licences")
    val startBilling = w("பில் போட ஆரம்பி", "Start billing")
    val save = w("சேமி", "Save")

    // the slip
    val walkIn = w("கடை வாடிக்கையாளர்", "Walk-in customer")
    fun bill(n: Long) = w("பில் $n", "Bill $n")
    fun oldDue(m: String) = w("பழைய பாக்கி $m", "Old balance $m")
    fun items(n: Int) = w("$n பொருள்", if (n == 1) "1 item" else "$n items")
    val speak = w("பேசுங்க", "Speak")
    val listening = w("கேட்குது, சொல்லுங்க…", "Listening, go on…")
    val writing = w("எழுதுது…", "Writing…")
    val gettingReady = w("தயாராகுது…", "Getting ready…")
    val tapWhenDone = w("முடிஞ்சுது", "Done")
    val change = w("மாத்து", "Change")
    val whichItem = w("எந்த பொருள்?", "Which item?")
    val setUp = w("சேர்க்க", "Add it")
    val saveFailed = w("பில் சேமிக்கலை. மறுபடி அழுத்துங்க", "The bill was not saved. Press again")
    fun afterThis(m: String) = w("இதோட சேர்த்து பாக்கி $m", "Balance with this bill $m")
    fun addTo(n: String) = w("$n கணக்கில் எழுது", "Write in the account of $n")
    val typeItem = w("எழுதிச் சேர்", "Type an item")
    val scan = w("ஸ்கேன்", "Scan")
    val makeBill = w("பில் போடு", "Make bill")
    val hint = w("பட்டனைத் தொட்டு, முழு லிஸ்டையும் சொல்லுங்க. முடிஞ்சதும் மறுபடி தொடுங்க.\nஉதா: “சர்க்கரை ரெண்டு கிலோ, முட்டை பத்து”", "Tap the button and say the whole list. Tap again when you are done.\nTry: “சர்க்கரை ரெண்டு கிலோ, முட்டை பத்து”")
    fun added(n: Int) = w("$n பொருள் சேர்த்தாச்சு", if (n == 1) "1 item added" else "$n items added")
    fun addedItem(n: String) = w("$n சேர்த்தாச்சு", "$n added")
    val removed = w("எடுத்தாச்சு", "Removed")
    val undo = w("திருப்பு", "Undo")
    val heardNothing = w("சரியா கேட்கலை. போனைப் பக்கத்தில் வெச்சுப் பேசுங்க", "I did not catch that. Hold the phone closer and speak")
    val micBusy = w("மைக் வேற இடத்தில் ஓடுது. கால் முடிஞ்சதும் பேசுங்க", "The microphone is in use. Speak after the call ends")
    val micDenied = w("பேச மைக் அனுமதி வேணும்", "Speaking needs microphone permission")
    val noEars = w("பேச்சு வேலை செய்யலை. பொருளை எழுதிச் சேருங்க", "Speech is not working on this phone. Type the items instead")
    val allow = w("அனுமதி கொடு", "Allow")
    val which = w("எது?", "Which one?")
    val somethingElse = w("வேற", "Other")
    val priceAsk = w("விலை?", "Price?")
    val unitAsk = w("அளவு?", "Quantity?")
    fun forAll(m: String) = w("மொத்தமும் $m", "$m for all")
    fun forOne(m: String) = w("ஒன்றுக்கு $m", "$m each")
    fun yes(q: String) = w("ஆமா, $q சரி", "Yes, $q is right")
    val saidPrice = w("இந்த பில்லுக்கு மட்டும்", "this bill only")
    val fixYellow = w("மஞ்சளைச் சரி பாருங்க", "Check the yellow row first")

    // changing a row
    val name = w("பொருள் பெயர்", "Item name")
    val quantity = w("அளவு", "Quantity")
    fun priceFor(b: Base) = when (b) { Base.KG -> w("விலை / கிலோ", "Price / kg"); Base.L -> w("விலை / லிட்டர்", "Price / litre"); Base.PC -> w("விலை / ஒன்று", "Price / piece") }
    val onlyThisBill = w("இந்த விலை இந்த பில்லுக்கு மட்டும்", "Use this price for this bill only")
    val otherItem = w("வேற பொருள்", "Different item")
    val remove = w("எடுத்துடு", "Remove")
    val done = w("சரி", "Done")
    val badNumberField = w("எண்ணைச் சரி பாருங்க", "Check the number")

    // paying
    val cash = w("ரொக்கம்", "Cash")
    val cashWhat = w("மீதி எவ்வளவு தரணும்னு காட்டும்", "Shows the change to give")
    val upi = "UPI"
    val upiWhat = w("தொகையோட QR காட்டும்", "Shows a QR with the amount filled in")
    val card = w("கார்டு", "Card")
    val cardWhat = w("கார்டு மெஷின்ல தேய்ச்சதும் குறிச்சுக்கும்", "Swipe on your card machine, then mark it paid")
    val credit = w("பாக்கி", "On credit")
    val creditWhat = w("கணக்கு நோட்டில் எழுதும்", "Writes it in the account book")
    val total = w("மொத்தம்", "Total")
    val received = w("வாங்கிய தொகை", "Amount received")
    val enterReceived = w("வாங்கிய தொகையை எழுதுங்க", "Enter the amount received")
    val changeToGive = w("மீதி கொடுக்க", "Change to give")
    val exact = w("சரியான தொகை, மீதி இல்லை", "Exact amount, no change")
    val stillToPay = w("இன்னும் வர வேண்டியது", "Still to pay")
    val howRest = w("மீதியை எப்படி வாங்குறீங்க?", "How will they pay the rest?")
    val upiCheck = w("உங்க UPI ஆப்பில் பணம் வந்துச்சான்னு பாருங்க", "Check your UPI app or speaker for the money")
    val upiDone = w("பணம் வந்துடுச்சு", "Money received")
    val upiSetup = w("QR காட்ட உங்க UPI ஐடியைச் சேருங்க", "Add your UPI ID to show a QR")
    val cardEnter = w("கார்டு மெஷின்ல இந்தத் தொகையைப் போடுங்க", "Enter this amount on your card machine")
    val cardDone = w("கார்டுல வந்துடுச்சு", "Card payment done")
    val whose = w("யார் கணக்கில்?", "Whose account?")
    val newCustomer = w("புது வாடிக்கையாளர்", "New customer")
    val customerName = w("பெயர்", "Name")
    val mobileMaybe = w("மொபைல் (இருந்தா)", "Mobile (if known)")

    // the finished bill
    val print = w("அச்சிடு", "Print")
    val send = w("WhatsApp அனுப்பு", "Send on WhatsApp")
    val nextBill = w("அடுத்த பில்", "Next bill")
    val cancelBill = w("பில்லை ரத்து செய்", "Cancel this bill")
    val cancelAsk = w("இந்த பில்லை ரத்து செய்யலாமா? பாக்கியும் கழிஞ்சுடும்.", "Cancel this bill? Any credit on it is removed too.")
    val keep = w("வேண்டாம்", "Keep it")
    val cancelled = w("ரத்து செய்தது", "Cancelled")
    val choosePrinter = w("பிரிண்டரைத் தேர்ந்தெடுங்க", "Choose your printer")
    val noPrinter = w("ப்ளூடூத் அமைப்பில் பிரிண்டரை முதல்ல இணைங்க", "First pair the printer in Bluetooth settings")
    val openBluetooth = w("ப்ளூடூத் அமைப்பு", "Bluetooth settings")
    val printing = w("அச்சாகுது…", "Printing…")
    val printFailed = w("பிரிண்டர் கிடைக்கலை. ஆன் பண்ணிட்டு மறுபடி அச்சிடுங்க", "Printer not reached. Switch it on and print again")
    val otherPrinter = w("வேற பிரிண்டர்", "Other printer")

    // account book
    val book = w("கணக்கு நோட்டு", "Account book")
    val salesToday = w("இன்னைக்கு வியாபாரம்", "Sales today")
    val toCollect = w("வர வேண்டிய பாக்கி", "To collect")
    val noDues = w("யாரும் பாக்கி வைக்கலை", "Nobody owes you anything")
    val billsToday = w("இன்னைக்கு பில்கள்", "Today's bills")
    val noBills = w("இன்னைக்கு இன்னும் பில் போடலை", "No bills yet today")
    val prices = w("விலைப் பட்டியல்", "Price list")
    val shopDetails = w("கடை விவரம்", "Shop details")
    val takeMoney = w("பணம் வாங்கு", "Take payment")
    val paidBack = w("கொடுத்தது", "Paid")
    val tookCredit = w("பாக்கி வெச்சது", "Took on credit")
    val tooMuch = w("பாக்கியை விட அதிகமா இருக்கு", "That is more than they owe")
    val find = w("தேடு", "Search")
    val addNew = w("புது பொருள்", "New item")
    fun addNamed(n: String) = w("“$n” புதுசா சேர்", "Add “$n” as new")
    val noPriceYet = w("விலை இல்லை", "No price")
    val soldBy = w("எப்படி விக்குறீங்க?", "Sold by")
    val hide = w("நீக்கு", "Take off the list")

    // scanner
    val point = w("பார்கோடை காட்டுங்க. பில் கீழேயே இருக்கும்.", "Point at a barcode. The bill stays in view.")
    val cameraDenied = w("ஸ்கேன் பண்ண கேமரா அனுமதி வேணும்", "Scanning needs camera permission")
    val packets = w("பாக்கெட் பொருட்கள்", "Packets")
    val checkPacket = w("பாக்கெட்டில் பேரைப் பாருங்க. MRP விலையை ஒரு தடவை போட்டா போதும்.", "Check the name on the packet. Enter the MRP once and it is remembered.")
    val checkSize = w("எடை தெரியலை. பாக்கெட்டைப் பார்த்து பேரோட சேருங்க.", "The weight is not known. Add it to the name from the packet.")
    val haveIt = w("இது ஏற்கனவே என் லிஸ்டில் இருக்கு", "This is already in my list")
    val newBarcode = w("புது பார்கோடு. இது என்ன பொருள்?", "New barcode. Which item is this?")
    val close = w("மூடு", "Close")
    val back = w("பின்னால்", "Back")

    fun unit(u: Unit_) = when (u) {
        Unit_.KG -> w("கிலோ", "kg"); Unit_.G -> w("கிராம்", "g"); Unit_.L -> w("லிட்டர்", "litre"); Unit_.ML -> w("மில்லி", "ml")
        Unit_.PC -> ""; Unit_.DOZEN -> w("டஜன்", "dozen")
    }
    fun base(b: Base) = if (b == Base.PC) w("ஒன்று", "piece") else unit(Unit_.of(b))
    fun pay(k: PayKind) = when (k) { PayKind.CASH -> cash; PayKind.UPI -> upi; PayKind.CARD -> card; PayKind.CREDIT -> credit }
}

val LocalWords = staticCompositionLocalOf { Words(Lang.TA) }
