/*
 * Connect-Transport CSV v2.0 export (metasfresh -> Logics Connect-Transport).
 *
 * Input:  JSON array of stops, as returned by the outbound-data process CT_Send_OutboundJSON (one object per stop, see JsonCTStop / JsonCTStopItem).
 * Output: the pipe-separated CSV (header + one row per item), line ending CR LF.
 *         Field delimiter '|', quote character '"' (used when a field contains '|', '"', CR or LF), '"' inside a field is doubled.
 *         The file encoding is set by the SFTP charset of the endpoint (without one, Camel's default applies); the Euro sign is written as €,
 *         so the charset must be cp1252 or UTF-8 (ISO-8859-1 cannot encode €).
 *
 * Pickup stops swap the roles: A = customer, Z = depot.
 */

var COLUMNS = [
	'TOUR_NAME', 'ORDER_KEY', 'ORDER_DESCRIPTION', 'ORDER_WEIGHT', 'ORDER_SPACE', 'SKILLS',
	'ITEM_BARCODE', 'ITEM_DESCRIPTION', 'ITEM_WEIGHT', 'ITEM_SPACE',
	'A_ITEM_RETURNCODE', 'Z_ITEM_RETURNCODE',
	'A_NAME', 'Z_NAME',
	'A_ADDRESS_STREET', 'Z_ADDRESS_STREET',
	'A_ADDRESS_ADDITIONAL', 'Z_ADDRESS_ADDITIONAL',
	'A_ADDRESS_POSTCODE', 'Z_ADDRESS_POSTCODE',
	'A_ADDRESS_CITY', 'Z_ADDRESS_CITY',
	'A_ADDRESS_COUNTRYCODE', 'Z_ADDRESS_COUNTRYCODE',
	'A_ADDRESS_ONE_STRING', 'Z_ADDRESS_ONE_STRING',
	'A_PHONE', 'Z_PHONE',
	'A_EMAIL', 'Z_EMAIL',
	'A_ORDER_REMARK', 'Z_ORDER_REMARK',
	'A_ORDER_TIME_EARLIEST', 'Z_ORDER_TIME_EARLIEST',
	'A_ORDER_TIME_LATEST', 'Z_ORDER_TIME_LATEST',
	'A_ORDER_SERVICE_TIME', 'Z_ORDER_SERVICE_TIME',
	'A_PLACE_ID', 'Z_PLACE_ID',
	'Z_ASG',
	'A_ORDER_ERP_REF', 'Z_ORDER_ERP_REF',
	'A_ADDRESS_LATITUDE', 'Z_ADDRESS_LATITUDE',
	'A_ADDRESS_LONGITUDE', 'Z_ADDRESS_LONGITUDE',
	'ITEM_ERP_REF'
];

var EURO = '€';
var EOL = '\r\n';

function isBlank(v) {
	return v === null || v === undefined || v === '';
}

function str(v) {
	return isBlank(v) ? '' : String(v);
}

/** German decimal with 2 decimals, e.g. 1000 -> "1000,00" */
function de2(v) {
	var n = Number(v);
	if (isNaN(n)) {
		n = 0;
	}
	return (Math.round(n * 100) / 100).toFixed(2).replace('.', ',');
}

/** coordinate with a decimal comma and its full precision (not rounded like de2), e.g. 47.9659967308322 -> "47,9659967308322"; empty stays empty */
function deCoordinate(v) {
	return isBlank(v) ? '' : String(v).replace('.', ',');
}

/** quantity: integer as is, otherwise German decimal. Assumes integer quantities (piece goods); a fractional qty is printed unrounded, with a decimal comma. */
function qtyText(v) {
	var n = Number(v);
	return n % 1 === 0 ? String(n) : String(n).replace('.', ',');
}

