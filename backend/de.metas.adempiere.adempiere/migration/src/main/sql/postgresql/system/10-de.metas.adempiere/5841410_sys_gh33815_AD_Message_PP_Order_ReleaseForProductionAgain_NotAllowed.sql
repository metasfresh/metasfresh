-- Error shown when "Wieder für Produktion freigeben" / "Release for production again" is run on a manufacturing order that is
-- not completed or whose planning is not complete (e.g. the order was closed meanwhile by another user). {0} = DocumentNo.

INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546081 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-20 17:20:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Der Produktionsauftrag {0} kann nicht wieder für die Produktion freigegeben werden. Das geht nur bei einem fertiggestellten, nicht geschlossenen Auftrag mit Planungsstatus «Fertig».','E',TO_TIMESTAMP('2026-12-20 17:20:00','YYYY-MM-DD HH24:MI:SS'),100,'org.eevolution.api.impl.PPOrderBL.ReleaseForProductionAgainNotAllowed')
;

UPDATE AD_Message SET ErrorCode='PPOrderReleaseAgainNotAllowed', Updated=TO_TIMESTAMP('2026-12-20 17:20:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Message_ID=546081
;

-- Seed AD_Message_Trl rows for every active system language with the German base text, IsTranslated='N'.
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546081
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

-- en_US override: English text
UPDATE AD_Message_Trl SET MsgText='Manufacturing order {0} cannot be released for production again. This is only possible for a completed, not closed order whose planning status is Complete.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-20 17:20:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546081
;

-- de_DE / de_CH: mark as actively translated (same German text as the base)
UPDATE AD_Message_Trl SET IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-20 17:20:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='de_DE' AND AD_Message_ID=546081
;

UPDATE AD_Message_Trl SET IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-20 17:20:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='de_CH' AND AD_Message_ID=546081
;
