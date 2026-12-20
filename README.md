# Computer World v0.2

Open this folder in Android Studio (JDK 17), let Gradle sync, then fill in `core/Config.kt`.
NOTE: if you had edited Config.kt before, copy your own links into the new Config.kt (the key.json link is already filled in).

## What is new in v0.2
- Plain black and white theme; follows the phone's dark mode (pure black for AMOLED).
- Hearts removed. Faster list.
- Barcode scanner (Google's scanner, no camera permission).
- Login: first-time Admin setup, Manager and Staff users, PIN, lockout after 5 wrong tries, auto logout when idle, permissions, activity log.
- Anyone can view prices without login. Changing a price or barcode needs login and permission, and needs internet.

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
