-- C_InvoiceLine.GroupCompensationPercentage / GroupCompensationBaseAmt: percentage and base amount of a group
-- compensation invoice line, set when the line is created (IsCalculated: a copied line starts empty). No window field.
-- Reused elements: 543460 (GroupCompensationPercentage), 543464 (GroupCompensationBaseAmt)
-- IDs allocated from idserver.metas.de on 2026-12-22: AD_Column 594050, 594051

-- GroupCompensationPercentage (C_InvoiceLine = AD_Table 333)
INSERT INTO AD_Column (AD_Client_ID, AD_Org_ID, AD_Column_ID, AD_Element_ID, AD_Table_ID, AD_Reference_ID, ColumnName, Name, Description, EntityType, FieldLength, CloningStrategy, PersonalDataCategory, SeqNo, Version, Created, CreatedBy, Updated, UpdatedBy, IsActive, IsAllowLogging, IsAlwaysUpdateable, IsAutoApplyValidationRule, IsAutocomplete, IsCalculated, IsDimension, IsEncrypted, IsForceIncludeInGeneratedModel, IsGenericZoomKeyColumn, IsGenericZoomOrigin, IsIdentifier, IsKey, IsLazyLoading, IsMandatory, IsParent, IsSelectionColumn, IsStaleable, IsSyncDatabase, IsTranslated, IsUpdateable, IsUseDocSequence)
VALUES (0, 0, 594050 /*From ID Server*/, 543460, 333, 22, 'GroupCompensationPercentage', 'Gruppen Preisminderung', NULL, 'D', 10, 'XX', 'NP', 0, 0, TO_TIMESTAMP('2026-12-22 17:50:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:50:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N')
;

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Column_ID = 594050
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID)
;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(543460)
;

/* DDL */ SELECT public.db_alter_table('C_InvoiceLine', 'ALTER TABLE public.C_InvoiceLine ADD COLUMN GroupCompensationPercentage NUMERIC')
;

-- GroupCompensationBaseAmt (C_InvoiceLine = AD_Table 333)
INSERT INTO AD_Column (AD_Client_ID, AD_Org_ID, AD_Column_ID, AD_Element_ID, AD_Table_ID, AD_Reference_ID, ColumnName, Name, Description, EntityType, FieldLength, CloningStrategy, PersonalDataCategory, SeqNo, Version, Created, CreatedBy, Updated, UpdatedBy, IsActive, IsAllowLogging, IsAlwaysUpdateable, IsAutoApplyValidationRule, IsAutocomplete, IsCalculated, IsDimension, IsEncrypted, IsForceIncludeInGeneratedModel, IsGenericZoomKeyColumn, IsGenericZoomOrigin, IsIdentifier, IsKey, IsLazyLoading, IsMandatory, IsParent, IsSelectionColumn, IsStaleable, IsSyncDatabase, IsTranslated, IsUpdateable, IsUseDocSequence)
VALUES (0, 0, 594051 /*From ID Server*/, 543464, 333, 12, 'GroupCompensationBaseAmt', 'Compensation base amount', 'Base amount for calculating percentage group compensation', 'D', 10, 'XX', 'NP', 0, 0, TO_TIMESTAMP('2026-12-22 17:51:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:51:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N')
;

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Column_ID = 594051
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID)
;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(543464)
;

/* DDL */ SELECT public.db_alter_table('C_InvoiceLine', 'ALTER TABLE public.C_InvoiceLine ADD COLUMN GroupCompensationBaseAmt NUMERIC')
;
