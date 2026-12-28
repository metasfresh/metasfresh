-- Connect-Transport (CT): the snapshot of a send (CT_Send_Planning) also holds the return pickups its file was built from.
-- A snapshot row references exactly one of: a delivery planning or a return pickup. A pickup is in a send's snapshot at most once.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842470 (file prefix)
--   AD_Column 594084 (CT_Send_Planning.M_ReturnPickup_ID)
-- Reuses AD_Element 585770 (M_ReturnPickup_ID, created in 5842460).

-- 1. DDL
ALTER TABLE CT_Send_Planning ADD COLUMN M_ReturnPickup_ID NUMERIC(10);
ALTER TABLE CT_Send_Planning ADD CONSTRAINT MReturnPickup_CTSendPlanning FOREIGN KEY (M_ReturnPickup_ID) REFERENCES M_ReturnPickup (M_ReturnPickup_ID) DEFERRABLE INITIALLY DEFERRED;
CREATE INDEX CT_Send_Planning_ReturnPickup ON CT_Send_Planning (M_ReturnPickup_ID);
CREATE UNIQUE INDEX CT_Send_Planning_Send_ReturnPickup_UQ ON CT_Send_Planning (CT_Send_ID, M_ReturnPickup_ID) WHERE M_ReturnPickup_ID IS NOT NULL;

-- 2. AD_Column of the pickup reference
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, IsForceIncludeInGeneratedModel,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (594084 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100,
        542665, 585770, 'M_ReturnPickup_ID', 19, NULL, NULL, 10,
        'N', 'N', 'N', 'N', 'N', 'N', NULL,
        'N', 'N', 'N', 'Y', 'Y',
        NULL, 'de.metas.connecttransport', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 594084
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 3. The delivery planning reference becomes optional; exactly one of the two references is set
INSERT INTO t_alter_column VALUES ('ct_send_planning', 'M_Delivery_Planning_ID', 'NUMERIC(10)', NULL, 'NULL');
INSERT INTO t_alter_column VALUES ('ct_send_planning', 'M_Delivery_Planning_ID', NULL, 'NULL', NULL);
UPDATE AD_Column SET IsMandatory = 'N', Updated = TO_TIMESTAMP('2026-12-28 11:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = 542665 AND ColumnName = 'M_Delivery_Planning_ID';
ALTER TABLE CT_Send_Planning ADD CONSTRAINT CT_Send_Planning_PlanningXorPickup_check CHECK ((M_Delivery_Planning_ID IS NULL) <> (M_ReturnPickup_ID IS NULL));

-- 4. Propagate element translations to the new column
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585770);
