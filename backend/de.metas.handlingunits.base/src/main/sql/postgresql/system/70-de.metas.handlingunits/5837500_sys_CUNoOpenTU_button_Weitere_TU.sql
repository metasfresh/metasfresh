-- CU quantity entry: the German button is "Weitere TU" (was "Weiteres TU"); the refusal text names the button, so it follows. TU is feminine: "eine TU" (was "ein TU").
-- Changed: AD_Message de.metas.handlingunits.picking.job.CU_NO_OPEN_TU, German text (AD_Message + AD_Message_Trl de_DE / de_CH). English text unchanged.
-- A new script instead of editing 5837390_sys_CUNoOpenTU_german_TU_wording.sql, which can be applied already.

UPDATE AD_Message SET MsgText='Bitte öffnen Sie zuerst eine TU (GRAI scannen oder ''Weitere TU'').', Updated=TO_TIMESTAMP('2026-12-04 03:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE Value='de.metas.handlingunits.picking.job.CU_NO_OPEN_TU'
;
UPDATE AD_Message_Trl SET MsgText='Bitte öffnen Sie zuerst eine TU (GRAI scannen oder ''Weitere TU'').', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-04 03:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID IN (SELECT AD_Message_ID FROM AD_Message WHERE Value='de.metas.handlingunits.picking.job.CU_NO_OPEN_TU')
;
