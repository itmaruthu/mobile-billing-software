# வாய்க்கணக்கு (Vaaikanakku): plan before building

Working name. வாய்க்கணக்கு is the everyday word for reckoning aloud or in your head, which is what these shopkeepers already do.

**In short**

- The idea is sound, and TinyASR is a good choice: it is free, runs offline and does Tamil. On its own it mishears about 1 Tamil word in 4, so **the product is what we build around it**: the shop's own item list, a strict order grammar, and a fast way to fix a line.
- Build **one Android app** with one bill screen. Grocery, supermarket and wholesale differ in what comes first (voice, scanner or order list), not in the app.
- Start with **grocery shops**, then wholesale, then supermarkets.
- Before the app, spend two weeks recording real orders in real shops. That decides whether voice leads or only assists.

Try the design: open `prototype/index.html`.

## 1. Who we are building for

These are working assumptions from how such shops commonly run, not interviews. Section 8 tests them.

| | Grocery (மளிகை) | Supermarket | Wholesale (மொத்த வியாபாரம்) |
|---|---|---|---|
| How an order arrives | Customer reads out a list at the counter | Customer brings a basket | Phone call or WhatsApp list from a retailer |
| Typical line | "சர்க்கரை ரெண்டு கிலோ", "இருபது ரூபாய்க்கு டீ தூள்" | Packed goods with barcodes, some loose items | "சர்க்கரை மூணு மூட்டை" at that party's rate |
| Who holds the phone | Owner, with busy or wet hands | Cashier | Owner on the phone, helper in the godown |
| What the notebook does badly | Adding up, finding old credit | Not used; the queue is the problem | Missed items, wrong rate, disputes over balance |
| What leads on screen | **Voice** | **Scanner**, voice for loose items | **Order list**, then packing ticks, then bill |
| Bill needed | Slip or WhatsApp, often none | Printed GST bill | GST bill with GSTIN and HSN |

**What the notebook gets right, and we must keep:** it opens instantly, never needs charging or signal, accepts a half-finished line, shows the whole order at a glance, and lets you strike something out. Any screen that breaks one of these sends the owner back to paper.

**Where a phone alone is weak:** a supermarket counter with a constant queue. A phone camera is slower than a trigger scanner, and one phone is one counter. Phone-only suits small supermarkets. Do not promise it to a three-counter store.

## 2. What I measured on TinyASR

I ran the official Tamil model (`ta-te-kn-ml`) on 200 real Tamil recordings from Google's public FLEURS test set, using a 2.3 GHz server CPU.

| Condition | Words wrong | Known words right as heard | Right after matching to a 1,000-word list |
|---|---|---|---|
| Quiet | 27% | 80% | 93% |
| Voices behind, moderate (10 dB) | 34% | 69% | 82% |
| Voices behind, loud (5 dB) | 51% | 51% | 61% |

The published figure is 25%, so the quiet result agrees with it.

**Read these with care.** FLEURS is people reading news-style sentences, not shop talk. The last column is optimistic: it assumes the word is on the list and that we already know where it starts and ends. No phone was tested.

| Finding | What we do about it |
|---|---|
| Matching to a known list is the biggest gain, and noise is the biggest loss | Every shop has an item list. Speak close to the phone; it listens only between two taps |
| Live word-by-word mode cost **7 to 13 times more CPU** than transcribing a finished clip (0.6 to 1.1 s of work per second of speech, against 0.08) | Transcribe on release: about 0.5 s for a 6 s clip on the test CPU. Turn on live words only on phones that can keep up |
| Numbers come out inconsistently: "நூறு" or "100", "ஏழு" or "7". It once wrote **4,000 for 400** | Parse both forms, and mark an unusual quantity or amount for a check |
| English brand names often come out in English letters | Store every item under Tamil, English and shop names |
| It accepts a list of expected words, **64 at most**. With 60 words loaded, 57 of 64 test words were right, up from 51 | Load the 60 items this shop sells most at this hour. Match the rest afterwards |
| A robot voice is rejected as noise | Test only with real people |
| 38.7 MB download, 43 MB unpacked; the authors state about 120 MB of memory | Fine for a 3 GB phone. The code has 32-bit ARM support, but speed there is unknown |
| Apache 2.0 for code and models; training audio is CC BY 3.0 | Free for commercial use. Keep the licence and credit the sources |

One website lists TinyASR as GPL. The project's own licence file says Apache 2.0. The separate Python package `tinyasr` *is* GPL, so do not ship that one.

## 3. From speech to a bill line

