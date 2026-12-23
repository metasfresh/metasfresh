-- Product import (Import_Product): the Description also says that the window's selection does not matter, and that the process
-- shows as running until all import rows are checked. Replaces the text of 5841390, which was already applied on some instances.

UPDATE AD_Process SET
    Description='Importiert alle offenen, aktiven Importzeilen, unabhängig davon, welche Zeilen im Fenster markiert oder gefiltert sind. '
        || 'Zuerst werden alle diese Importzeilen geprüft. Das kann bei sehr vielen Zeilen lange dauern; so lange wird der Prozess als laufend angezeigt. '
        || 'Danach läuft der Import im Hintergrund in Teilpaketen weiter; am Ende kommt eine Benachrichtigung mit der Anzahl der importierten und der fehlerhaften Importzeilen. '
        || 'Starten Sie keinen zweiten Import, solange einer läuft. '
        || 'Importzeilen, die währenddessen geladen oder wieder aktiviert werden, warten auf den nächsten Import und werden dann geprüft.',
    Updated=TO_TIMESTAMP('2026-12-23 08:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=196
;

-- de_DE and de_CH: the German text of the process is final
UPDATE AD_Process_Trl trl SET
    Description=p.Description,
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-23 08:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
FROM AD_Process p
WHERE p.AD_Process_ID=trl.AD_Process_ID AND trl.AD_Process_ID=196 AND trl.AD_Language IN ('de_DE', 'de_CH')
;

UPDATE AD_Process_Trl SET
    Description='Imports all open, active import rows, no matter which rows are selected or filtered in the window. '
        || 'First, all these import rows are checked. With very many rows this can take a long time; the process shows as running until the check is done. '
        || 'After that, the import continues in the background in batches; at the end, one notification shows how many import rows were imported and how many failed. '
        || 'Do not start a second import while one is running. '
        || 'Import rows loaded or re-activated meanwhile wait for the next import and are checked then.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-23 08:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=196 AND AD_Language='en_US'
;
