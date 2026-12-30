-- Connect-Transport (CT): the API audit must not touch the feedback endpoints /api/v2/connecttransport/**.
-- Why: /fileVerdict receives the content of files that are mostly foreign (not ours), /events carries driver names and e-mail addresses,
-- /pod carries PDFs and the same request is repeated at every poll while a file fails; none of it belongs into API_Request_Audit.
-- The Camel feedback route logs failures itself, and the answers are read as plain JSON, so no wrapping (IsWrapApiResponse = N): a wrapped
-- answer would hide the fields the poller reads.
-- Precedence: ApiAuditService#getMatchingAuditConfig takes, of the active configs of the org (or org 0) that match path + method, the lowest SeqNo.
-- SeqNo 5 is below every catch-all (vanilla 9980 / 9990, customer catch-alls) and below the other shipped configs (10 and up).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841800 (file prefix)
--   API_Audit_Config 540011

INSERT INTO API_Audit_Config (AD_Client_ID, AD_Org_ID, API_Audit_Config_ID, Created, CreatedBy, IsActive, IsBypassAudit, IsForceProcessedAsync, IsSynchronousAuditLoggingEnabled, IsWrapApiResponse, KeepRequestBodyDays, KeepRequestDays, KeepResponseBodyDays, KeepResponseDays, SeqNo, Updated, UpdatedBy, PathPrefix)
VALUES (1000000, 0, 540011 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'Y', 'N', 'N', 'N', 0, 0, 0, 0, 5, TO_TIMESTAMP('2026-12-22 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, '**/connecttransport/**')
;
