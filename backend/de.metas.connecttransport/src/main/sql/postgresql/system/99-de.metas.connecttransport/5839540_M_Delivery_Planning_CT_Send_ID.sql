-- Connect-Transport (CT): M_Delivery_Planning.CT_Send_ID = the CT_Send that last keyed the planning (written on every planning a send keys).
-- The final-send lock covers exactly the plannings of the succeeded final send (AC14); an early "send final now" ends the run's sends (AC1).
-- Also: the confirmation text of "send final now" (AD_Process.Description) says that orders entered later go to the next delivery day's run (AC36).
-- The element CT_Send_ID (585684, "CT-Versand") already exists (5838690) and is reused.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839540 (file prefix)
--   AD_Column 593970

-- 1. Physical column
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_Send_ID NUMERIC(10);
ALTER TABLE M_Delivery_Planning ADD CONSTRAINT CTSend_MDeliveryPlanning FOREIGN KEY (CT_Send_ID) REFERENCES CT_Send (CT_Send_ID) DEFERRABLE INITIALLY DEFERRED;

-- 2. AD_Column (M_Delivery_Planning, AD_Table_ID 542259; element 585684; list/search-less table-direct reference 19; CloningStrategy SK = machine-set state, not copied)
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version, CloningStrategy)
VALUES
(593970 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-09 20:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-09 20:00:00','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585684, 'CT_Send_ID', 19, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0, 'SK');
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 593970
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585684);

-- 3. Confirmation of "send final now" (AD_Process.Description, shown as the dialog text): base language = German, en_US = English
UPDATE AD_Process SET Description = 'Sendet den endgültigen Stand des Laufs jetzt an Connect-Transport (auch als erneutes endgültiges Senden, solange keine Tour zugewiesen und keine Kommissionierung gestartet ist). Aufträge, die danach erfasst werden – auch vor dem Bestellschluss –, gehen in den Lauf des nächsten Liefertags, außer der Disponent lädt erneut hoch.',
    Updated = TO_TIMESTAMP('2026-12-09 20:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703;
UPDATE AD_Process_Trl SET IsTranslated = 'Y',
    Description = 'Sendet den endgültigen Stand des Laufs jetzt an Connect-Transport (auch als erneutes endgültiges Senden, solange keine Tour zugewiesen und keine Kommissionierung gestartet ist). Aufträge, die danach erfasst werden – auch vor dem Bestellschluss –, gehen in den Lauf des nächsten Liefertags, außer der Disponent lädt erneut hoch.',
    Updated = TO_TIMESTAMP('2026-12-09 20:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703 AND AD_Language IN ('de_DE', 'de_CH');
UPDATE AD_Process_Trl SET IsTranslated = 'Y',
    Description = 'Sends the final snapshot of the run to Connect-Transport now (also as a final re-send while no tour is assigned and no picking started). Orders entered after this – even before the cut-off – go to the next delivery day''s run unless the dispatcher re-uploads.',
    Updated = TO_TIMESTAMP('2026-12-09 20:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703 AND AD_Language NOT IN ('de_DE', 'de_CH');
