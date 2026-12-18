-- Production receipt line flag "Label printed": set by the mobile production step "Print Received HU QR-Codes"
-- once the label of the received HU was printed, so that a later partial receipt prints only the new HUs.

-- AD_Element
INSERT INTO AD_Element (AD_Client_ID, AD_Element_ID, AD_Org_ID, ColumnName, Created, CreatedBy, Description, EntityType, IsActive, Name, PrintName, Updated, UpdatedBy)
VALUES (0, 585734 /*From ID Server*/, 0, 'IsHULabelPrinted',
        TO_TIMESTAMP('2026-12-18 13:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
        'Das Etikett der empfangenen Handling Unit wurde in der mobilen Produktion gedruckt.',
        'de.metas.handlingunits', 'Y', 'Etikett gedruckt', 'Etikett gedruckt',
        TO_TIMESTAMP('2026-12-18 13:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, PO_Name, PO_PrintName, PO_Description, PO_Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, t.PO_Name, t.PO_PrintName, t.PO_Description, t.PO_Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585734
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID)
;

UPDATE AD_Element_Trl
SET Name = 'Label printed', PrintName = 'Label printed',
    Description = 'The label of the received handling unit was printed in mobile manufacturing.',
    IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-18 13:00:12', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585734 AND AD_Language = 'en_US'
;

/* DDL */ SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585734, 'en_US')
;

-- AD_Column (PP_Order_Qty = AD_Table 540807, EntityType de.metas.handlingunits)
INSERT INTO AD_Column (AD_Client_ID, AD_Column_ID, AD_Element_ID, AD_Org_ID, AD_Reference_ID, AD_Table_ID, ColumnName, Created, CreatedBy, DefaultValue, Description, EntityType, FieldLength, IsActive, IsAllowLogging, IsAlwaysUpdateable, IsAutoApplyValidationRule, IsAutocomplete, IsCalculated, IsDimension, IsEncrypted, IsForceIncludeInGeneratedModel, IsGenericZoomKeyColumn, IsGenericZoomOrigin, IsIdentifier, IsKey, IsLazyLoading, IsMandatory, IsParent, IsSelectionColumn, IsStaleable, IsSyncDatabase, IsTranslated, IsUpdateable, IsUseDocSequence, Name, PersonalDataCategory, SeqNo, Updated, UpdatedBy, Version)
VALUES (0, 593997 /*From ID Server*/, 585734 /*From ID Server*/, 0, 20, 540807, 'IsHULabelPrinted',
        TO_TIMESTAMP('2026-12-18 13:01:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'N',
        'Das Etikett der empfangenen Handling Unit wurde in der mobilen Produktion gedruckt.',
        'de.metas.handlingunits', 1, 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'Y', 'N', 'N', 'N', 'N', 'N', 'Y', 'N', 'Etikett gedruckt', 'NP', 0,
        TO_TIMESTAMP('2026-12-18 13:01:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 0)
;

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 593997
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID)
;

/* DDL */ SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585734, 'en_US')
;

-- DDL: new column, existing rows get 'N' (an order in progress at rollout reprints its earlier labels once, as before; no label is lost)
/* DDL */ SELECT public.db_alter_table('PP_Order_Qty','ALTER TABLE public.PP_Order_Qty ADD COLUMN IsHULabelPrinted CHAR(1) DEFAULT ''N'' NOT NULL CHECK (IsHULabelPrinted IN (''Y'', ''N''))')
;
