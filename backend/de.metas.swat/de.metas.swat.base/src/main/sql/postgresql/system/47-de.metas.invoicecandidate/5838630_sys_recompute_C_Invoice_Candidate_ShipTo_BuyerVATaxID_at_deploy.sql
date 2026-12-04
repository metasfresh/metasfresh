-- The default header aggregation 1000000 "invoicing-agg-std" now contains the attribute "ShipTo_BuyerVATaxID" (5838600).
-- Open invoice candidates keep the header aggregation key stored when they were last recomputed, so until something recomputes them
-- they can still end up on one invoice although their deliveries carry different buyer VAT IDs.
-- Queue them once for recompute: the recompute rebuilds the header aggregation key from the current aggregation definition.
--
-- Selected: active sales candidates, not processed, no Processed_Override, whose bill partner has at least one location
-- (active or inactive) with a VAT ID. The new attribute only resolves to the delivery location's own VAT ID,
-- so for any other bill partner all deliveries give the same value and nothing would split.
-- Candidates already queued for recompute are skipped, so running this again adds no row twice.
-- No candidate is changed here: the recompute (with all its interceptors) changes them, so no backup is taken.

INSERT INTO C_Invoice_Candidate_Recompute (C_Invoice_Candidate_ID)
SELECT ic.C_Invoice_Candidate_ID
FROM C_Invoice_Candidate ic
WHERE ic.IsActive = 'Y'
  AND ic.IsSOTrx = 'Y'
  AND ic.Processed = 'N'
  AND ic.Processed_Override IS NULL
  AND EXISTS (SELECT 1
              FROM C_BPartner_Location bpl
              WHERE bpl.C_BPartner_ID = ic.Bill_BPartner_ID
                AND TRIM(COALESCE(bpl.VATaxID, '')) <> '')
  AND NOT EXISTS (SELECT 1 FROM C_Invoice_Candidate_Recompute r WHERE r.C_Invoice_Candidate_ID = ic.C_Invoice_Candidate_ID)
;

-- The recompute queue has no client column, and an update run only takes its own client's queued rows,
-- so each client with queued rows gets its own update workpackage (client 0 is skipped: the update run refuses it).
-- The workpackage runs as a user of that client in one of that client's roles: the lowest-ID active, non-manual role
-- with client-level access to all organisations that is assigned to an active user (user 100 preferred, else the lowest-ID user).
-- If the client has no such role, the role stays empty and user 100 is used; the async processor then looks up the user's role itself.
-- nextval and now() are needed here: the workpackage is runtime queue data, created when this migration runs.
DO
$$
    DECLARE
        v_client  record;
        v_role_id numeric;
        v_user_id numeric;
    BEGIN
        FOR v_client IN SELECT ic.AD_Client_ID, COUNT(*) AS queued
                        FROM C_Invoice_Candidate_Recompute r
                                 JOIN C_Invoice_Candidate ic ON ic.C_Invoice_Candidate_ID = r.C_Invoice_Candidate_ID
                        WHERE ic.AD_Client_ID > 0
                        GROUP BY ic.AD_Client_ID
                        ORDER BY ic.AD_Client_ID
            LOOP
                v_role_id := NULL;
                v_user_id := NULL;
                SELECT ur.AD_Role_ID, ur.AD_User_ID
                INTO v_role_id, v_user_id
                FROM AD_User_Roles ur
                         JOIN AD_Role r ON r.AD_Role_ID = ur.AD_Role_ID
                         JOIN AD_User u ON u.AD_User_ID = ur.AD_User_ID
                WHERE r.AD_Client_ID = v_client.AD_Client_ID
                  AND r.IsActive = 'Y'
                  AND r.IsManual = 'N'
                  AND r.IsAccessAllOrgs = 'Y'
                  AND r.UserLevel LIKE '%C%'
                  AND ur.IsActive = 'Y'
                  AND u.IsActive = 'Y'
                ORDER BY (ur.AD_User_ID = 100) DESC, r.AD_Role_ID, ur.AD_User_ID
                LIMIT 1;

                INSERT INTO C_Queue_WorkPackage (C_Queue_WorkPackage_ID, C_Queue_PackageProcessor_ID,
                                                 AD_Client_ID, AD_Org_ID, AD_Role_ID, AD_User_ID,
                                                 IsReadyForProcessing, IsActive, Created, CreatedBy, Updated, UpdatedBy)
                VALUES (NEXTVAL('c_queue_workpackage_seq'),
                        (SELECT p.C_Queue_PackageProcessor_ID
                         FROM C_Queue_PackageProcessor p
                         WHERE p.Classname = 'de.metas.invoicecandidate.async.spi.impl.UpdateInvalidInvoiceCandidatesWorkpackageProcessor'),
                        v_client.AD_Client_ID, 0, v_role_id, COALESCE(v_user_id, 100),
                        'Y', 'Y', NOW(), 99, NOW(), 99);

                RAISE NOTICE 'AD_Client_ID=%: % queued invoice candidates, update workpackage enqueued with AD_Role_ID=%, AD_User_ID=%',
                    v_client.AD_Client_ID, v_client.queued, v_role_id, COALESCE(v_user_id, 100);
            END LOOP;
    END
$$
;
