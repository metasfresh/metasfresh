-- Product import (Import_Product) and business partner import (Import_BPartner): tell the user how a background import run behaves.
-- Short Description; the explanation is appended to the existing Help text (once: re-applying the script does not append it again).
-- German in AD_Process and in the de_DE / de_CH translation, English in the en_US translation.

-- Import_Product
UPDATE AD_Process SET
    Description='Importiert die offenen Importzeilen im Hintergrund in Teilpaketen; am Ende kommt eine Benachrichtigung.',
    Help=COALESCE(Help, '') || '<p>Ablauf eines Imports: Nach dem Start läuft der Import im Hintergrund in Teilpaketen weiter. Am Ende erhalten Sie eine Benachrichtigung mit der Anzahl der importierten und der fehlerhaften Importzeilen.'
        || '<p>Ein Import importiert nur die Importzeilen, die bei seinem Start offen und aktiv waren. Importzeilen, die während eines laufenden Imports geladen oder wieder aktiviert werden, warten auf den nächsten Import und werden dann geprüft.'
        || '<p>Starten Sie keinen zweiten Import, solange einer läuft; warten Sie auf die Benachrichtigung.',
    Updated=TO_TIMESTAMP('2026-12-20 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=196 AND COALESCE(Help, '') NOT LIKE '%Ablauf eines Imports%'
;

-- Import_BPartner
UPDATE AD_Process SET
    Description='Importiert die offenen Importzeilen im Hintergrund in Teilpaketen; am Ende kommt eine Benachrichtigung.',
    Help=COALESCE(Help, '') || '<p>Ablauf eines Imports: Nach dem Start läuft der Import im Hintergrund in Teilpaketen weiter. Am Ende erhalten Sie eine Benachrichtigung mit der Anzahl der importierten und der fehlerhaften Importzeilen.'
        || '<p>Starten Sie keinen zweiten Import, solange einer läuft; warten Sie auf die Benachrichtigung.',
    Updated=TO_TIMESTAMP('2026-12-20 10:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=194 AND COALESCE(Help, '') NOT LIKE '%Ablauf eines Imports%'
;

-- Translation rows for every system language, if missing (normally they exist)
INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Name, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Process_ID, t.Name, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Process t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Process_ID IN (194, 196)
  AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Process_ID=t.AD_Process_ID)
;

-- de_DE and de_CH: the German text of the process is final
UPDATE AD_Process_Trl trl SET
    Description=p.Description,
    Help=p.Help,
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-20 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
FROM AD_Process p
WHERE p.AD_Process_ID=trl.AD_Process_ID AND trl.AD_Process_ID IN (194, 196) AND trl.AD_Language IN ('de_DE', 'de_CH')
;

-- en_US: Import_Product
UPDATE AD_Process_Trl SET
    Description='Imports the open import rows in background batches; a notification is sent at the end.',
    Help=COALESCE(Help, '') || '<p>How an import run works: after you start it, the import continues in the background in batches. At the end you get one notification with the number of imported and failed import rows.'
        || '<p>A run imports only the import rows that were open and active when it started. Import rows that are loaded or re-activated while a run is going wait for the next run and are checked then.'
        || '<p>Do not start a second run while one is going; wait for the notification.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-20 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=196 AND AD_Language='en_US' AND COALESCE(Help, '') NOT LIKE '%How an import run works%'
;

-- en_US: Import_BPartner
UPDATE AD_Process_Trl SET
    Description='Imports the open import rows in background batches; a notification is sent at the end.',
    Help=COALESCE(Help, '') || '<p>How an import run works: after you start it, the import continues in the background in batches. At the end you get one notification with the number of imported and failed import rows.'
        || '<p>Do not start a second run while one is going; wait for the notification.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-20 10:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=194 AND AD_Language='en_US' AND COALESCE(Help, '') NOT LIKE '%How an import run works%'
;
