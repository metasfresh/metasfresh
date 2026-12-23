-- Connect-Transport: describe the frozen-copy columns.
-- Own AD_Elements get a de/en description; columns on shared elements get a DB comment,
-- which element propagation does not overwrite.
-- fr_CH is not translated: it repeats the German base text and stays IsTranslated='N'.
-- IDs allocated from idserver.metas.de (central ID server): AD_MigrationScript 5842230 (file prefix)

UPDATE AD_Element SET Description='Lieferdatum, mit dem der Stopp gesendet wurde. Eingefrorene Kopie: spätere Änderungen am Kalender der arbeitsfreien Tage ändern sie nicht.', Updated=TO_TIMESTAMP('2026-12-22 18:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585665;
UPDATE AD_Element_Trl SET Description='Lieferdatum, mit dem der Stopp gesendet wurde. Eingefrorene Kopie: spätere Änderungen am Kalender der arbeitsfreien Tage ändern sie nicht.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 18:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585665 AND AD_Language='de_DE';
UPDATE AD_Element_Trl SET Description='Lieferdatum, mit dem der Stopp gesendet wurde. Eingefrorene Kopie: spätere Änderungen am Kalender der arbeitsfreien Tage ändern sie nicht.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 18:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585665 AND AD_Language='de_CH';
UPDATE AD_Element_Trl SET Description='Lieferdatum, mit dem der Stopp gesendet wurde. Eingefrorene Kopie: spätere Änderungen am Kalender der arbeitsfreien Tage ändern sie nicht.', Updated=TO_TIMESTAMP('2026-12-22 18:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585665 AND AD_Language='fr_CH';
UPDATE AD_Element_Trl SET Description='Delivery date the stop was sent with. A frozen copy: later changes to the calendar of non-business days do not change it.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 18:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585665 AND AD_Language='en_US';
/* DDL */ SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585665);
/* DDL */ SELECT update_Column_Translation_From_AD_Element(585665);

UPDATE AD_Element SET Description='Gesetzt, wenn der Endversand des Stopps erfolgreich war. Als indiziertes Kennzeichen für die Auswahl und den nächtlichen Wiedereintritt geführt; dieselbe Tatsache wie der Schnappschuss des Endversands.', Updated=TO_TIMESTAMP('2026-12-22 18:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585668;
UPDATE AD_Element_Trl SET Description='Gesetzt, wenn der Endversand des Stopps erfolgreich war. Als indiziertes Kennzeichen für die Auswahl und den nächtlichen Wiedereintritt geführt; dieselbe Tatsache wie der Schnappschuss des Endversands.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 18:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585668 AND AD_Language='de_DE';
UPDATE AD_Element_Trl SET Description='Gesetzt, wenn der Endversand des Stopps erfolgreich war. Als indiziertes Kennzeichen für die Auswahl und den nächtlichen Wiedereintritt geführt; dieselbe Tatsache wie der Schnappschuss des Endversands.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 18:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585668 AND AD_Language='de_CH';
UPDATE AD_Element_Trl SET Description='Gesetzt, wenn der Endversand des Stopps erfolgreich war. Als indiziertes Kennzeichen für die Auswahl und den nächtlichen Wiedereintritt geführt; dieselbe Tatsache wie der Schnappschuss des Endversands.', Updated=TO_TIMESTAMP('2026-12-22 18:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585668 AND AD_Language='fr_CH';
UPDATE AD_Element_Trl SET Description='Set when the stop''s final send succeeded. Kept as an indexed flag for the selection and the nightly re-entry; the same fact as the final send''s snapshot.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 18:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Element_ID=585668 AND AD_Language='en_US';
/* DDL */ SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585668);
/* DDL */ SELECT update_Column_Translation_From_AD_Element(585668);

COMMENT ON COLUMN CT_Send.DeliveryDate IS 'Delivery date of the run as sent in the file (frozen copy).';
COMMENT ON COLUMN CT_Send.CT_RunDate IS 'Run identity at send time (frozen copy; the run-tour configuration can change).';
COMMENT ON COLUMN CT_Send.CT_TourType IS 'Run identity at send time (frozen copy; the run-tour configuration can change).';
COMMENT ON COLUMN M_Delivery_Planning.CT_Send_ID IS 'The send that last keyed this planning; guards concurrent sends.';
