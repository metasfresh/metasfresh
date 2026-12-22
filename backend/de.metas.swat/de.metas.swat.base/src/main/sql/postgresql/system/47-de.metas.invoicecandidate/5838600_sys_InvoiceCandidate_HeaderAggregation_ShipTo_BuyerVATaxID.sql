-- Sales invoice candidates whose deliveries carry different buyer VAT IDs (the delivery location's own VAT ID) never end up on the same invoice.
-- New aggregation attribute "ShipTo_BuyerVATaxID", resolved right before invoicing, per shipment line:
-- the VAT ID of the shipment's delivery location (without a shipment line: the order's delivery location); purchase candidates are not split by it.
-- C_Aggregation_Attribute has no _Trl table, so Name/Description are German (base language).
-- Added to the default header aggregation 1000000 "invoicing-agg-std", which the other header aggregations include.

-- C_Aggregation_Attribute_ID 540004, C_AggregationItem_ID 540132 (from ID server)

INSERT INTO C_Aggregation_Attribute (AD_Client_ID, AD_Org_ID, AD_Table_ID, C_Aggregation_Attribute_ID, Code, Created, CreatedBy, Description, EntityType, IsActive, Name, Type, Updated, UpdatedBy)
VALUES (0, 0, 540270, 540004 /*From ID Server*/, 'ShipTo_BuyerVATaxID',
        TO_TIMESTAMP('2026-12-04 16:40:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
        'Fasst Verkaufs-Rechnungskandidaten pro USt-IdNr. des Käufers der Lieferadresse zusammen (die eigene USt-IdNr. der Lieferadresse)',
        'de.metas.invoicecandidate', 'Y', 'Pro USt-IdNr. des Käufers der Lieferadresse', 'A',
        TO_TIMESTAMP('2026-12-04 16:40:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO C_AggregationItem (AD_Client_ID, AD_Org_ID, C_Aggregation_Attribute_ID, C_Aggregation_ID, C_AggregationItem_ID, Created, CreatedBy, EntityType, IsActive, Type, Updated, UpdatedBy)
VALUES (1000000, 1000000, 540004, 1000000, 540132 /*From ID Server*/,
        TO_TIMESTAMP('2026-12-04 16:40:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
        'de.metas.invoicecandidate', 'Y', 'ATR',
        TO_TIMESTAMP('2026-12-04 16:40:01', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
