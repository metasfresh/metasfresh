-- Connect-Transport (CT): back-office process "release for picking without Connect-Transport" on the sales order (C_Order) + its mandatory note
-- parameter + the comment the release writes on the order.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842540 (file prefix)
--   AD_Process 585718
--   AD_Element 585774 (CT_PickingReleaseNote)
--   AD_Process_Para 543387
--   AD_Table_Process 541720
--   AD_Message 546132 (de.metas.connecttransport.PickingReleasedComment)
-- The base-language texts are German (the dialog text is AD_Process.Description, shown as the confirmation); en_US and fr_CH are translated.

-- 1. AD_Element for the process parameter (label de 'Notiz' / en 'Note'; not named "Description", so the dialog cannot prefill it from the sales order's own Description column)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585774 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 11:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_PickingReleaseNote', 'Notiz', 'Notiz', 'Warum der Auftrag ohne Connect-Transport zur Kommissionierung freigegeben wird.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585774
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Note', PrintName = 'Note', Description = 'Why the order is released for picking without Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-28 11:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585774;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Note', PrintName = 'Note', Description = 'Pourquoi la commande est libérée pour la préparation sans Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-28 11:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585774;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 11:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585774;

-- 2. AD_Process: no ShowHelp, so the dialog opens because of the mandatory parameter; its text is the Description (the confirmation)
INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585718 /*From ID Server*/, '3', 'de.metas.connecttransport.picking.process.C_Order_CT_ReleaseForPicking', TO_TIMESTAMP('2026-12-28 11:00:04','YYYY-MM-DD HH24:MI:SS'), 100, 'Auftrag ohne Connect-Transport zur Kommissionierung freigeben? Er wird dann kommissioniert, ohne dass Connect-Transport ihn einer Tour zugeordnet hat.', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Ohne Connect-Transport zur Kommissionierung freigeben', 'Java', TO_TIMESTAMP('2026-12-28 11:00:04','YYYY-MM-DD HH24:MI:SS'), 100, 'C_Order_CT_ReleaseForPicking')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585718
AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Release for picking without Connect-Transport', Description = 'Release the order for picking without Connect-Transport? It is then picked without Connect-Transport having assigned it to a tour.', Updated = TO_TIMESTAMP('2026-12-28 11:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_ID = 585718
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Libérer pour la préparation sans Connect-Transport', Description = 'Libérer la commande pour la préparation sans Connect-Transport ? Elle est alors préparée sans que Connect-Transport l''ait affectée à une tournée.', Updated = TO_TIMESTAMP('2026-12-28 11:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Process_ID = 585718
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 11:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_CH' AND AD_Process_ID = 585718
;

-- 3. The mandatory parameter CT_PickingReleaseNote (String, centrally maintained from its element)
INSERT INTO AD_Process_Para (AD_Client_ID, AD_Org_ID, AD_Process_Para_ID, AD_Process_ID, AD_Element_ID, AD_Reference_ID, ColumnName, Created, CreatedBy, Description, EntityType, FieldLength, IsActive, IsAutocomplete, IsCentrallyMaintained, IsEncrypted, IsMandatory, IsRange, Name, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 543387 /*From ID Server*/, 585718, 585774, 10, 'CT_PickingReleaseNote', TO_TIMESTAMP('2026-12-28 11:00:08','YYYY-MM-DD HH24:MI:SS'), 100, 'Warum der Auftrag ohne Connect-Transport zur Kommissionierung freigegeben wird.', 'de.metas.connecttransport', 255, 'Y', 'N', 'Y', 'N', 'Y', 'N', 'Notiz', 10, TO_TIMESTAMP('2026-12-28 11:00:08','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Process_Para_Trl (AD_Language, AD_Process_Para_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_Para_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process_Para t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_Para_ID = 543387
AND NOT EXISTS (SELECT 1 FROM AD_Process_Para_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_Para_ID = t.AD_Process_Para_ID)
;

-- the parameter's name/description follow its element (centrally maintained)
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585774);

-- 4. The process on the sales order window (table C_Order; the precondition limits it to sales orders with an open Connect-Transport schedule)
INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541720 /*From ID Server*/, 585718, t.AD_Table_ID, TO_TIMESTAMP('2026-12-28 11:00:09','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-28 11:00:09','YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'C_Order'
;

-- 5. de.metas.connecttransport.PickingReleasedComment: comment on the sales order; {0} = user, {1} = date and time, {2} = note
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546132 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 11:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Ohne Connect-Transport zur Kommissionierung freigegeben von {0} am {1}: {2}', 'I', NULL, TO_TIMESTAMP('2026-12-28 11:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.PickingReleasedComment')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546132
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Released for picking without Connect-Transport by {0} on {1}: {2}', Updated = TO_TIMESTAMP('2026-12-28 11:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546132
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Libéré pour la préparation sans Connect-Transport par {0} le {1} : {2}', Updated = TO_TIMESTAMP('2026-12-28 11:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546132
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 11:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546132
;
