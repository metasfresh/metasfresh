-- Connect-Transport (CT): the portal lookup /api/v2/connecttransport/portal/** is audited, unlike the feedback endpoints of 5841800.
-- Why: the portal reads delivery notes (driver text, signee) and downloads proofs of delivery; who called what and when must be on record.
-- The answers are kept out of the audit (KeepResponseBodyDays = 0): they carry those personal data and PDFs. The requests are GETs without a body.
-- No wrapping (IsWrapApiResponse = N): the portal reads the plain JSON and the PDF bytes.
-- Precedence: ApiAuditService#getMatchingAuditConfig takes the lowest SeqNo of the matching configs; 4 is below the bypass of 5841800 (SeqNo 5).
-- IDs allocated from the central ID server, one call per ID:
--   AD_MigrationScript 5842640 (file prefix)
--   API_Audit_Config 540012

INSERT INTO API_Audit_Config (AD_Client_ID, AD_Org_ID, API_Audit_Config_ID, Created, CreatedBy, IsActive, IsBypassAudit, IsForceProcessedAsync, IsSynchronousAuditLoggingEnabled, IsWrapApiResponse, KeepRequestBodyDays, KeepRequestDays, KeepResponseBodyDays, KeepResponseDays, SeqNo, Updated, UpdatedBy, PathPrefix)
VALUES (1000000, 0, 540012 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 15:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'N', 'N', 'N', 0, 365, 0, 365, 4, TO_TIMESTAMP('2026-12-28 15:00:00','YYYY-MM-DD HH24:MI:SS'), 100, '**/connecttransport/portal/**')
;
