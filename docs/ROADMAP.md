# What comes next

From the code and business review of 1 January 2027. Grocery shops first; supermarkets only after grocery shops keep using it.

## Done in 0.5

- Customer by mobile number: a known number brings back the name, past bills and what is owed. One number is one customer.
- Discount in % or ₹ on the whole bill, some rows or one; or kept on every bill for the whole shop, a list of items or one.
- Coconut, banana, red banana and pineapple go by weight. Any item can have a price for a kilo and another for one piece.
- Actual price (MRP, or the shop's usual price) beside our price on the slip, the receipt and the Excel file, with what the customer saves.

## Done in 0.4

- Barcodes: a typed name keeps its barcode, UPC and EAN forms match, no silent moves, no double entries, typed entry, light, beep.
- Packets: name, size, brand, kind, MRP, own price, HSN and GST rate, apart from the shop's prices. New MRP asked on the slip.
- Packets billed to the paisa. Price and barcode changes noted.
- Backup with a password, checked after saving; restore; files for Excel.
- One phone, one owner's number. Number change.
- Tests, lint and a build on every pull request.

## Before pilot shops depend on it

- SMS for the OTP: the app is ready for Firebase; it needs the Firebase project and its `google-services.json` (steps in `android/README.md`).
- Release signing key, privacy policy.
- Try 3 cheap phones, 2 printers and 5 shops. Note scans known and unknown, wrong lines, time for a bill, time to enter prices.

## Then, for a paid grocery version

- Book for any dates, day-end cash closing, reports
- Customer statements, reminders, credit limit; returns
- Optional round-off of the bill
- Items and dues from Excel
- Crash reports, support, subscription
- GST bill, after an accountant has checked it

## Later, supermarkets

- Stock, purchases, suppliers, batches with expiry and their own MRP
- Trigger scanner, weighing-scale labels, label printing, setting aside an unknown packet
- Several counters, cashiers and permissions
