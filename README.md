# Computer World v0.4

Open this folder in Android Studio (JDK 17), let Gradle sync, then fill in `core/Config.kt`.
NOTE: if you had edited Config.kt before, copy your own links into the new Config.kt (the key.json link is already filled in).

## What is new in v0.2
- Plain black and white theme; follows the phone's dark mode (pure black for AMOLED).
- Hearts removed. Faster list.
- Barcode scanner (Google's scanner, no camera permission).
- Login: first-time Admin setup, Manager and Staff users, PIN, lockout after 5 wrong tries, auto logout when idle, permissions, activity log.
- Anyone can view prices without login. Changing a price or barcode needs login and permission, and needs internet.

## What is new in v0.4
- **Home grid:** the Services tab opens on category tiles. Put logo PNGs named `cat_<category>.png` (for example `cat_aadhaar.png`, `cat_pan_card.png`) in `app/src/main/res/drawable-nodpi/`; tiles without a logo show the initials.
- **Menu (three dots, after login):** Customers and dues, Applications, Bills and daily summary.
- **Customers and credit ledger:** customers are created automatically from bills (same phone = same customer). A bill with an unpaid amount adds to their balance; "Receive payment" reduces it (cash or UPI, never more than the balance). WhatsApp reminder button. A wrongly entered payment can be cancelled with a reason (needs the "Cancel bills" permission). Money received on a day shows in the daily summary as "Dues collected".
- **Application tracker:** add from the Applications screen or with "Track an application" on a bill. Statuses: Applied, Processing, Ready, Delivered, Rejected. Reference number, expected date (overdue shows in red) and a WhatsApp message to the customer that matches the status. Plain 12-digit numbers are refused as references so Aadhaar numbers are never stored by mistake.
- **Document checklist:** inside a category, tap "Documents" for a tick-off list that can be sent on WhatsApp. The lists are in `app/src/main/assets/doc_checklists.txt` (format `Category|Document`). They are a general guide, so edit them to match your own experience.
- New permissions: See customers, Receive payments, Track applications (on for Manager and Staff by default).
- Only names, phones and reference numbers are stored. No Aadhaar numbers or documents.

## What is new in v0.3 (billing)
- Log in, then **tap any item** in the price list to add it to the bill. A bar at the bottom shows the count and total; tap **View bill**. The pencil icon (Manager/Admin) still edits price or barcode.
- Bill screen: change quantity with − and +, tap a price to change it, add an extra charge (e.g. extra print), customer name and phone, discount (only if permitted), payment: Cash, UPI, or Split/Credit (any amount not paid becomes "due" and needs a customer name).
- Staff can change a price only within the limit set by the Admin (Settings, Staff price change limit, default Rs 10). Beyond that a Manager/Admin must type their PIN. Items with no fixed price in the sheet can be priced freely.
- Save bill gives a number like A261220-001 (series + date + counter). Admin can change the series per phone in Settings, so two phones never clash.
- After saving: send the receipt as a PDF on WhatsApp (straight to the customer's chat if a phone number was entered), as a WhatsApp text message, or share the PDF in any app.
- Settings, **Bills and daily summary**: totals for any day (cash, UPI, credit, services vs products, per staff). Staff see only their own bills; users with "See all bills and daily reports" see everyone's.
- Admin can cancel a bill with a mandatory reason (permission "Cancel bills", off for Manager by default). Cancelled bills stay on record but are not counted in totals.
- New permissions (Admin, Settings, Permissions): Create bills, Give discounts, Cancel bills, See all bills and daily reports.

Notes: bills are stored on the phone that made them (no sync between phones yet). Stock is not reduced by sales yet (Phase 4). Uninstalling the app deletes the bills; backup comes in Phase 5.

## 1. Test speed correctly
Debug builds are slow. For a fair speed test: Build > Select Build Variant > "release", then Run.
(The release build is signed with the debug key for testing only. Make your own keystore before Play Store.)

## 2. Google Sheet tabs
- `items`: id,type,category,name,details,price,price_note,cost_price,stock,active,barcode
  (the `barcode` column is optional; the script adds it when you assign the first barcode)
- `meta`: data_version,updated_on,shop_name,shop_phone
Keep cost_price empty for now.

## 3. Connect the sheet so the app can change prices (Apps Script, free)
1. In the Google Sheet open Extensions > Apps Script.
2. Delete the sample code and paste everything from `apps_script/Code.gs`.
3. Change TOKEN at the top to a long random text (for example 30 letters and numbers). Save.
4. Click Deploy > New deployment > type "Web app".
   - Execute as: Me
   - Who has access: Anyone
   Click Deploy and approve the permissions (Advanced > Go to project).
5. Copy the Web app URL (ends with /exec).
6. In Config.kt set SCRIPT_URL to that URL and SCRIPT_TOKEN to exactly the same TOKEN.
7. If you later change Code.gs: Deploy > Manage deployments > edit > New version > Deploy.

With SCRIPT_URL set, the app reads the price list through the script (always fresh, no "publish to web" delay).
Without it, the app still works from the two published CSV links but cannot edit.

The token is inside the app, so treat it like a shared shop key: it stops strangers, not someone who takes your APK apart. Change it (script + Config.kt) if a staff member leaves.

## 4. First login
1. Run the app. Tap Login (top right). Create the Admin account (name, username, password, PIN). Keep the password safe: it cannot be recovered.
2. Settings > Users > Add user, to create Managers and Staff. They log in with the starting password once, then set their own PIN.
3. Settings > Permissions: choose what Managers and Staff may do.
4. Tap an item while logged in as Admin or Manager to change its price or barcode (scan button inside).
5. Scan icon in the search bar finds a product by its barcode.

Users live on each phone. A new phone needs its own Admin and users.

## v0.4.1 - add, edit and remove products and services

- New permission "Add, edit and remove products and services" (Admin only by default; switch it per role in Settings > Permissions).
- Three-dot menu > "Add product or service". The pencil on a row opens the full editor (name, details, category, price, price note, cost price, barcode, remove).
- Needs internet and the Apps Script: paste the new `apps_script/Code.gs` over the old one (keep your TOKEN), then Deploy > Manage deployments > Edit > New version > Deploy.
- The sheet picks the permanent ID (services 1 to 99, products from 101). Removing an item only sets `active` to 0.

## v0.5 - stock and reports

- **Stock** (three-dot menu, needs the "Manage stock" permission; Manager yes, Staff no by default): products with stock on hand, search or scan, Low and Out filters, purchase entries (quantity, cost, supplier, note), "Set count" after counting the shelf, suppliers list, alert level.
- Stock on hand = the sheet's `stock` column (opening count) + this phone's movements. Billing a product takes it out of stock; cancelling the bill puts it back. Selling is never blocked when stock reaches zero.
- Stock is kept **per phone**. Phones do not share it. The sheet's `stock` column is never written by the app.
- **Reports** (three-dot menu, needs "See all bills and daily reports"): Today, Last 7 days, This month, Last month. Totals, payment split, services vs products, per staff, top items, categories, per day. Profit shows only with the new "See cost and profit" permission (Admin only by default).
- Profit counts only items that had a cost price when billed (older bills do not carry one) and does not subtract bill discounts.
- Export: summary PDF, all bills CSV and item-wise CSV (open in Excel).
- Database version is now 5 (migration keeps all data).
