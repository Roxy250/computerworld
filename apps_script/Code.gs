/**
 * Computer World - Google Sheet helper (Apps Script).
 *
 * Paste this into Extensions > Apps Script of the price Google Sheet, change TOKEN,
 * then Deploy > New deployment > Web app:
 *   Execute as: Me
 *   Who has access: Anyone
 * Copy the web app URL (ends with /exec) into Config.kt (SCRIPT_URL) and use the same TOKEN there.
 *
 * Tabs needed: "items" and "meta" (same columns as before). A "changes" tab is created automatically.
 */

const TOKEN = 'CHANGE_ME_TO_A_LONG_RANDOM_TEXT';
const ITEMS_SHEET = 'items';
const META_SHEET = 'meta';
const LOG_SHEET = 'changes';

// ---------- READ (app downloads prices) ----------

function doGet(e) {
  try {
    if (!e || !e.parameter || e.parameter.t !== TOKEN) return text_('#ERROR forbidden: wrong token');
    var action = e.parameter.action;
    if (action === 'meta') return text_(sheetToCsv_(META_SHEET));
    if (action === 'items') return text_(sheetToCsv_(ITEMS_SHEET));
    return text_('#ERROR unknown action');
  } catch (err) {
    return text_('#ERROR ' + err);
  }
}

function sheetToCsv_(name) {
  var sh = SpreadsheetApp.getActive().getSheetByName(name);
  if (!sh) throw new Error('Missing tab: ' + name);
  var tz = Session.getScriptTimeZone();
  var values = sh.getDataRange().getValues();
  return values.map(function (row) {
    return row.map(function (cell) {
      var s;
      if (cell instanceof Date) s = Utilities.formatDate(cell, tz, 'yyyy-MM-dd');
      else s = String(cell);
      if (/[",\n\r]/.test(s)) s = '"' + s.replace(/"/g, '""') + '"';
      return s;
    }).join(',');
  }).join('\n');
}

// ---------- WRITE (app changes a price or barcode) ----------

function doPost(e) {
  var lock = LockService.getScriptLock();
  try {
    lock.waitLock(20000);
    var req = JSON.parse(e.postData.contents);
    if (req.token !== TOKEN) return json_({ ok: false, error: 'forbidden' });
    if (req.action !== 'update_item') return json_({ ok: false, error: 'unknown_action' });
    return json_(updateItem_(req));
  } catch (err) {
    return json_({ ok: false, error: String(err) });
  } finally {
    try { lock.releaseLock(); } catch (x) { }
  }
}

function updateItem_(req) {
  var sh = SpreadsheetApp.getActive().getSheetByName(ITEMS_SHEET);
  if (!sh) return { ok: false, error: 'missing_items_tab' };
  var data = sh.getDataRange().getValues();
  var header = data[0].map(function (h) { return String(h).trim().toLowerCase(); });
  var idCol = header.indexOf('id');
  var priceCol = header.indexOf('price');
  var barcodeCol = header.indexOf('barcode');
  if (idCol < 0 || priceCol < 0) return { ok: false, error: 'sheet_columns' };

  var wantsPrice = req.price !== undefined && req.price !== null;
  var wantsBarcode = req.barcode !== undefined && req.barcode !== null;
  if (!wantsPrice && !wantsBarcode) return { ok: false, error: 'nothing_to_change' };

  var rowIndex = -1;
  for (var r = 1; r < data.length; r++) {
    if (Number(data[r][idCol]) === Number(req.id)) { rowIndex = r; break; }
  }
  if (rowIndex < 0) return { ok: false, error: 'item_not_found' };

  // Validate everything first, write afterwards.
  var price = null;
  if (wantsPrice) {
    price = Number(req.price);
    if (!isFinite(price) || price < 0) return { ok: false, error: 'bad_price' };
  }
  var code = '';
  if (wantsBarcode) {
    code = String(req.barcode).trim();
    if (code.length > 64) return { ok: false, error: 'bad_barcode' };
    if (code !== '' && barcodeCol >= 0) {
      for (var k = 1; k < data.length; k++) {
        if (k !== rowIndex && String(data[k][barcodeCol]).trim() === code) {
          return { ok: false, error: 'barcode_in_use', item_id: data[k][idCol] };
        }
      }
    }
  }

  var sheetRow = rowIndex + 1;
  var user = String(req.user || '');
  var now = new Date();

  if (wantsPrice) {
    var oldPrice = data[rowIndex][priceCol];
    sh.getRange(sheetRow, priceCol + 1).setValue(price);
    log_(now, user, req.id, 'price', oldPrice, price);
  }
  if (wantsBarcode) {
    if (barcodeCol < 0) {
      barcodeCol = data[0].length;
      sh.getRange(1, barcodeCol + 1).setValue('barcode');
    }
    var oldCode = data[rowIndex][barcodeCol] === undefined ? '' : data[rowIndex][barcodeCol];
    var cell = sh.getRange(sheetRow, barcodeCol + 1);
    cell.setNumberFormat('@');
    cell.setValue(code);
    log_(now, user, req.id, 'barcode', oldCode, code);
  }

  var version = bumpVersion_();
  SpreadsheetApp.flush();
  return { ok: true, data_version: version };
}

function bumpVersion_() {
  var sh = SpreadsheetApp.getActive().getSheetByName(META_SHEET);
  var data = sh.getDataRange().getValues();
  var header = data[0].map(function (h) { return String(h).trim().toLowerCase(); });
  var vCol = header.indexOf('data_version');
  var dCol = header.indexOf('updated_on');
  var next = (Number(data[1][vCol]) || 0) + 1;
  sh.getRange(2, vCol + 1).setValue(next);
  if (dCol >= 0) {
    sh.getRange(2, dCol + 1).setValue(Utilities.formatDate(new Date(), Session.getScriptTimeZone(), 'yyyy-MM-dd'));
  }
  return next;
}

function log_(time, user, id, field, oldValue, newValue) {
  var ss = SpreadsheetApp.getActive();
  var sh = ss.getSheetByName(LOG_SHEET);
  if (!sh) {
    sh = ss.insertSheet(LOG_SHEET);
    sh.appendRow(['time', 'user', 'item_id', 'field', 'old', 'new']);
  }
  sh.appendRow([time, user, id, field, oldValue, newValue]);
}

function text_(s) {
  return ContentService.createTextOutput(s).setMimeType(ContentService.MimeType.TEXT);
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
