-- "Wieder für Produktion freigeben" / "Release for production again" on PP_Order (AD_Table 53027): sets a completed,
-- not closed manufacturing order whose planning is complete back to planning, so it is offered again in mobile
-- manufacturing and accepts further issues and receipts. Nothing is reversed.
-- Its own process (not a transition of the "Produzieren" dialog), so that it can be granted to a role on its own.

INSERT INTO AD_Process (AccessLevel,AD_Client_ID,AD_Org_ID,AD_Process_ID,AllowProcessReRun,Classname,CopyFromProcess,Created,CreatedBy,Description,EntityType,IsActive,IsApplySecuritySettings,IsBetaFunctionality,IsDirectPrint,IsOneInstanceOnly,IsReport,IsServerProcess,IsUseBPartnerLanguage,LockWaitTimeout,Name,RefreshAllAfterExecution,ShowHelp,Type,Updated,UpdatedBy,Value)
VALUES ('3',0,0,585715 /*From ID Server*/,'N','org.eevolution.process.PP_Order_ReleaseForProductionAgain','N',TO_TIMESTAMP('2026-12-20 16:30:00','YYYY-MM-DD HH24:MI:SS'),100,'Setzt einen fertiggestellten, nicht geschlossenen Produktionsauftrag zurück in die Planung: er erscheint wieder in der mobilen Produktion und nimmt Zugänge und Zuteilungen an. Bisherige Buchungen bleiben bestehen.','EE01','Y','N','N','N','N','N','N','Y',0,'Wieder für Produktion freigeben','N','N','Java',TO_TIMESTAMP('2026-12-20 16:30:00','YYYY-MM-DD HH24:MI:SS'),100,'PP_Order_ReleaseForProductionAgain')
;

-- Seed AD_Process_Trl rows for every active system language with the German base text, IsTranslated='N'.
INSERT INTO AD_Process_Trl (AD_Language,AD_Process_ID,Description,Help,Name,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Process_ID=585715
  AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Process_ID=t.AD_Process_ID)
;

-- en_US override: English label and description
UPDATE AD_Process_Trl SET Name='Release for production again', Description='Sets a completed, not closed manufacturing order back to planning: it is offered again in mobile manufacturing and accepts receipts and issues. Existing postings remain.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-20 16:30:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Process_ID=585715
;

-- de_DE / de_CH: mark as actively translated (same German text as the base)
UPDATE AD_Process_Trl SET IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-20 16:30:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='de_DE' AND AD_Process_ID=585715
;

UPDATE AD_Process_Trl SET IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-20 16:30:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='de_CH' AND AD_Process_ID=585715
;

-- Scoped to exactly two windows, NOT table-wide: AD_Window 53009 (Produktionsauftrag) and 542175 (Kostenüberwachung Fertigung).
-- Document action (single order); not a view quick action.
INSERT INTO AD_Table_Process (AD_Client_ID,AD_Org_ID,AD_Process_ID,AD_Table_ID,AD_Window_ID,AD_Table_Process_ID,Created,CreatedBy,EntityType,IsActive,Updated,UpdatedBy,WEBUI_DocumentAction,WEBUI_IncludedTabTopAction,WEBUI_ViewAction,WEBUI_ViewQuickAction,WEBUI_ViewQuickAction_Default)
VALUES (0,0,585715,53027,53009,541718 /*From ID Server*/,TO_TIMESTAMP('2026-12-20 16:30:20','YYYY-MM-DD HH24:MI:SS'),100,'EE01','Y',TO_TIMESTAMP('2026-12-20 16:30:20','YYYY-MM-DD HH24:MI:SS'),100,'Y','N','Y','N','N')
;

INSERT INTO AD_Table_Process (AD_Client_ID,AD_Org_ID,AD_Process_ID,AD_Table_ID,AD_Window_ID,AD_Table_Process_ID,Created,CreatedBy,EntityType,IsActive,Updated,UpdatedBy,WEBUI_DocumentAction,WEBUI_IncludedTabTopAction,WEBUI_ViewAction,WEBUI_ViewQuickAction,WEBUI_ViewQuickAction_Default)
VALUES (0,0,585715,53027,542175,541719 /*From ID Server*/,TO_TIMESTAMP('2026-12-20 16:30:21','YYYY-MM-DD HH24:MI:SS'),100,'EE01','Y',TO_TIMESTAMP('2026-12-20 16:30:21','YYYY-MM-DD HH24:MI:SS'),100,'Y','N','Y','N','N')
;
