-- Product import (Import_Product) and business partner import (Import_BPartner): the Description is the text the user sees for the process,
-- so it carries the whole explanation of how a background import run behaves (the Help text is not shown to the user).
-- German in AD_Process and in the de_DE / de_CH translation, English in the en_US translation. Re-applying the script changes nothing.

-- Import_Product
UPDATE AD_Process SET
    Description='Importiert die offenen, aktiven Importzeilen im Hintergrund in Teilpaketen; am Ende kommt eine Benachrichtigung mit der Anzahl der importierten und der fehlerhaften Importzeilen. '
        || 'Ein Import importiert nur die Importzeilen, die bei seinem Start offen und aktiv waren; Importzeilen, die währenddessen geladen oder wieder aktiviert werden, warten auf den nächsten Import und werden dann geprüft. '
        || 'Starten Sie keinen zweiten Import, solange einer läuft.',
    Updated=TO_TIMESTAMP('2026-12-20 11:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=196
;

-- Import_BPartner
UPDATE AD_Process SET
    Description='Importiert die offenen, aktiven Importzeilen im Hintergrund in Teilpaketen; am Ende kommt eine Benachrichtigung mit der Anzahl der importierten und der fehlerhaften Importzeilen. '
        || 'Starten Sie keinen zweiten Import, solange einer läuft.',
    Updated=TO_TIMESTAMP('2026-12-20 11:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=194
;

-- de_DE and de_CH: the German text of the process is final
UPDATE AD_Process_Trl trl SET
    Description=p.Description,
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-20 11:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
FROM AD_Process p
WHERE p.AD_Process_ID=trl.AD_Process_ID AND trl.AD_Process_ID IN (194, 196) AND trl.AD_Language IN ('de_DE', 'de_CH')
;

-- en_US: Import_Product
UPDATE AD_Process_Trl SET
    Description='Imports the open, active import rows in the background in batches; at the end, one notification shows how many import rows were imported and how many failed. '
        || 'A run takes only the import rows that were open and active when it started; import rows loaded or re-activated meanwhile wait for the next run and are checked then. '
        || 'Do not start a second run while one is going.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-20 11:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=196 AND AD_Language='en_US'
;

-- en_US: Import_BPartner
UPDATE AD_Process_Trl SET
    Description='Imports the open, active import rows in the background in batches; at the end, one notification shows how many import rows were imported and how many failed. '
        || 'Do not start a second run while one is going.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-20 11:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=194 AND AD_Language='en_US'
;
