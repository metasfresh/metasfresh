-- Download PDF: also show the process as a quick action of the C_Doc_Outbound_Log view (next to C_Doc_Outbound_Log_MassPrint).
-- WEBUI_ViewAction stays Y; WEBUI_ViewQuickAction_Default stays N, so MassPrint remains the default quick action.
UPDATE AD_Table_Process SET WEBUI_ViewQuickAction='Y', Updated=TO_TIMESTAMP('2026-12-09 15:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Table_Process_ID=541711;
