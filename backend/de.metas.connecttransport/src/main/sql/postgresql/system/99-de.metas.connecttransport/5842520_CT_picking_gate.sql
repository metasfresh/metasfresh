-- Connect-Transport (CT): picking gate. A Connect-Transport order is offered for picking only when Connect-Transport's tour assignment for its
-- stop was received after the run's final send, or when the back office released it for picking by hand.
-- New column M_Delivery_Planning.CT_PickingReleasedAt: when the back office released the planning for picking without Connect-Transport
-- (empty = not released by hand). Integration state: EntityType de.metas.connecttransport, force-included in the generated model, no default,
-- CloningStrategy 'SK' (do not copy).
-- New message: the job start of an order that is not released.
-- Base-language texts are German; en_US and fr_CH are translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842520 (file prefix)
--   AD_Element 585773 (CT_PickingReleasedAt)
--   AD_Column 594085
--   AD_Message 546131 (de.metas.connecttransport.OrderNotReleasedForPicking)

-- 1. Physical column (DDL first, before any row-DML)
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_PickingReleasedAt TIMESTAMP WITH TIME ZONE;

-- 2. Element
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585773 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_PickingReleasedAt', 'Ohne CT zur Kommissionierung freigegeben', 'Ohne CT zur Kommissionierung freigegeben', 'Zeitpunkt, zu dem das Backoffice den Auftrag ohne Connect-Transport zur Kommissionierung freigegeben hat.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585773
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Released for picking without CT', PrintName = 'Released for picking without CT', Description = 'Time at which the back office released the order for picking without Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-28 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585773;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Libéré pour la préparation sans CT', PrintName = 'Libéré pour la préparation sans CT', Description = 'Moment auquel le back-office a libéré la commande pour la préparation sans Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-28 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585773;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585773;

-- 3. Column on M_Delivery_Planning (AD_Table_ID 542259)
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version, IsForceIncludeInGeneratedModel, CloningStrategy)
VALUES
(594085 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:01:01','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585773, 'CT_PickingReleasedAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK');

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 594085
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 4. Propagate the element translations to the column
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585773);

-- 5. Message: de.metas.connecttransport.OrderNotReleasedForPicking (error at the job start); {0} = order number
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546131 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 10:02:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Auftrag {0} ist nicht zur Kommissionierung freigegeben (Connect-Transport)', 'E', NULL, TO_TIMESTAMP('2026-12-28 10:02:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrderNotReleasedForPicking')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546131
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Order {0} is not released for picking (Connect-Transport)', Updated = TO_TIMESTAMP('2026-12-28 10:02:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546131
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La commande {0} n''''est pas libérée pour la préparation (Connect-Transport)', Updated = TO_TIMESTAMP('2026-12-28 10:02:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546131
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:02:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546131
;