function quote(v) {
	var s = str(v);
	if (/[|"\r\n]/.test(s)) {
		return '"' + s.replace(/"/g, '""') + '"';
	}
	return s;
}

function tourName(stop) {
	var d = stop.runDate.split('-'); // yyyy-MM-dd
	return d[0] + '_' + d[1] + '_' + d[2] + '_' + (stop.tourType === 'N' ? 'Nachttour' : 'Tagtour');
}

function runDateDe(stop) {
	var d = stop.runDate.split('-');
	return d[2] + '.' + d[1] + '.' + d[0];
}

function oneString(street, postcode, city, country) {
	var parts = [];
	var candidates = [street, postcode, city, country];
	for (var i = 0; i < candidates.length; i++) {
		var part = str(candidates[i]).trim();
		if (part !== '') {
			parts.push(part);
		}
	}
	return parts.join(' ');
}

function orderDescription(stop) {
	var parts = [];
	for (var i = 0; i < stop.items.length; i++) {
		var item = stop.items[i];
		parts.push(qtyText(item.qty) + 'x ' + (isBlank(item.brand) ? '' : item.brand + ' ') + item.productName);
	}
	return parts.join(' / ');
}

/** starts with the order reference: the customer's order reference if the order has one, else the order number (decided by metasfresh) */
function itemDescription(stop, item) {
	var text = '/ ' + item.orderReference + ' / ' + qtyText(item.qty) + 'x ' + item.productNo + ' - '
		+ (isBlank(item.brand) ? '' : item.brand + ' - ') + item.productName;
	if (stop.shipmentPricePrinted === true && !isBlank(item.priceActual)) {
		text += ' - ' + de2(item.priceActual) + ' ' + EURO;
	}
	text += '  ';
	if (!isBlank(item.endCustomerReference)) {
		text += ' (Kommission: ' + item.endCustomerReference + ')';
	}
	return text;
}

/** a place ID keyed by the customer number: customer number and postcode; the customer number alone without a postcode */
function placeId(customerNo, postal) {
	return str(postal).trim() === '' ? customerNo : customerNo + '-' + postal;
}

function depotParty(stop) {
	return {
		name: stop.depotName,
		street: stop.depotAddress1,
		postcode: stop.depotPostal,
		city: stop.depotCity,
		country: stop.depotCountryCode
	};
}

function customerParty(stop) {
	return {
		name: stop.customerName,
		street: stop.address1,
		postcode: stop.postal,
		city: stop.city,
		country: stop.countryCode
	};
}

function fillParty(row, side, party) {
	row[side + '_NAME'] = party.name;
	row[side + '_ADDRESS_STREET'] = party.street;
	row[side + '_ADDRESS_POSTCODE'] = party.postcode;
	row[side + '_ADDRESS_CITY'] = party.city;
	row[side + '_ADDRESS_COUNTRYCODE'] = party.country;
	row[side + '_ADDRESS_ONE_STRING'] = oneString(party.street, party.postcode, party.city, party.country);
}

/** the item's own part of ITEM_ERP_REF: the shipment schedule of an order line, R + the id of a return pickup */
function itemErpRefId(item) {
	return isBlank(item.returnPickupId) ? item.shipmentScheduleId : 'R' + item.returnPickupId;
}

function buildRow(stop, item) {
	var isPickup = stop.direction === 'P';
	// a delivery: its order numbers and the customer number; a pickup: its pickup numbers (R<id>) only
	var orderErpRef = isPickup ? stop.orderNos.join('/') : stop.orderNos.join('/') + '-' + stop.customerNo + '-';

	var row = {
		TOUR_NAME: tourName(stop),
		ORDER_KEY: stop.stopKey,
		ORDER_DESCRIPTION: orderDescription(stop),
		ORDER_WEIGHT: de2(stop.weightKg),
		ORDER_SPACE: de2(stop.space),
		SKILLS: '',
		ITEM_BARCODE: item.gtin,
		ITEM_DESCRIPTION: itemDescription(stop, item),
		ITEM_WEIGHT: de2(item.unitGrossWeightKg),
		ITEM_SPACE: de2(item.spaceQty),
		A_ITEM_RETURNCODE: '300',
		Z_ITEM_RETURNCODE: isPickup ? '400' : '',
		Z_EMAIL: stop.email,
		Z_ORDER_REMARK: stop.deliveryInfo,
		A_ORDER_ERP_REF: orderErpRef,
		Z_ORDER_ERP_REF: orderErpRef,
		ITEM_ERP_REF: itemErpRefId(item) + '-' + stop.customerNo + '-' + item.productNo + '-' + runDateDe(stop)
	};

	if (isPickup) {
		// A = customer, Z = depot; no time window, no Z_ASG
		fillParty(row, 'A', customerParty(stop));
		fillParty(row, 'Z', depotParty(stop));
		row.A_PLACE_ID = placeId(stop.customerNo, stop.postal);
		row.Z_PLACE_ID = placeId(stop.customerNo, stop.depotPostal);
		row.A_ADDRESS_LATITUDE = deCoordinate(stop.latitude);
		row.A_ADDRESS_LONGITUDE = deCoordinate(stop.longitude);
	} else {
		// A = depot (with time window, no coordinates), Z = delivery address
		fillParty(row, 'A', depotParty(stop));
		fillParty(row, 'Z', customerParty(stop));
		row.A_PLACE_ID = stop.depotPlaceId;
		row.Z_PLACE_ID = placeId(stop.customerNo, stop.postal);
		row.A_ORDER_TIME_EARLIEST = stop.depotTimeEarliest;
		row.A_ORDER_TIME_LATEST = stop.depotTimeLatest;
		row.Z_ASG = stop.dropOffPermission;
		row.Z_ADDRESS_LATITUDE = deCoordinate(stop.latitude);
		row.Z_ADDRESS_LONGITUDE = deCoordinate(stop.longitude);
	}
	return row;
}

function toLine(row) {
	var fields = [];
	for (var i = 0; i < COLUMNS.length; i++) {
		fields.push(quote(row[COLUMNS[i]]));
	}
	return fields.join('|');
}

function transform(messageFromMetasfresh) {
	var stops = JSON.parse(messageFromMetasfresh);
	var lines = [COLUMNS.join('|')];
	for (var s = 0; s < stops.length; s++) {
		var stop = stops[s];
		for (var i = 0; i < stop.items.length; i++) {
			lines.push(toLine(buildRow(stop, stop.items[i])));
		}
	}
	return lines.join(EOL) + EOL;
}