1. **Tap, say the whole list, tap again.** Rows appear after each short pause. "அவ்வளவுதான்" also ends it. No wake word. (Was hold to speak; the first shop test showed that it cut lists short.)
2. **TinyASR** turns it into text, on the phone, offline.
3. **Order grammar** splits the text into item, quantity, unit and price.
4. **Item matching** compares each name with the shop's list, treating sounds that get confused (ல/ள/ழ, ன/ண/ந, ர/ற) as equal.
5. **Price.** No price spoken: use the shop's saved price and work out the amount. Price spoken: use it for this bill only, and leave the saved price alone. "ரெண்டு கிலோ தொண்ணூறு ரூபாய்" can mean ₹90 for all or per kilo; take the reading nearer the saved price. Every line shows the rate it used.
6. **Decide:** clear match, write it. Two close matches, or a vague word like "எண்ணெய்", write it in yellow and ask which. No match, write it as a new item, ask the price once and save it.

The grammar already exists in `prototype/parser.js` with 26 passing checks. It handles:

- both orders: "சர்க்கரை ரெண்டு கிலோ" and "ரெண்டு கிலோ சர்க்கரை"
- spoken numbers: ரெண்டு, ஒன்றரை, இரண்டே கால், இருநூற்று ஐம்பது
- money-first orders: "இருபது ரூபாய்க்கு சர்க்கரை" works out the weight
- sacks and cases, removal ("சர்க்கரை வேண்டாம்") and mixed English

Writing it exposed a costly trap: **முட்டை (egg) and மூட்டை (sack) differ only in the length of one vowel.** The parser keeps them apart in text, but the recogniser may still confuse them. So "மூட்டை" should be offered only in wholesale mode, and only for items sold in sacks.

**Rule for the whole app: never guess silently.** A wrong line that looks right costs the owner money, and costs us the customer. An unanswered yellow line stays out of the total and blocks the bill.

## 4. Design

**Principle: the slip is the app.** It opens on a blank ruled slip, ready to write. No dashboard, no menu grid. The owner signs in once with a mobile number and OTP, then stays signed in, so every later opening goes straight to the slip.

- **The one memorable thing:** while you speak, a pen line runs along the next empty row and your words appear there, then settle into quantity, item and amount.
- **Layout from the real slip:** quantity left of the margin line, item in the middle, amount on the right.
- **Colour carries meaning.** Blue ink is what you wrote and what you can press. Yellow means this needs attention. No red.
- **Type:** Anek Tamil, which has a condensed width, so long Tamil names fit without being cut. Smallest text is 15 px in the prototype; raise it if testers squint. Colours and rules are in [DESIGN.md](DESIGN.md).
- **Words:** shop Tamil, not dictionary Tamil: பில், பாக்கி, ரொக்கம், மூட்டை. A native speaker who runs a shop must review every label.
- **Thumb reach:** speak, scan, type and finish sit at the bottom. Main buttons are 52 to 64 px.
- **Every entry can be undone** with one tap, and tapping any line edits it.
- **Bright screen only.** Counters are sunlit, so no dark theme in version 1.
- **Left out on purpose:** charts, onboarding slides, illustrations, chat assistants, badges.

**The screens**

| Screen | Job |
|---|---|
| Sign in | Mobile number, then OTP. Once per phone |
| Slip | Speak, scan or type items; see the total |
| Pack (wholesale) | Tick what is loaded; the rest stays on the order |
| Pay | Cash, UPI QR with the amount, card, or credit. For cash the owner must enter the amount received; the app then shows the change to give, or what is still to pay, and the owner chooses UPI, card or credit for that part |
| Receipt | Print, WhatsApp, next bill |
| Account book | Today's sales, who owes what |

**First day.** The app ships with about 1,500 common Tamil grocery names and no prices. The first time an item is sold it asks the price, then remembers it. The owner never sits down to "enter stock".

## 5. Everything on one phone

| Need | Approach | Watch out for |
|---|---|---|
| Barcode scanning | Google ML Kit, bundled version: works offline, adds about 2.4 MB | Camera stays open above the slip; same item again raises the count; ignore repeats within a second |
| Unknown barcode | Say its name and price once | No free, complete Indian product database that I know of |
| Printing | 58 mm Bluetooth printer. Draw the bill as a picture, because these printers generally have no Tamil letters | Cheap printers vary. Buy and test five common models |
| No printer | Send the bill picture through WhatsApp's share screen | Needs no paid API |
| UPI | Make the QR on the phone from the shop's UPI ID and the amount | The app **cannot** confirm the money arrived. The owner checks their UPI app or soundbox |
| Sign-in | Mobile number and a 6-digit SMS code | Needs internet once. Each SMS costs money, and Indian business SMS needs sender and template registration (DLT), so start that early. Billing must keep working offline afterwards |
| Card | The shop swipes on its own card machine; the app shows the amount and records it | The app cannot charge a card or confirm the payment |
| Phone lost | Encrypted backup to the owner's Google Drive | Must exist before we ask anyone to drop the notebook |

