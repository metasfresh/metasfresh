-- Connect-Transport (CT): the error message of a job start on an order that is not released for picking gets its error code.
UPDATE AD_Message SET ErrorCode = 'CT_ORDER_NOT_RELEASED', Updated = TO_TIMESTAMP('2026-12-28 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546131
;
