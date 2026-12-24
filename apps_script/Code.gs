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

// ---------- WRITE (app changes a price or barcode, adds or edits items) ----------

function doPost(e) {
  var lock = LockService.getScriptLock();
  try {
    lock.waitLock(20000);
    var req = JSON.parse(e.postData.contents);
    if (req.token !== TOKEN) return json_({ ok: false, error: 'forbidden' });
    if (req.action === 'update_item') return json_(updateItem_(req));
    if (req.action === 'add_item') return json_(addItem_(req));
    if (req.action === 'edit_item') return json_(editItem_(req));
    return json_({ ok: false, error: 'unknown_action' });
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

// ---------- ADD / EDIT WHOLE ITEMS (v0.4.1) ----------

var FIELDS = ['id', 'type', 'category', 'name', 'details', 'price', 'price_note', 'cost_price', 'stock', 'active', 'barcode'];

/** Header name -> 0-based column. Missing columns are added at the end of the header row. */
function columns_(sh) {
  var lastCol = Math.max(sh.getLastColumn(), 1);
  var header = sh.getRange(1, 1, 1, lastCol).getValues()[0].map(function (h) { return String(h).trim().toLowerCase(); });
  var map = {};
  header.forEach(function (h, i) { if (h && !(h in map)) map[h] = i; });
  var next = lastCol;
  FIELDS.forEach(function (f) {
    if (!(f in map)) { sh.getRange(1, next + 1).setValue(f); map[f] = next; next++; }
  });
  return map;
}

function str_(v) { return v === undefined || v === null ? '' : String(v).trim(); }

/** Returns a number (2 decimals), 0 when empty, or NaN when invalid. */
function money_(v) {
  if (v === undefined || v === null || v === '') return 0;
  var n = Number(v);
  if (!isFinite(n) || n < 0 || n > 1000000) return NaN;
  return Math.round(n * 100) / 100;
}

function isActive_(v) {
  var t = String(v).trim().toLowerCase();
  return !(t === '0' || t === 'false' || t === 'no' || t === 'n');
}

function addItem_(req) {
  var sh = SpreadsheetApp.getActive().getSheetByName(ITEMS_SHEET);
  if (!sh) return { ok: false, error: 'missing_items_tab' };
  var col = columns_(sh);
  var data = sh.getDataRange().getValues();

  var type = str_(req.type).toLowerCase();
  if (type !== 'service' && type !== 'sale') return { ok: false, error: 'bad_type' };
  var name = str_(req.name), category = str_(req.category), details = str_(req.details), note = str_(req.price_note);
  if (!name || name.length > 100) return { ok: false, error: 'bad_name' };
  if (!category || category.length > 60) return { ok: false, error: 'bad_category' };
  if (details.length > 200) return { ok: false, error: 'bad_details' };
  if (note.length > 60) return { ok: false, error: 'bad_note' };
  var price = money_(req.price);
  if (isNaN(price)) return { ok: false, error: 'bad_price' };
  var cost = money_(req.cost_price);
  if (isNaN(cost)) return { ok: false, error: 'bad_cost' };
  var code = str_(req.barcode);
  if (code.length > 64) return { ok: false, error: 'bad_barcode' };

  var maxService = 0, maxSale = 100;
  for (var r = 1; r < data.length; r++) {
    var id = Number(data[r][col.id]);
    if (!isFinite(id) || id <= 0) continue;
    if (id <= 99) { if (id > maxService) maxService = id; }
    else if (id >= 101) { if (id > maxSale) maxSale = id; }
    if (code !== '' && str_(data[r][col.barcode]) === code) return { ok: false, error: 'barcode_in_use', item_id: id };
    if (str_(data[r][col.type]).toLowerCase() === type && str_(data[r][col.category]) === category &&
        str_(data[r][col.name]) === name && str_(data[r][col.details]) === details && isActive_(data[r][col.active])) {
      return { ok: false, error: 'duplicate_item', item_id: id };
    }
  }
  var newId = type === 'service' ? maxService + 1 : maxSale + 1;
  if (type === 'service' && newId > 99) return { ok: false, error: 'no_free_id' };

  var width = sh.getLastColumn();
  var row = [];
  for (var c = 0; c < width; c++) row.push('');
  row[col.id] = newId; row[col.type] = type; row[col.category] = category; row[col.name] = name;
  row[col.details] = details; row[col.price] = price; row[col.price_note] = note;
  row[col.cost_price] = cost; row[col.stock] = 0; row[col.active] = 1; row[col.barcode] = code;

  var target = sh.getLastRow() + 1;
  sh.getRange(target, col.barcode + 1).setNumberFormat('@');
  sh.getRange(target, 1, 1, width).setValues([row]);

  log_(new Date(), String(req.user || ''), newId, 'add', '', type + ' | ' + category + ' | ' + name + ' | ' + details + ' | ' + price);
  var version = bumpVersion_();
  SpreadsheetApp.flush();
  return { ok: true, id: newId, data_version: version };
}

function editItem_(req) {
  var sh = SpreadsheetApp.getActive().getSheetByName(ITEMS_SHEET);
  if (!sh) return { ok: false, error: 'missing_items_tab' };
  var col = columns_(sh);
  var data = sh.getDataRange().getValues();

  var rowIndex = -1;
  for (var r = 1; r < data.length; r++) {
    if (Number(data[r][col.id]) === Number(req.id)) { rowIndex = r; break; }
  }
  if (rowIndex < 0) return { ok: false, error: 'item_not_found' };
  var cur = data[rowIndex];
  var has = function (k) { return req[k] !== undefined && req[k] !== null; };

  // Validate everything first, write afterwards. Each change: [field, column, old, new, asText]
  var changes = [];
  if (has('category')) {
    var category = str_(req.category);
    if (!category || category.length > 60) return { ok: false, error: 'bad_category' };
    if (category !== str_(cur[col.category])) changes.push(['category', col.category, cur[col.category], category, true]);
  }
  if (has('name')) {
    var name = str_(req.name);
    if (!name || name.length > 100) return { ok: false, error: 'bad_name' };
    if (name !== str_(cur[col.name])) changes.push(['name', col.name, cur[col.name], name, true]);
  }
  if (has('details')) {
    var details = str_(req.details);
    if (details.length > 200) return { ok: false, error: 'bad_details' };
    if (details !== str_(cur[col.details])) changes.push(['details', col.details, cur[col.details], details, true]);
  }
  if (has('price_note')) {
    var note = str_(req.price_note);
    if (note.length > 60) return { ok: false, error: 'bad_note' };
    if (note !== str_(cur[col.price_note])) changes.push(['price_note', col.price_note, cur[col.price_note], note, true]);
  }
  if (has('price')) {
    var price = money_(req.price);
    if (isNaN(price)) return { ok: false, error: 'bad_price' };
    if (price !== (Number(cur[col.price]) || 0)) changes.push(['price', col.price, cur[col.price], price, false]);
  }
  if (has('cost_price')) {
    var cost = money_(req.cost_price);
    if (isNaN(cost)) return { ok: false, error: 'bad_cost' };
    if (cost !== (Number(cur[col.cost_price]) || 0)) changes.push(['cost_price', col.cost_price, cur[col.cost_price], cost, false]);
  }
  if (has('barcode')) {
    var code = str_(req.barcode);
    if (code.length > 64) return { ok: false, error: 'bad_barcode' };
    if (code !== '') {
      for (var k = 1; k < data.length; k++) {
        if (k !== rowIndex && str_(data[k][col.barcode]) === code) return { ok: false, error: 'barcode_in_use', item_id: data[k][col.id] };
      }
    }
    if (code !== str_(cur[col.barcode])) changes.push(['barcode', col.barcode, cur[col.barcode], code, true]);
  }
  if (has('active')) {
    var wantActive = (req.active === true || req.active === 1 || req.active === '1');
    if (wantActive !== isActive_(cur[col.active])) changes.push(['active', col.active, cur[col.active], wantActive ? 1 : 0, false]);
  }

  if (changes.length === 0) return { ok: true, changed: false };

  var now = new Date();
  var user = String(req.user || '');
  changes.forEach(function (ch) {
    var cell = sh.getRange(rowIndex + 1, ch[1] + 1);
    if (ch[4]) cell.setNumberFormat('@');
    cell.setValue(ch[3]);
    log_(now, user, req.id, ch[0], ch[2], ch[3]);
  });
  var version = bumpVersion_();
  SpreadsheetApp.flush();
  return { ok: true, changed: true, data_version: version };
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
