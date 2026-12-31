-- Shorter label for M_Product.AllowanceChargeServiceCode (the former one was cut off in the Product window):
-- the reference "UN/EDIFACT 7161" moves from the name into the description. AD_Element 585765.

UPDATE AD_Element_Trl SET Name = 'EDI-Leistungscode', PrintName = 'EDI-Leistungscode', Description = 'Code nach UN/EDIFACT 7161 für Zu- und Abschläge in EDI-Rechnungen', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Element_ID = 585765 AND AD_Language IN ('de_DE', 'de_CH')
;
UPDATE AD_Element_Trl SET Name = 'EDI service code', PrintName = 'EDI service code', Description = 'UN/EDIFACT 7161 code for allowances and charges in EDI invoices', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Element_ID = 585765 AND AD_Language = 'en_US'
;
UPDATE AD_Element_Trl SET Name = 'Code de service EDI', PrintName = 'Code de service EDI', Description = 'Code UN/EDIFACT 7161 pour remises et frais dans les factures EDI', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Element_ID = 585765 AND AD_Language = 'fr_CH'
;

-- propagate to AD_Element, AD_Column and AD_Field (incl. their translations)
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585765)
;

-- AD_UI_Element is not covered by the propagation
UPDATE AD_UI_Element SET Name = 'EDI-Leistungscode', Updated = TO_TIMESTAMP('2026-12-28 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_UI_Element_ID = 657036
;