**Technology:** Android only, Kotlin with Jetpack Compose, SQLite on the phone, and TinyASR called through its C interface. I recommend this over Flutter because the hard parts (audio, camera, Bluetooth, the speech library) are all native. The only server in version 1 is a small one for sign-in.

## 6. GST and privacy

Have an accountant confirm these; I used public guides and government pages, not legal advice.

- **Unregistered shop:** plain bill, no tax lines.
- **Composition scheme:** a "Bill of Supply", which must not charge tax.
- **Regular GST:** tax invoice with GSTIN, and HSN codes where required. Sales under ₹200 to unregistered buyers who do not ask for a bill can go into one consolidated invoice at day end.
- **Turnover above ₹5 crore:** e-invoicing for business buyers. Out of scope for version 1; some wholesalers will need it.
- Saved bills are never edited, only cancelled and reissued. Bill numbers run without gaps.
- Customer names, numbers and credit are personal data. India's main data-protection duties are due to apply from May 2027. Voice stays on the phone and is deleted after the line is written, unless the owner agrees to share it.

## 7. Competition

Tamil voice billing already exists. **BillZap** (Coimbatore, May 2026) says it is free, works offline and takes Tamil voice orders. **Vyapar** is the large general billing app; I did not find voice billing on its pages. **Kadai Book** offers Tamil voice search with a credit book. I read their own claims and tested none of them.

So "speaks Tamil" will not win by itself. These could:

1. The fewest wrong lines in a noisy shop, because the item list and corrections are the shop's own.
2. A useful first bill within a minute, with no setup.
3. Order, packing and bill in one flow for wholesale.

Install BillZap and time ten real bills on it before we write app code.

## 8. Build order

Status: the grocery app has a first test build (see `android/README.md`). It has not been tried on a real phone or in a shop yet.

| Step | Weeks | What happens | Go on only if |
|---|---|---|---|
| **1. Listen** | 2 | Visit 8 to 10 shops of the three kinds. Record about 500 spoken orders with consent, in real noise. Time notebook bills. Test the prototype | At least 85% of item lines are right without a fix, after matching |
| **2. Voice core** | 3 | TinyASR on two cheap phones, item matching, slip screen | A line appears within 1.5 s of release on a phone costing about ₹8,000 |
| **3. Grocery version** | 5 | Pay, credit book, print, WhatsApp, backup | 5 shops use it for a week and a 10-item bill beats their notebook time |
| **4. Wholesale** | 4 | Party rates, packing, part delivery, GST bill | 3 wholesalers send real bills from it |
| **5. Supermarket** | 4 | Continuous scanning, loose items by voice, day-end report | One small store runs a full Saturday |

The weeks are a planning guess for a small human team, to be redone after step 1.

**If step 1 misses 85%:** try, in order, a better word list per shop, retraining on our recordings, then a larger Tamil model. If none is enough, lead with quick-tap items and scanning and keep voice as a helper. The slip design still stands.

## 9. Main risks

| Risk | Answer |
|---|---|
| Shop noise ruins recognition | Speak close to the mouth; measure in step 1 first |
| A wrong price or quantity goes unnoticed | Yellow checks, amounts outside the shop's usual range flagged, undo on every entry |
| Dialects differ (Madurai, Kongu, Chennai, Nellai) | Record in at least two regions; learn from each correction |
| Owner will not speak aloud when customers are near | Typing and tapping are always one touch away |
| TinyASR is young and changing quickly | Pin one version; keep speech behind a small interface so it can be swapped |

## 10. Decisions needed from you

Decided: grocery first.

1. **Can you reach 8 to 10 shops** for step 1? This matters more than any code.
2. **Free or paid?** BillZap is free. I suggest a free grocery version and a paid wholesale one.

## Sources

[TinyASR code, licence and benchmarks](https://github.com/dkaraush/tinyasr) · [FLEURS recordings](https://storage.googleapis.com/xtreme_translations/FLEURS102/ta_in.tar.gz) · [ML Kit barcode guide](https://developers.google.com/ml-kit/vision/barcode-scanning/android) · [Printing non-Latin receipts](https://dev.to/stacklyn_labs/receipt-prints-for-e-and-eu-throws-fixing-escpos-code-pages-in-flutter-3118) · [CBIC invoice rules](https://cbic-gst.gov.in/gst-invoice-rules.html) · [Tally on GST invoices](https://tallysolutions.com/gst/gst-invoice) · [Data-protection timeline](https://www.taxmann.com/post/blog/analysis-indias-dpdp-act-and-rules/) · [BillZap](https://billzap.netlify.app/blog/billzap-free-gst-billing-app-india/) · [Kadai Book](https://play.google.com/store/apps/details?id=com.kadaibook.app) · [Vyapar for grocery](https://vyaparapp.in/grocery-billing-software)
