/*
 * Connect-Transport feedback import (Logics Connect-Transport -> metasfresh), spec 1.9.
 *
 * Input:  the content of ONE feedback CSV file, decoded from ISO-8859-1 by the import route.
 *         Header-driven (columns are looked up by name), field delimiter ';', every field in '"' ('""' inside a quoted field = one '"'),
 *         row separator CR LF (a lone LF or a lone CR is accepted).
 * Output: {"events":[{eventType, eventTimestamp, eventFnc, orderKey, side, stopPosition, tourRef, driverName, driverEMail,
 *                     tourStart, etaArrived, etaDone, resultCode, resultText, pdfFileName, resultSignee}]}
 *
 * - one event per stop and event: the package rows of a stop (same ORDER_KEY, same EVENT_TYPE and EVENT_TIMESTAMP) are one event;
 * - orderKey is ORDER_KEY without its 'A_' / 'Z_' prefix (pickup / delivery side, see 'side');
 * - rows without that prefix (depot start / end) and 'lastmileinfo' rows give no event;
 * - an empty field is the empty string; stopPosition (NR) and eventTimestamp (ms since epoch) are numbers, null when not numeric;
 * - '%NEWLINE%' is decoded to a line feed and '%uXXXX' to that UTF-16 character, in every field;
 * - whether a key belongs to metasfresh and whether an event is applicable (e.g. empty tourRef) is decided by the backend, not here.
 */

var REQUIRED_COLUMNS = ['ORDER_KEY', 'EVENT_TYPE'];
var STOP_KEY_PREFIX = /^([AZ])_(.*)$/i;

/** Splits the file into rows of fields. Throws on an unterminated quoted field (a truncated file). */
function parseCsv(text) {
	var rows = [];
	var row = [];
	var field = '';
	var isInQuotedField = false;
	var hasFieldStarted = false;

	function endRow() {
		if (hasFieldStarted || row.length > 0) {
			row.push(field);
			rows.push(row);
		}
		row = [];
		field = '';
		hasFieldStarted = false;
	}

	for (var i = 0; i < text.length; i++) {
		var c = text.charAt(i);
		if (isInQuotedField) {
			if (c === '"') {
				if (text.charAt(i + 1) === '"') {
					field += '"';
					i++;
				} else {
					isInQuotedField = false;
				}
			} else {
				field += c;
			}
		} else if (c === '"') {
			isInQuotedField = true;
			hasFieldStarted = true;
		} else if (c === ';') {
			row.push(field);
			field = '';
			hasFieldStarted = true;
		} else if (c === '\r' || c === '\n') {
			if (c === '\r' && text.charAt(i + 1) === '\n') {
				i++;
			}
			endRow();
		} else {
			field += c;
			hasFieldStarted = true;
		}
	}
	if (isInQuotedField) {
		throw new Error('Unterminated quoted field: the file is truncated or not a spec 1.9 CSV');
	}
	endRow();
	return rows;
}

function decode(value) {
	return value
		.replace(/%NEWLINE%/g, '\n')
		.replace(/%u([0-9a-fA-F]{4})/g, function (m, hex) {
			return String.fromCharCode(parseInt(hex, 16));
		});
}

function toNumberOrNull(value) {
	return /^-?\d+$/.test(value) ? Number(value) : null;
}

function transform(messageToMetasfresh) {
	var text = String(messageToMetasfresh).replace(/^\uFEFF/, '');
	var rows = parseCsv(text);
	if (rows.length === 0) {
		return JSON.stringify({events: []});
	}

	var index = {};
	for (var h = 0; h < rows[0].length; h++) {
		index[rows[0][h]] = h;
	}
	for (var r = 0; r < REQUIRED_COLUMNS.length; r++) {
		if (index[REQUIRED_COLUMNS[r]] === undefined) {
			throw new Error('Not a spec 1.9 feedback file: column ' + REQUIRED_COLUMNS[r] + ' is missing');
		}
	}

	function get(row, column) {
		var i = index[column];
		return i === undefined || i >= row.length ? '' : decode(row[i]);
	}

	var events = [];
	var seen = {};
	for (var i = 1; i < rows.length; i++) {
		var row = rows[i];
		var eventType = get(row, 'EVENT_TYPE');
		var keyMatch = STOP_KEY_PREFIX.exec(get(row, 'ORDER_KEY'));
		if (eventType === 'lastmileinfo' || keyMatch === null) {
			continue;
		}

		var dedupKey = eventType + '|' + keyMatch[0].toUpperCase() + '|' + get(row, 'EVENT_TIMESTAMP');
		if (seen[dedupKey]) {
			continue;
		}
		seen[dedupKey] = true;

		events.push({
			eventType: eventType,
			eventTimestamp: toNumberOrNull(get(row, 'EVENT_TIMESTAMP')),
			eventFnc: get(row, 'EVENT_FNC'),
			orderKey: keyMatch[2],
			side: keyMatch[1].toUpperCase(),
			stopPosition: toNumberOrNull(get(row, 'NR')),
			tourRef: get(row, 'TOUR_REF'),
			driverName: get(row, 'TOUR_DRIVER_NAME'),
			driverEMail: get(row, 'TOUR_DRIVER_EMAIL'),
			tourStart: get(row, 'TOUR_START'),
			etaArrived: get(row, 'ETA_ARRIVED'),
			etaDone: get(row, 'ETA_DONE'),
			resultCode: get(row, 'ORDER_RESULT_CODE'),
			resultText: get(row, 'ORDER_RESULT_TEXT'),
			pdfFileName: get(row, 'ORDER_RESULT_PDF_FILENAME'),
			resultSignee: get(row, 'ORDER_RESULT_SIGNEE')
		});
	}
	return JSON.stringify({events: events});
}
