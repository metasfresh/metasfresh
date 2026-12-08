-- Mobile picking, German: TU and LU are feminine, so the target buttons read "Neue LU" / "Neue TU" (was "Neues LU" / "Neues TU").
-- Changed: AD_Message mobileui.frontend.activities.picking.pickingTarget.New and tuPickingTarget.New, German text (AD_Message + AD_Message_Trl de_DE / de_CH). They win over translations_de.js at runtime. English text unchanged.

UPDATE AD_Message SET MsgText='Neue LU', Updated=TO_TIMESTAMP('2026-12-08 03:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE Value='mobileui.frontend.activities.picking.pickingTarget.New'
;
UPDATE AD_Message_Trl SET MsgText='Neue LU', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-08 03:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID IN (SELECT AD_Message_ID FROM AD_Message WHERE Value='mobileui.frontend.activities.picking.pickingTarget.New')
;
UPDATE AD_Message SET MsgText='Neue TU', Updated=TO_TIMESTAMP('2026-12-08 03:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE Value='mobileui.frontend.activities.picking.tuPickingTarget.New'
;
UPDATE AD_Message_Trl SET MsgText='Neue TU', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-08 03:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID IN (SELECT AD_Message_ID FROM AD_Message WHERE Value='mobileui.frontend.activities.picking.tuPickingTarget.New')
;
