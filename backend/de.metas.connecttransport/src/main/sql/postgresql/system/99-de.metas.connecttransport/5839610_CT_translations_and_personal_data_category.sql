-- Connect-Transport (CT): German base texts and translations, personal-data category of the free-text columns.
-- 1. AD_Message CTLockedByFinalSend: German base text, translations for all system languages, en_US + de_DE + de_CH marked translated.
-- 2. AD_Process "Send final now": German name (base + de_CH), English stays in en_US.
-- 3. AD_Element SftpCharset: French texts for fr_CH, propagated to the column and field.
-- 4. PersonalDataCategory 'P' for the free-text columns that can carry names or number plates of end customers.
-- No new IDs besides the file prefix:
--   AD_MigrationScript 5839610 (file prefix, from the central ID server)

-- 1. AD_Message 546043
UPDATE AD_Message SET MsgText = 'Der Auftrag ist durch den Connect-Transport-Endversand gesperrt', Updated = TO_TIMESTAMP('2026-12-10 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546043;
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID = 546043
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID);
UPDATE AD_Message_Trl SET MsgText = 'Order is locked by the Connect-Transport final send', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-10 10:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546043 AND AD_Language = 'en_US';
UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-10 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546043 AND AD_Language IN ('de_DE', 'de_CH');

-- 2. AD_Process 585703 (self-owned name: base row and base-language translation rows together; it has no menu entry)
UPDATE AD_Process SET Name = 'Connect-Transport: Endversand jetzt senden', Updated = TO_TIMESTAMP('2026-12-10 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703;
UPDATE AD_Process_Trl SET Name = 'Connect-Transport: Endversand jetzt senden', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-10 10:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703 AND AD_Language IN ('de_DE', 'de_CH');
UPDATE AD_Process_Trl SET Name = 'Connect-Transport: Send final now', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-10 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585703 AND AD_Language = 'en_US';

-- 3. AD_Element SftpCharset (585713): French
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Jeu de caractères SFTP', PrintName = 'Jeu de caractères SFTP',
       Description = 'Jeu de caractères dans lequel le fichier SFTP sortant est écrit.',
       Help = 'Nom d''un jeu de caractères Java, p. ex. cp1252 ou UTF-8. Vide : jeu de caractères par défaut du point de terminaison SFTP Camel (comportement inchangé). Uniquement pour les fichiers sortants.',
       Updated = TO_TIMESTAMP('2026-12-10 10:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585713 AND AD_Language = 'fr_CH';
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585713, 'fr_CH');

-- 4. PersonalDataCategory of the free-text columns (commission text of order line / order candidate, driver note of the delivery location)
UPDATE AD_Column SET PersonalDataCategory = 'P', Updated = TO_TIMESTAMP('2026-12-10 10:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE ColumnName = 'CT_CommissionText' AND AD_Table_ID IN (SELECT AD_Table_ID FROM AD_Table WHERE TableName IN ('C_OrderLine', 'C_OLCand'));
UPDATE AD_Column SET PersonalDataCategory = 'P', Updated = TO_TIMESTAMP('2026-12-10 10:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE ColumnName = 'CT_DriverNote' AND AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'C_BPartner_Location');
